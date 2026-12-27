package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.ManageTripsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookOnlineUseCase
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImportStep
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripImportUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoImport
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSource
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Brings photos into a trip, new or not, from what the server has. [open] starts it. */
class TripImportViewModel(
    private val online: TripbookOnlineUseCase,
    private val manageTrips: ManageTripsUseCase,
    private val sessionUseCase: SessionUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TripImportUiState())
    val uiState: StateFlow<TripImportUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    /** The folders that have been opened on the way to the current one. */
    private val opened = mutableListOf<PhotoFolder>()

    /** A trip that was made for photos that then did not arrive: trying again does not make another. */
    private var madeTripId: String? = null

    /** What came of the last import, once: this ViewModel outlives the sheet that shows it. */
    fun takeResult(): Pair<String, PhotoImport>? =
        _uiState.value.result?.also { _uiState.update { state -> state.copy(result = null) } }

    fun open() {
        loadJob?.cancel()
        opened.clear()
        madeTripId = null
        _uiState.value = TripImportUiState()
    }

    fun choose(step: ImportStep) {
        _uiState.update { TripImportUiState(step = step) }
        when (step) {
            ImportStep.ALBUMS -> load { account ->
                online.albums(account).map { albums -> { state: TripImportUiState -> state.copy(albums = albums) } }
            }
            ImportStep.FOLDERS -> loadFolder(null)
            ImportStep.IMMICH -> load {
                online.immichAlbums().map { albums ->
                    { state: TripImportUiState ->
                        state.copy(immichAlbums = albums.orEmpty(), isImmichConnected = albums != null)
                    }
                }
            }
        }
    }

    fun openFolder(folder: PhotoFolder) {
        opened += folder
        loadFolder(folder)
    }

    /** Out of the folder, or of the source. False when there is nothing to go back from. */
    fun back(): Boolean {
        val state = _uiState.value
        if (state.step == null || state.isImporting) return false
        if (opened.isEmpty()) {
            loadJob?.cancel()
            _uiState.value = TripImportUiState()
        } else {
            // Not `removeLast`: on Android it is only there from API 35 on.
            opened.removeAt(opened.lastIndex)
            loadFolder(opened.lastOrNull())
        }
        return true
    }

    fun retry() {
        val step = _uiState.value.step ?: return
        if (step == ImportStep.FOLDERS) loadFolder(opened.lastOrNull()) else choose(step)
    }

    private fun loadFolder(folder: PhotoFolder?) {
        val path = folder?.path.orEmpty()
        _uiState.update { it.copy(path = path, folder = folder, folders = emptyList()) }
        load { account ->
            online.folders(account, path).map { folders -> { state: TripImportUiState -> state.copy(folders = folders) } }
        }
    }

    private fun load(block: suspend (NextcloudAccount) -> Result<(TripImportUiState) -> TripImportUiState>) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val account = sessionUseCase.getCurrentSession()
            val result = if (account == null) null else block(account)
            _uiState.update { state ->
                val loaded = result?.getOrNull()?.invoke(state) ?: state
                loaded.copy(
                    isLoading = false,
                    error = if (result == null) UiMessage.NOT_SIGNED_IN.text()
                        else result.exceptionOrNull()?.uiText(UiMessage.TRIPBOOK_ONLINE_FAILED)
                )
            }
        }
    }

    /** Into the trip with [tripId], or into a new one made as [draft]. */
    fun import(source: PhotoSource, tripId: String?, draft: TripDraft = TripDraft()) {
        if (_uiState.value.isImporting) return
        _uiState.update { it.copy(isImporting = true, error = null) }
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession()
            // It takes a while, and leaving the screen does not mean not wanting the photos.
            val result = if (account == null) null else withContext(NonCancellable) {
                val named = draft.copy(name = draft.name.ifBlank { source.name() })
                val target = tripId ?: madeTripId ?: manageTrips.save(account, named)
                    .onSuccess { madeTripId = it }
                    .getOrElse { return@withContext Result.failure(it) }
                online.importPhotos(account, target, source).map { target to it }
            }
            _uiState.update {
                it.copy(
                    isImporting = false,
                    result = result?.getOrNull(),
                    error = if (result == null) UiMessage.NOT_SIGNED_IN.text()
                        else result.exceptionOrNull()?.uiText(UiMessage.TRIPBOOK_ONLINE_FAILED)
                )
            }
        }
    }

    private fun PhotoSource.name(): String = when (this) {
        is PhotoSource.Album -> name
        is PhotoSource.Folder -> folder.name
        is PhotoSource.Immich -> album.name
        is PhotoSource.ImmichDates -> if (from == to) from else "$from – $to"
    }
}
