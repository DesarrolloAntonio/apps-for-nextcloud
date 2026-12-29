package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.ManagePlacesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookOnlineUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.possibleDuplicatesOf
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.PlaceFormUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.tripbook.AutofillDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.BuiltInCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.toDraft
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The form of a place, new or not. [open] starts it. */
class PlaceFormViewModel(
    private val managePlaces: ManagePlacesUseCase,
    private val online: TripbookOnlineUseCase,
    private val sessionUseCase: SessionUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlaceFormUiState())
    val uiState: StateFlow<PlaceFormUiState> = _uiState.asStateFlow()

    /** All of the user's, to know whether the new one is there already. */
    private var places: List<PlaceItem> = emptyList()
    private var loadJob: Job? = null
    private var fillJob: Job? = null
    private var restored: Pair<PlaceDraft, PlaceDraft>? = null

    /**
     * Opens the place with [placeId], or a new one that starts as [initial]. What is being written is not lost when the
     * screen is made again: opening the same one does nothing.
     */
    fun open(placeId: String?, initial: PlaceDraft = PlaceDraft()) {
        val state = _uiState.value
        if (loadJob != null && state.original.id == placeId && state.savedId == null) return
        loadJob?.cancel()
        val start = initial.copy(id = null)
        val (draft, original) = restored?.takeIf { it.second.id == placeId } ?: (start to start)
        _uiState.value = PlaceFormUiState(isReady = placeId == original.id, draft = draft, original = original)
        restored = null
        loadJob = viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            managePlaces.observeLibrary(account).collect { library ->
                places = library.places
                _uiState.update { form ->
                    // Only once: what arrives later from the server does not touch what is being written.
                    val opened = if (form.isReady) null else library.places.firstOrNull { it.id == placeId }?.toDraft()
                    form.copy(
                        isReady = form.isReady || opened != null,
                        draft = opened ?: form.draft,
                        original = opened ?: form.original,
                        categories = library.categories,
                        collections = library.collections,
                        knownTags = library.tags.map { it.name }
                    ).withDuplicates()
                }
            }
        }
    }

    /** What was being written when the system closed the app, and what it started from. It goes before [open]. */
    fun restore(draft: PlaceDraft, original: PlaceDraft) {
        if (loadJob == null) restored = draft to original
    }

    fun edit(change: (PlaceDraft) -> PlaceDraft) =
        _uiState.update { it.copy(draft = change(it.draft), error = null).withDuplicates() }

    private fun PlaceFormUiState.withDuplicates(): PlaceFormUiState =
        // The one that has just been saved is there too, and it is not another.
        if (isNew && savedId == null && !isSaving) copy(duplicates = places.possibleDuplicatesOf(draft)) else this

    /** For Swift, where the draft is edited whole. */
    fun setDraft(draft: PlaceDraft) = edit { draft }

    /** A comma ends a tag, as in the web. */
    fun setTagText(text: String) = if (text.endsWith(",")) addTag(text) else _uiState.update { it.copy(tagText = text) }

    fun addTag(tag: String) {
        edit { it.withTag(tag) }
        _uiState.update { it.copy(tagText = "") }
    }

    private fun PlaceDraft.withTag(tag: String): PlaceDraft {
        val clean = tag.trim().trimEnd(',')
        return if (clean.isEmpty() || tags.any { it.equals(clean, ignoreCase = true) }) this else copy(tags = tags + clean)
    }

    fun removeTag(tag: String) = edit { it.copy(tags = it.tags - tag) }

    fun toggleCollection(collectionId: String) = edit { draft ->
        draft.copy(
            collectionIds = if (collectionId in draft.collectionIds) draft.collectionIds - collectionId
                else draft.collectionIds + collectionId
        )
    }

    // ==================== From the web ====================

    /**
     * Looks on the web for the place that is written, and puts what it finds where there is nothing yet: what the user
     * has written stays.
     */
    fun fillIn() {
        val query = _uiState.value.draft.name.trim()
        if (_uiState.value.isFillingIn) return
        _uiState.update { it.copy(isFillingIn = true, error = null) }
        fillJob = viewModelScope.launch {
            val result = online.fillIn(query)
            _uiState.update { state ->
                val found = result.getOrNull()
                state.copy(
                    isFillingIn = false,
                    draft = if (found == null) state.draft else state.draft.filledWith(found, query),
                    suggestions = found?.photoSuggestions ?: state.suggestions,
                    error = result.exceptionOrNull()?.failureText(UiMessage.TRIPBOOK_ONLINE_FAILED)
                ).withDuplicates()
            }
        }
    }

    fun stopFillingIn() {
        fillJob?.cancel()
        _uiState.update { it.copy(isFillingIn = false) }
    }

    private fun PlaceDraft.filledWith(found: AutofillDraft, query: String) = copy(
        name = if (name.isBlank() || name.trim().equals(query, ignoreCase = true)) found.name.ifBlank { name } else name,
        description = description.ifBlank { found.description.orEmpty() },
        // The two together, or the point would be half of each.
        latitude = if (latitude == null) found.latitude else latitude,
        longitude = if (latitude == null) found.longitude else longitude,
        locationText = locationText.ifBlank { found.locationText.orEmpty() },
        category = if (category == BuiltInCategory.GENERAL.key) found.category else category,
        link = link.ifBlank { found.link.orEmpty() },
        tags = (tags + found.tags).distinctBy { it.lowercase() }
    )

    fun toggleSuggestion(photo: PhotoSuggestion) = _uiState.update { state ->
        val chosen = state.chosenSuggestions
        state.copy(chosenSuggestions = if (photo.fullUrl in chosen) chosen - photo.fullUrl else chosen + photo.fullUrl)
    }

    /** Looks for the address that is written. */
    fun findLocations() {
        val query = _uiState.value.draft.locationText
        if (query.isBlank() || _uiState.value.isFindingLocations) return
        _uiState.update { it.copy(isFindingLocations = true, error = null) }
        viewModelScope.launch {
            val result = online.findLocations(query)
            _uiState.update {
                it.copy(
                    isFindingLocations = false,
                    locations = result.getOrNull(),
                    error = result.exceptionOrNull()?.failureText(UiMessage.TRIPBOOK_ONLINE_FAILED)
                )
            }
        }
    }

    fun chooseLocation(location: FoundLocation) {
        edit { it.copy(latitude = location.lat, longitude = location.lon, locationText = location.label) }
        closeLocations()
    }

    fun closeLocations() = _uiState.update { it.copy(locations = null) }

    /** A category made from here is for this place, and a new collection too. */
    fun saveCategory(category: PlaceCategory, before: PlaceCategory? = null) = create(
        save = { account -> managePlaces.saveCategory(account, category, before) },
        use = { draft, id -> draft.copy(category = id) }
    )

    /** The place cannot stay in a category that is gone: the server would refuse it. */
    fun deleteCategory(categoryId: String) = create(
        save = { account -> managePlaces.deleteCategory(account, categoryId).map { categoryId } },
        use = { draft, id -> if (draft.category == id) draft.copy(category = BuiltInCategory.GENERAL.key) else draft }
    )

    fun createCollection(collection: PlaceCollection) = create(
        save = { account -> managePlaces.saveCollection(account, collection) },
        use = { draft, id -> draft.copy(collectionIds = draft.collectionIds + id) }
    )

    private fun create(
        save: suspend (NextcloudAccount) -> Result<String>,
        use: (PlaceDraft, String) -> PlaceDraft
    ) {
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            withContext(NonCancellable) { save(account) }
                .onSuccess { id -> edit { use(it, id) } }
                .onFailure { error ->
                    _uiState.update { it.copy(error = error.failureText(UiMessage.TRIPBOOK_CHANGE_NOT_SAVED)) }
                }
        }
    }

    fun save() {
        // The screen takes a moment to go, and until then its button is there: a second tap would add another one.
        if (!_uiState.value.canSave) return
        addTag(_uiState.value.tagText)
        val state = _uiState.value
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession()
            val result = if (account == null) null else withContext(NonCancellable) {
                managePlaces.save(account, state.draft, state.original.takeIf { it.id != null })
            }
            _uiState.update {
                it.copy(
                    isSaving = false,
                    savedId = result?.getOrNull(),
                    error = if (result == null) UiMessage.NOT_SIGNED_IN.text()
                        else result.exceptionOrNull()?.failureText(UiMessage.PLACE_NOT_SAVED)
                )
            }
        }
    }
}
