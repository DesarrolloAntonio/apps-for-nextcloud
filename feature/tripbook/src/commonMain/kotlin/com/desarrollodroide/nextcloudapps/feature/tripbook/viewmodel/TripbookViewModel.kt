package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.DownloadTripsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.ManagePlacesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.ManageTripsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.SyncTripbookUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookOnlineUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookPreferencesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.matching
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.nextAdventures
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.toItem
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.GpxFile
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.PickedImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.passes
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.HomePoint
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTag
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The places and trips of the account. Everything on screen comes from the database: the network only writes there, and
 * so do the changes of the user, which go up a moment later.
 */
class TripbookViewModel(
    private val managePlaces: ManagePlacesUseCase,
    private val manageTrips: ManageTripsUseCase,
    private val syncTripbook: SyncTripbookUseCase,
    private val online: TripbookOnlineUseCase,
    private val downloads: DownloadTripsUseCase,
    private val sessionUseCase: SessionUseCase,
    private val notices: TripbookNotices,
    private val preferences: TripbookPreferencesUseCase,
    private val clock: TimeSource = TimeSource.Monotonic,
) : ViewModel() {

    private val logger = Logger.withTag("TripbookViewModel")

    private val _uiState = MutableStateFlow(
        TripbookUiState(filter = preferences.startingFilter(), areCollectionsInGrid = preferences.areCollectionsInGrid)
    )
    val uiState: StateFlow<TripbookUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    private val accountMutex = Mutex()
    private var syncJob: Job? = null
    private var syncedAt = clock.markNow()
    private var uploadJob: Job? = null
    private var routeJob: Job? = null
    private var openTripId: String? = null

    /** Done once what is saved has been read: until then nobody knows whether there is something to show. */
    private val libraryRead = CompletableDeferred<Unit>()
    private val tripsRead = CompletableDeferred<Unit>()

    init {
        viewModelScope.launch { notices.all.collect { text -> _uiState.update { it.copy(snackbarMessage = text) } } }
        sync(isRefresh = false)
    }

    // ==================== Session and sync ====================

    /** The account, watching its data from the first time. */
    private suspend fun ensureAccount(): NextcloudAccount? = accountMutex.withLock {
        currentAccount?.let { return@withLock it }
        val account = sessionUseCase.getCurrentSession() ?: return@withLock null
        currentAccount = account
        val images = sessionUseCase.currentSessionInfo()?.let { ImageAccess(it.baseUrl, it.authHeader) }
        _uiState.update { it.copy(images = images) }
        observe(account)
        account
    }

    private fun observe(account: NextcloudAccount) {
        viewModelScope.launch {
            libraryRead.await()
            tripsRead.await()
            _uiState.update { it.copy(isRead = true) }
        }
        viewModelScope.launch {
            managePlaces.observeLibrary(account).collect { library ->
                _uiState.update {
                    it.copy(
                        library = library,
                        isLoading = it.isLoading && library.places.isEmpty(),
                        nextAdventures = library.places.nextAdventures(shown = it.nextAdventures.map { place -> place.id })
                    ).filtered()
                }
                libraryRead.complete(Unit)
            }
        }
        viewModelScope.launch {
            manageTrips.observeTrips(account).collect { trips ->
                _uiState.update { it.copy(allTrips = trips, isLoading = it.isLoading && trips.isEmpty()).filtered() }
                tripsRead.complete(Unit)
            }
        }
        viewModelScope.launch {
            syncTripbook.observePendingCount(account).collect { count -> _uiState.update { it.copy(pendingCount = count) } }
        }
        viewModelScope.launch {
            syncTripbook.observeAttention(account).collect { list -> _uiState.update { it.copy(attention = list) } }
        }
        viewModelScope.launch {
            downloads.observe(account).collect { all -> _uiState.update { it.copy(downloads = all) } }
        }
    }

    /**
     * A screen comes to the front: the app can have been away, and there may be news on the server. It can also be the
     * user going from one screen to another, and the server is not asked for that.
     */
    fun onScreenOpened() {
        if (syncJob?.isActive != true && syncedAt.elapsedNow() > STALE_AFTER) sync(isRefresh = false)
    }

    fun refresh() = sync(isRefresh = true)

    private fun sync(isRefresh: Boolean) {
        syncedAt = clock.markNow()
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshing = isRefresh,
                    isLoading = !isRefresh && it.library.places.isEmpty() && it.allTrips.isEmpty(),
                    error = null
                )
            }
            val account = ensureAccount() ?: run {
                _uiState.update { it.copy(isLoading = false, isRefreshing = false, error = UiMessage.NOT_SIGNED_IN.text()) }
                return@launch
            }
            syncTripbook(account).onSuccess { availability ->
                _uiState.update { it.copy(availability = availability, isLoading = false, isRefreshing = false) }
                downloads.refresh(account)
            }.onFailure { error ->
                logger.w(error) { "Tripbook was not synced" }
                libraryRead.await()
                tripsRead.await()
                _uiState.update {
                    val hasSaved = it.library.isLoaded || it.allTrips.isNotEmpty()
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (hasSaved) null else error.failureText(UiMessage.TRIPBOOK_NOT_SYNCED),
                        snackbarMessage = if (hasSaved) error.withSavedText() else it.snackbarMessage
                    )
                }
            }
        }
    }

    /**
     * What has just been changed goes up a moment later, so that several changes in a row go together. Without a
     * connection it says nothing: the change is saved, and it goes up when there is one.
     */
    private fun uploadSoon(account: NextcloudAccount) {
        uploadJob?.cancel()
        uploadJob = viewModelScope.launch {
            delay(UPLOAD_DELAY_MS)
            // The request that has gone out is not cut by the next change.
            withContext(NonCancellable) {
                syncTripbook(account).onFailure { logger.d { "Left for later: ${it.message}" } }
            }
        }
    }

    /** Leaving the screen does not cancel a change halfway: it only writes on the device. */
    private fun change(failure: UiMessage = UiMessage.TRIPBOOK_CHANGE_NOT_SAVED, block: suspend (NextcloudAccount) -> Result<*>) {
        viewModelScope.launch {
            val account = ensureAccount() ?: return@launch
            withContext(NonCancellable) { block(account) }
                .onSuccess { uploadSoon(account) }
                .onFailure { error -> _uiState.update { it.copy(snackbarMessage = error.failureText(failure)) } }
        }
    }

    // ==================== Places ====================

    private fun TripbookUiState.filtered(): TripbookUiState {
        // One that was open and has been deleted since would leave the list empty for no reason in sight.
        if (library.isLoaded && filter.collectionId != null && openCollection == null) return inCollection(null).filtered()
        val query = tripQuery.trim().lowercase()
        return copy(
            places = library.places.matching(filter),
            trips = allTrips.map { it.toItem() }.filter { trip ->
                trip.passes(tripFilter) && (query.isEmpty() || query in trip.trip.name.lowercase())
            }
        )
    }

    fun setFilter(filter: PlaceFilter) = _uiState.update { it.copy(filter = filter).filtered() }

    fun setQuery(query: String) = setFilter(_uiState.value.filter.copy(query = query))

    /** It is of all the places: a collection that is open closes. */
    fun setStatus(status: PlaceStatus?) = _uiState.update { state ->
        state.inCollection(null).let { it.copy(filter = it.filter.copy(status = status)) }.filtered()
    }

    /** Opens a collection, or with null closes it. */
    fun setCollection(collectionId: String?) = _uiState.update { it.inCollection(collectionId).filtered() }

    /**
     * A collection opens whole, with filters of its own, and the ones of all the places are as they were left when it
     * closes. Only the order goes from one to the other.
     */
    private fun TripbookUiState.inCollection(collectionId: String?): TripbookUiState {
        if (collectionId == filter.collectionId) return this
        val outside = if (filter.collectionId == null) filter else filterOutside ?: PlaceFilter()
        val next = if (collectionId == null) outside else PlaceFilter(collectionId = collectionId)
        return copy(
            filter = next.copy(sort = filter.sort, isAscending = filter.isAscending),
            filterOutside = outside.takeIf { collectionId != null }
        )
    }

    /** Each order starts the way it is usually wanted, whatever way the one before was. */
    fun setSort(sort: PlaceSort) = setOrder(sort, sort.startsAscending)

    fun setAscending(isAscending: Boolean) = setOrder(_uiState.value.filter.sort, isAscending)

    private fun setOrder(sort: PlaceSort, isAscending: Boolean) {
        preferences.saveOrder(sort, isAscending)
        setFilter(_uiState.value.filter.copy(sort = sort, isAscending = isAscending))
    }

    fun setCollectionsInGrid(inGrid: Boolean) {
        preferences.areCollectionsInGrid = inGrid
        _uiState.update { it.copy(areCollectionsInGrid = inGrid) }
    }

    /** Everything again, in the same order. A collection that is open is where the user is, and not a filter. */
    fun clearFilter() =
        setFilter(_uiState.value.filter.let { PlaceFilter(sort = it.sort, isAscending = it.isAscending, collectionId = it.collectionId) })

    fun setVisited(placeId: String, visited: Boolean) = change {
        managePlaces.setStatus(it, placeId, if (visited) PlaceStatus.VISITED else PlaceStatus.PLANNED)
    }

    /** The star that is already set takes the rating away. */
    fun rate(placeId: String, rating: Int) = change {
        val current = _uiState.value.place(placeId)?.place?.rating
        managePlaces.rate(it, placeId, rating.takeIf { stars -> stars != current })
    }

    /** [before] is the text the user started from: what has changed since on the server is not overwritten. */
    fun setDescription(placeId: String, description: String, before: String) =
        change { managePlaces.setDescription(it, placeId, description, before) }

    /**
     * The form saves on its own: this takes what it saved up to the server, and brings its photos. They are the first one
     * of the stop it was made from, if it was, and the [photos] that were chosen.
     */
    fun placeSaved(placeId: String, photos: List<PhotoSuggestion> = emptyList(), fromStopId: String? = null) {
        val account = currentAccount ?: return
        val ofStop = fromStopId?.let { _uiState.value.stop(it) }?.photos?.firstOrNull()
        if (photos.isEmpty() && ofStop == null) return uploadSoon(account)
        viewModelScope.launch {
            val results = withContext(NonCancellable) {
                // The first one that arrives is the cover.
                listOfNotNull(
                    ofStop?.let { online.addTripPhoto(account, placeId, it.id) },
                    photos.ifEmpty { null }?.let { online.importSuggestions(account, placeId, it) }
                )
            }
            results.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { error ->
                _uiState.update { it.copy(snackbarMessage = error.failureText(UiMessage.PHOTO_NOT_ADDED)) }
            }
        }
    }

    /**
     * The images the user has chosen. They are read here, one by one, and not on the screen: with many of them it takes a
     * while, and leaving or turning the phone does not mean not wanting the rest.
     */
    fun addPhotos(placeId: String, images: List<suspend () -> PickedImage?>) = change(UiMessage.PHOTO_NOT_ADDED) { account ->
        var failure: Throwable? = null
        images.forEach { read ->
            val image = read()
            val result = if (image == null) Result.failure(InvalidInputException(UiMessage.PHOTO_NOT_ADDED))
                else managePlaces.addPhoto(account, placeId, image.bytes, image.mime)
            result.onFailure { failure = it }
        }
        // The others are there: what is told is that one is missing.
        failure?.let { error ->
            _uiState.update { it.copy(snackbarMessage = error.failureText(UiMessage.PHOTO_NOT_ADDED)) }
        }
        Result.success(Unit)
    }

    /** From here the drive times are worked out. Null takes it away. */
    fun setHome(home: HomePoint?) = onServer { online.setHome(it, home) }

    fun setPhotoFolder(folder: String) = onServer { online.setPhotoFolder(it, folder) }

    fun setMatchRadius(metres: Int) = onServer { online.setMatchRadius(it, metres) }

    /** With the name of another one, the two are one from then on. */
    fun renameTag(tag: PlaceTag, name: String) = change { managePlaces.renameTag(it, tag, name) }

    fun removeTag(tag: PlaceTag) = change { managePlaces.removeTag(it, tag) }

    /** Whether there is an Immich to take photos from, for the settings. */
    fun loadImmich() {
        viewModelScope.launch { online.immichStatus().onSuccess(::showImmich) }
    }

    /** The server tries the key with Immich before keeping it. */
    fun connectImmich(apiKey: String) = onServer { online.connectImmich(apiKey).onSuccess(::showImmich) }

    fun disconnectImmich() = onServer { online.disconnectImmich().onSuccess(::showImmich) }

    private fun showImmich(status: ImmichStatus) = _uiState.update { it.copy(immich = status) }

    fun deletePlace(placeId: String) {
        val name = _uiState.value.place(placeId)?.place?.name.orEmpty()
        change(UiMessage.PLACE_NOT_DELETED) { account ->
            managePlaces.delete(account, placeId).onSuccess {
                _uiState.update { it.copy(snackbarMessage = UiMessage.PLACE_DELETED.text(name)) }
            }
        }
    }

    fun setCover(placeId: String, photoId: String?) = change { managePlaces.setCover(it, placeId, photoId) }

    fun setCaption(photoId: String, caption: String, before: String) =
        change { managePlaces.setCaption(it, photoId, caption, before) }

    /** One place before or after among the photos of the place. */
    fun movePlacePhoto(placeId: String, photoId: String, by: Int) {
        val order = _uiState.value.place(placeId)?.photos?.map { it.id }.orEmpty().toMutableList()
        val from = order.indexOf(photoId)
        if (from < 0 || from + by !in order.indices) return
        order.add(from + by, order.removeAt(from))
        change { managePlaces.orderPhotos(it, order) }
    }

    fun setInCollection(placeId: String, collectionId: String, isIn: Boolean) =
        change { managePlaces.setInCollection(it, placeId, collectionId, isIn) }

    /** A new collection, with the place already in it. */
    fun saveCollectionWith(placeId: String, collection: PlaceCollection) = change { account ->
        managePlaces.saveCollection(account, collection)
            .fold({ managePlaces.setInCollection(account, placeId, it, true) }, { Result.failure(it) })
    }

    /** Takes the map to the place. If a filter leaves it out, the filter goes. */
    fun showOnMap(placeId: String) {
        if (_uiState.value.places.none { it.id == placeId }) {
            clearFilter()
            setCollection(null)
        }
        _uiState.update { it.copy(placeOnMap = placeId) }
    }

    /** The map is there: from now on it moves on its own. */
    fun placeOnMapShown() = _uiState.update { it.copy(placeOnMap = null) }

    fun deletePhoto(photoId: String) = change { managePlaces.deletePhoto(it, photoId) }

    fun saveCollection(collection: PlaceCollection, before: PlaceCollection? = null) =
        change { managePlaces.saveCollection(it, collection, before) }

    fun deleteCollection(collectionId: String) = change { managePlaces.deleteCollection(it, collectionId) }

    // ==================== Trips ====================

    /**
     * The trip is on screen: its way by road is asked for now, and again each time its stops change. Only once they are
     * on the server, which is the one that works it out. Without a connection the last one stays, or straight lines.
     */
    fun tripOpened(tripId: String) {
        openTripId = tripId
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            uiState.map { state ->
                val stops = state.trip(tripId)?.stops.orEmpty().filter { it.position != null }
                stops.map { it.id to it.position }.takeIf { state.pendingCount == 0 }
            }.distinctUntilChanged().collectLatest { stops ->
                if (stops == null || stops.size < 2) return@collectLatest
                delay(ROUTE_DELAY_MS)
                val account = ensureAccount() ?: return@collectLatest
                manageTrips.refreshRoute(account, tripId).onFailure { logger.d { "No route: ${it.message}" } }
            }
        }
    }

    /** Going from one trip to another, the first one can say that it closes when the second one is already open. */
    fun tripClosed(tripId: String) {
        if (openTripId == tripId) routeJob?.cancel()
    }

    fun setTripFilter(filter: TripFilter) = _uiState.update { it.copy(tripFilter = filter).filtered() }

    fun setTripQuery(query: String) = _uiState.update { it.copy(tripQuery = query).filtered() }

    /*
     * In what follows `before` is what the user had in front when they started. What has changed since on the server is not
     * overwritten, and if it is the same text they are asked.
     */

    /** [onSaved] gets the id of the trip. */
    fun saveTrip(draft: TripDraft, before: TripDraft? = null, onSaved: (String) -> Unit = {}) = change { account ->
        manageTrips.save(account, draft, before).onSuccess(onSaved)
    }

    fun setTripNotes(tripId: String, notes: String, before: String) =
        change { manageTrips.setNotes(it, tripId, notes, before) }

    fun setDayNote(tripId: String, date: String, note: String, before: String) =
        change { manageTrips.setDayNote(it, tripId, date, note, before) }

    fun setTripCover(tripId: String, photoId: String?) = change { manageTrips.setCover(it, tripId, photoId) }

    fun deleteTrip(tripId: String) = change { manageTrips.delete(it, tripId) }

    fun saveStop(draft: StopDraft, before: StopDraft? = null) = change { manageTrips.saveStop(it, draft, before) }

    fun answerSuggestion(stopId: String, placeId: String, wasThere: Boolean) =
        change { manageTrips.answerSuggestion(it, stopId, placeId, wasThere) }

    /** A place that is near may be suggested again. */
    fun forgetStopPlace(stopId: String) = change { manageTrips.forgetStopPlace(it, stopId) }

    fun orderStops(stopIds: List<String>) = change { manageTrips.orderStops(it, stopIds) }

    fun deleteStop(stopId: String) = change { manageTrips.deleteStop(it, stopId) }

    /** The ones that have been added since to where the photos of the trip came from. */
    fun addNewPhotos(tripId: String) {
        val source = _uiState.value.trip(tripId)?.trip?.source ?: return
        onServer { account ->
            online.addNewPhotos(account, tripId, source).onSuccess { added ->
                tell(if (added == 0) UiMessage.NO_NEW_TRIP_PHOTOS.text() else UiMessage.TRIP_PHOTOS_ADDED.count(added))
            }
        }
    }

    /** When and where they were taken, which may have been corrected in the files. */
    fun rereadPhotos(tripId: String) = onServer { account ->
        online.rereadPhotos(account, tripId).onSuccess { changed ->
            tell(if (changed == 0) UiMessage.TRIP_PHOTOS_UP_TO_DATE.text() else UiMessage.TRIP_PHOTOS_UPDATED.count(changed))
        }
    }

    /** What there is of the trip in a file, for other apps of maps. Where it is kept is asked once it is here. */
    fun exportGpx(tripId: String) = onServer { account ->
        online.exportGpx(account, tripId).onSuccess { text ->
            // Without what a file cannot have in its name.
            val name = _uiState.value.trip(tripId)?.trip?.name.orEmpty().replace(NOT_IN_A_FILE_NAME, " ").trim()
            _uiState.update { it.copy(gpx = GpxFile("${name.ifEmpty { "trip" }}.gpx", text)) }
        }
    }

    /** Null when the user has not wanted to keep it after all. */
    fun gpxKept(isSaved: Boolean?) {
        val message = when (isSaved) {
            true -> UiMessage.GPX_SAVED.text()
            false -> UiMessage.GPX_NOT_SAVED.text()
            null -> _uiState.value.snackbarMessage
        }
        _uiState.update { it.copy(gpx = null, snackbarMessage = message) }
    }

    /** The points of the file become stops. [xml] is null if the file could not be read. */
    fun importGpx(tripId: String, xml: String?) = onServer { account ->
        online.importGpx(account, tripId, xml.orEmpty())
            .onSuccess { added -> tell(UiMessage.GPX_STOPS_ADDED.count(added)) }
    }

    private fun tell(message: UiText) = _uiState.update { it.copy(snackbarMessage = message) }

    /** Its photos go to the other one. */
    fun mergeStops(stopId: String, intoId: String) = onServer { online.mergeStops(it, stopId, intoId) }

    /** The photo and the ones after it start a new stop. */
    fun splitStop(stopId: String, fromPhotoId: String) = onServer { online.splitStop(it, stopId, fromPhotoId) }

    fun downloadTrip(tripId: String) = onDevice { downloads.download(it, tripId) }

    fun removeDownload(tripId: String) = onDevice { downloads.remove(it, tripId) }

    private fun onDevice(block: suspend (NextcloudAccount) -> Result<*>) {
        viewModelScope.launch {
            val account = ensureAccount() ?: return@launch
            // Leaving the screen halfway would leave files that nobody knows of any more.
            withContext(NonCancellable) { block(account) }.onFailure { error ->
                _uiState.update { it.copy(snackbarMessage = error.failureText(UiMessage.TRIP_NOT_DOWNLOADED)) }
            }
        }
    }

    /** What only the server does, with the user waiting. One at a time. */
    private fun onServer(block: suspend (NextcloudAccount) -> Result<*>) {
        if (_uiState.value.isWorking) return
        _uiState.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val account = ensureAccount()
            val result = account?.let { withContext(NonCancellable) { block(it) } }
            _uiState.update {
                val error = result?.exceptionOrNull()?.failureText(UiMessage.TRIPBOOK_ONLINE_FAILED)
                it.copy(isWorking = false, snackbarMessage = error ?: it.snackbarMessage)
            }
        }
    }

    fun setPhotoHidden(photoId: String, hidden: Boolean) = change { manageTrips.setPhotoHidden(it, photoId, hidden) }

    fun movePhoto(photoId: String, stopId: String?) = change { manageTrips.movePhoto(it, photoId, stopId) }

    // ==================== What needs the user ====================

    fun answer(attention: TripbookAttention, answer: AttentionAnswer) {
        viewModelScope.launch {
            val account = ensureAccount() ?: return@launch
            _uiState.update { it.copy(answeringRef = attention.ref, answerError = null) }
            val result = withContext(NonCancellable) { syncTripbook.answer(account, attention, answer) }
            _uiState.update {
                it.copy(
                    answeringRef = null,
                    answerError = result.exceptionOrNull()?.failureText(UiMessage.TRIPBOOK_CHANGE_NOT_SAVED)
                )
            }
            if (result.isSuccess) uploadSoon(account)
        }
    }

    fun snackbarShown() = _uiState.update { it.copy(snackbarMessage = null) }

    private companion object {
        const val UPLOAD_DELAY_MS = 2_000L
        val STALE_AFTER = 10.seconds
        const val ROUTE_DELAY_MS = 500L
        val NOT_IN_A_FILE_NAME = Regex("""[\s\\/:*?"<>|]+""")
    }
}
