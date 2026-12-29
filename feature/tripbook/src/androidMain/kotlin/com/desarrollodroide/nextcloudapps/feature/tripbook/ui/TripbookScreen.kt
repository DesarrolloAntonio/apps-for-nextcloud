package com.desarrollodroide.nextcloudapps.feature.tripbook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.keptWhile
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.PlacesMapContent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImportStep
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.CollectionDialog
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.CollectionsContent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.DeleteCollectionDialog
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.DeletePlaceDialog
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlaceActions
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlaceCollectionsSheet
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlaceDetailContent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlaceFiltersSheet
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlacePhotoActions
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlacesActions
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlacesContent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips.GpxSaver
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips.TripActions
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips.TripContent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips.TripFormSheet
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips.TripImportSheet
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips.TripsContent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips.rememberGpxPicker
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripbookViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.FloatingTab
import com.desarrollodroide.nextcloudapps.feature.ui.components.FloatingTabs
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import com.desarrollodroide.nextcloudapps.tripbook.R
import kotlinx.serialization.json.Json

enum class TripbookSection { PLACES, COLLECTIONS, TRIPS, MAP }

/**
 * Places, collections, trips and map. On a phone each one takes the whole screen and what is opened goes on top of it; from 840 dp the
 * sidebar takes the place of the bar at the bottom, and from 1200 dp the place that is opened stays beside the list.
 */
@Composable
fun TripbookScreen(
    viewModel: TripbookViewModel,
    onBackClick: () -> Unit,
    onOpenPlace: (String) -> Unit,
    /** Null for a new one. */
    onOpenPlaceForm: (String?) -> Unit,
    /** The form of a new place that starts with what there is of the stop. */
    onSaveStopAsPlace: (stopId: String) -> Unit,
    onOpenTrip: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val window = currentWindowAdaptiveInfo(supportLargeAndXLargeWidth = true).windowSizeClass
    val hasSidebar = window.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    val hasDetailPane = window.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND)

    var section by rememberSaveable { mutableStateOf(TripbookSection.PLACES) }
    var selectedPlaceId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTripId by rememberSaveable { mutableStateOf<String?>(null) }
    var isMakingTrip by rememberSaveable { mutableStateOf(false) }
    var importedTrip by rememberSaveable(stateSaver = importedTripSaver) { mutableStateOf(null) }
    // What is half-written in a place or a trip is still there after looking at another one.
    val panes = rememberSaveableStateHolder()
    var areFiltersOpen by rememberSaveable { mutableStateOf(false) }
    var isAttentionOpen by rememberSaveable { mutableStateOf(false) }
    // The collection that is open in its dialog, by its id; an empty one is a new one.
    var editedCollectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletedCollectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var collectionsOfId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletedPlaceId by rememberSaveable { mutableStateOf<String?>(null) }
    // Asked for from here or from the screen of the place, which is on top of this one.
    LaunchedEffect(state.placeOnMap) { if (state.placeOnMap != null) section = TripbookSection.MAP }

    val availability = state.availability
    if (availability != null && availability != TripbookAvailability.AVAILABLE) {
        TripbookUnavailableContent(availability, state.isRefreshing, viewModel::refresh, onBackClick)
        return
    }

    val collection = state.openCollection
    val closeCollection = { if (state.filter.collectionId != null) viewModel.setCollection(null) }
    val openPlace = { id: String -> if (hasDetailPane) selectedPlaceId = id else onOpenPlace(id) }
    // With the sidebar in view the trip takes the place of the gallery.
    val openTrip = { id: String ->
        if (hasSidebar) {
            section = TripbookSection.TRIPS
            selectedTripId = id
        } else {
            onOpenTrip(id)
        }
    }
    val actions = PlacesActions(
        onPlaceClick = openPlace,
        onNewPlace = { onOpenPlaceForm(null) },
        onQueryChange = viewModel::setQuery,
        onStatusChange = viewModel::setStatus,
        onSortChange = viewModel::setSort,
        onAscendingChange = viewModel::setAscending,
        onFiltersClick = { areFiltersOpen = true },
        onSettingsClick = onOpenSettings,
        onClearFilter = viewModel::clearFilter,
        onRefresh = viewModel::refresh,
        onAttentionClick = { isAttentionOpen = true },
        onSeeOnMap = { section = TripbookSection.MAP },
        onEditPlace = { onOpenPlaceForm(it) },
        onVisitedChange = viewModel::setVisited,
        onChooseCollections = { collectionsOfId = it },
        onShowOnMap = viewModel::showOnMap,
        onDeletePlace = { deletedPlaceId = it },
        onEditCollection = { editedCollectionId = it.id },
        onDeleteCollection = { deletedCollectionId = it.id }
    )
    // What is open beside the list, also when it has been deleted elsewhere while the user is writing in it.
    var isWritingInTrip by remember(selectedTripId) { mutableStateOf(false) }
    var isWritingInPlace by remember(selectedPlaceId) { mutableStateOf(false) }
    val trip = keptWhile(isWritingInTrip, selectedTripId, selectedTripId?.let(state::trip))
    val place = keptWhile(isWritingInPlace, selectedPlaceId, selectedPlaceId?.let(state::place))
    val content: @Composable (Modifier) -> Unit = { modifier ->
        val arrow = onBackClick.takeIf { !hasSidebar }
        val covered = if (hasSidebar) 0.dp else TABS_HEIGHT
        when (section) {
            // Coming back from one, the list is where it was.
            TripbookSection.COLLECTIONS if collection == null -> panes.SaveableStateProvider("collections") {
                CollectionsContent(
                    state = state,
                    onCollectionClick = viewModel::setCollection,
                    onNewCollection = { editedCollectionId = "" },
                    onGridChange = viewModel::setCollectionsInGrid,
                    onRefresh = viewModel::refresh,
                    onBackClick = arrow,
                    bottomPadding = if (hasSidebar) FAB_HEIGHT else covered,
                    modifier = modifier
                )
            }
            TripbookSection.PLACES, TripbookSection.COLLECTIONS -> PlacesContent(
                state = state,
                actions = actions,
                onBackClick = if (collection != null) closeCollection else arrow,
                selectedPlaceId = selectedPlaceId.takeIf { hasDetailPane },
                showChips = !hasSidebar,
                bottomPadding = if (hasSidebar) FAB_HEIGHT else covered,
                modifier = modifier
            )
            TripbookSection.TRIPS -> {
                if (trip != null) {
                    panes.SaveableStateProvider(trip.trip.id) {
                        TripPane(
                            trip, viewModel, onOpenPlace, onSaveStopAsPlace, { selectedTripId = null }, hasDetailPane, modifier,
                            onBackClick = { selectedTripId = null }.takeIf { !hasSidebar },
                            isGone = state.trip(trip.trip.id) == null, onWritingChange = { isWritingInTrip = it }
                        )
                    }
                } else {
                    TripsContent(
                        state = state,
                        onTripClick = openTrip,
                        onNewTrip = { isMakingTrip = true },
                        onFilterChange = viewModel::setTripFilter,
                        onQueryChange = viewModel::setTripQuery,
                        onRefresh = viewModel::refresh,
                        onAttentionClick = { isAttentionOpen = true },
                        onBackClick = arrow,
                        bottomPadding = if (hasSidebar) FAB_HEIGHT else covered,
                        modifier = modifier
                    )
                }
            }
            TripbookSection.MAP -> PlacesMapContent(
                state = state,
                onPlaceClick = openPlace,
                onQueryChange = viewModel::setQuery,
                onStatusChange = viewModel::setStatus,
                onFiltersClick = { areFiltersOpen = true },
                onCloseCollection = closeCollection,
                onBackClick = arrow,
                onPlaceShown = viewModel::placeOnMapShown,
                bottomPadding = if (hasSidebar) FAB_HEIGHT else covered,
                modifier = modifier
            )
        }
    }
    val fab: @Composable () -> Unit = {
        when (section) {
            TripbookSection.TRIPS -> AppCreateFab(
                contentDescription = stringResource(R.string.tripbook_new_trip),
                onClick = { isMakingTrip = true },
                modifier = Modifier.testTag("tb_new_trip")
            )
            TripbookSection.COLLECTIONS if collection == null -> AppCreateFab(
                contentDescription = stringResource(R.string.tripbook_new_collection),
                onClick = { editedCollectionId = "" },
                modifier = Modifier.testTag("tb_new_collection")
            )
            else -> AppCreateFab(
                contentDescription = stringResource(R.string.tripbook_new_place),
                onClick = { onOpenPlaceForm(null) },
                modifier = Modifier.testTag("tb_new_place")
            )
        }
    }

    // They are sections and not screens: back goes to the first one before leaving.
    val showAllPlaces = {
        closeCollection()
        section = TripbookSection.PLACES
    }
    BackHandler(enabled = section != TripbookSection.PLACES, onBack = showAllPlaces)
    BackHandler(enabled = section == TripbookSection.COLLECTIONS && collection != null, onBack = closeCollection)
    val isTripOpen = section == TripbookSection.TRIPS && trip != null
    BackHandler(enabled = isTripOpen) { selectedTripId = null }
    // It is opened beside the list. When the window gets too narrow for the two, it takes the place of the list: it would
    // go out of sight with what is being written in it.
    val openedPlace = place?.takeIf { !isTripOpen }
    // What is chosen in the sidebar would be behind it.
    val uncover = { if (!hasDetailPane) selectedPlaceId = null }
    val placePane: @Composable (PlaceItem, Modifier) -> Unit = { item, modifier ->
        BackHandler { selectedPlaceId = null }
        panes.SaveableStateProvider(item.id) {
            PlaceDetailContent(
                item = item,
                visits = state.visitsTo(item.id),
                collections = state.library.collections,
                images = state.images,
                actions = placeActions(
                    viewModel, item.id, onOpenPlaceForm, onShowOnMap = { if (!hasDetailPane) selectedPlaceId = null }
                ) { selectedPlaceId = null },
                onBackClick = { selectedPlaceId = null },
                modifier = modifier,
                isGone = state.place(item.id) == null,
                onWritingChange = { isWritingInPlace = it }
            )
        }
    }

    // There is no room for the list beside it.
    val isCovered = openedPlace != null && !hasDetailPane
    Box(Modifier.fillMaxSize()) {
        // The same rows for every width: what is being written is kept by where it is in here, and with another structure
        // turning a tablet would leave it behind.
        Row(Modifier.fillMaxSize()) {
            if (hasSidebar) {
                TripbookSidebar(
                    state = state,
                    section = section,
                    selectedTripId = selectedTripId,
                    onSection = {
                        uncover()
                        closeCollection()
                        section = it
                        selectedTripId = null
                    },
                    onTrip = openTrip,
                    onStatus = {
                        uncover()
                        section = TripbookSection.PLACES
                        viewModel.setStatus(it)
                    },
                    onCollection = {
                        uncover()
                        section = TripbookSection.COLLECTIONS
                        viewModel.setCollection(it)
                    },
                    onBackClick = onBackClick,
                    modifier = Modifier.width(300.dp).fillMaxHeight()
                )
            }
            if (!isCovered) {
                Box(Modifier.weight(1f)) {
                    content(Modifier.fillMaxSize())
                    if (hasSidebar && !isTripOpen) {
                        Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(24.dp)) { fab() }
                    }
                }
            }
            if (openedPlace != null) {
                placePane(openedPlace, if (hasDetailPane) Modifier.width(420.dp) else Modifier.weight(1f))
            }
        }
        if (!hasSidebar && !isCovered && !isTripOpen) {
            FloatingTabs(
                tabs = listOf(
                    FloatingTab(
                        Icons.Filled.Place, stringResource(R.string.tripbook_places), section == TripbookSection.PLACES,
                        onClick = showAllPlaces, testTag = "tb_tab_places"
                    ),
                    FloatingTab(
                        Icons.Filled.Folder, stringResource(R.string.tripbook_collections),
                        section == TripbookSection.COLLECTIONS,
                        onClick = { section = TripbookSection.COLLECTIONS }, testTag = "tb_tab_collections"
                    ),
                    FloatingTab(
                        Icons.Filled.Luggage, stringResource(R.string.tripbook_trips), section == TripbookSection.TRIPS,
                        onClick = { section = TripbookSection.TRIPS }, testTag = "tb_tab_trips"
                    ),
                    FloatingTab(
                        Icons.Filled.Map, stringResource(R.string.tripbook_map), section == TripbookSection.MAP,
                        onClick = {
                            closeCollection()
                            section = TripbookSection.MAP
                        },
                        testTag = "tb_tab_map"
                    )
                ),
                floatingActionButton = fab,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp)
            )
        }
        TripbookSnackbar(
            viewModel,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (hasSidebar) 0.dp else TABS_HEIGHT)
        )
    }

    if (isMakingTrip) {
        TripFormSheet(
            draft = TripDraft(),
            onDismiss = { isMakingTrip = false },
            onImport = { draft, step ->
                isMakingTrip = false
                importedTrip = draft to step
            }
        ) { draft, _ ->
            isMakingTrip = false
            viewModel.saveTrip(draft, onSaved = openTrip)
        }
    }
    importedTrip?.let { (draft, step) ->
        TripImportSheet(null, draft, step, onDismiss = { importedTrip = null }) { id ->
            importedTrip = null
            openTrip(id)
        }
    }
    if (areFiltersOpen) {
        PlaceFiltersSheet(
            state = state,
            onFilterChange = viewModel::setFilter,
            onClear = viewModel::clearFilter,
            onDismiss = { areFiltersOpen = false }
        )
    }
    // Closed with its last question. Otherwise the next one, hours later, would open it over whatever is being done.
    LaunchedEffect(state.attention.isEmpty()) { if (state.attention.isEmpty()) isAttentionOpen = false }
    if (isAttentionOpen && state.attention.isNotEmpty()) {
        TripbookAttentionSheet(state, onAnswer = viewModel::answer, onDismiss = { isAttentionOpen = false })
    }
    val collections = state.library.collections.map { it.collection }
    editedCollectionId?.let { id ->
        CollectionDialog(
            collections.firstOrNull { it.id == id } ?: PlaceCollection(),
            onDismiss = { editedCollectionId = null }
        ) { collection, before ->
            editedCollectionId = null
            viewModel.saveCollection(collection, before.takeIf { it.id.isNotEmpty() })
        }
    }
    collectionsOfId?.let(state::place)?.let { item ->
        PlaceCollectionsSheet(
            item, state.library.collections,
            onChange = { collection, isIn -> viewModel.setInCollection(item.id, collection, isIn) },
            onNewCollection = { viewModel.saveCollectionWith(item.id, it) },
            onDismiss = { collectionsOfId = null }
        )
    }
    deletedPlaceId?.let(state::place)?.let { item ->
        DeletePlaceDialog(item.place.name, onDismiss = { deletedPlaceId = null }) {
            deletedPlaceId = null
            viewModel.deletePlace(item.id)
        }
    }
    deletedCollectionId?.let { id -> collections.firstOrNull { it.id == id } }?.let { collection ->
        DeleteCollectionDialog(collection, onDismiss = { deletedCollectionId = null }) {
            deletedCollectionId = null
            viewModel.deleteCollection(collection.id)
        }
    }
}

/**
 * What can be done with the place that is open, wherever it is. [onDeleted] is told at once: its screen has to close.
 *
 * It is a composable for its lambdas to be kept: new ones each time would draw the whole place again with any change of
 * the state.
 */
@Composable
internal fun placeActions(
    viewModel: TripbookViewModel,
    placeId: String,
    onOpenPlaceForm: (String?) -> Unit,
    onShowOnMap: () -> Unit,
    onDeleted: () -> Unit,
) = PlaceActions(
    onEdit = { onOpenPlaceForm(placeId) },
    onVisitedChange = { viewModel.setVisited(placeId, it) },
    onRate = { viewModel.rate(placeId, it) },
    onDescriptionChange = { text, before -> viewModel.setDescription(placeId, text, before) },
    onDelete = {
        viewModel.deletePlace(placeId)
        onDeleted()
    },
    onCollectionChange = { collection, isIn -> viewModel.setInCollection(placeId, collection, isIn) },
    onNewCollection = { viewModel.saveCollectionWith(placeId, it) },
    onShowOnMap = {
        viewModel.showOnMap(placeId)
        onShowOnMap()
    },
    photos = PlacePhotoActions(
        onAdd = { viewModel.addPhotos(placeId, it) },
        onSetCover = { viewModel.setCover(placeId, it) },
        onMove = { photo, by -> viewModel.movePlacePhoto(placeId, photo, by) },
        onSetCaption = viewModel::setCaption,
        onDelete = viewModel::deletePhoto
    )
)

/** A trip with all that can be done with it. While it is in view its way by road is kept up to date. */
@Composable
internal fun TripPane(
    trip: TripDetails,
    viewModel: TripbookViewModel,
    onOpenPlace: (String) -> Unit,
    onSaveStopAsPlace: (stopId: String) -> Unit,
    onClose: () -> Unit,
    isWide: Boolean,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
    isGone: Boolean = false,
    onWritingChange: (Boolean) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val id = trip.trip.id
    val pickGpx = rememberGpxPicker { viewModel.importGpx(id, it) }
    GpxSaver(state.gpx, viewModel::gpxKept)
    LifecycleStartEffect(id) {
        viewModel.tripOpened(id)
        onStopOrDispose { viewModel.tripClosed(id) }
    }
    TripContent(
        trip = trip,
        places = state.library.places,
        images = state.images,
        isWide = isWide,
        download = state.downloads[id],
        isGone = isGone,
        isHomeSet = state.library.settings.home != null,
        onWritingChange = onWritingChange,
        onBackClick = onBackClick,
        modifier = modifier,
        actions = TripActions(
            onSaveTrip = { draft, before -> viewModel.saveTrip(draft, before) },
            onNotesChange = { text, before -> viewModel.setTripNotes(id, text, before) },
            onDayNoteChange = { date, note, before -> viewModel.setDayNote(id, date, note, before) },
            onDelete = {
                viewModel.deleteTrip(id)
                onClose()
            },
            onSaveStop = { draft, before -> viewModel.saveStop(draft, before.takeIf { it.id != null }) },
            onDeleteStop = viewModel::deleteStop,
            onOrderStops = viewModel::orderStops,
            onAnswerSuggestion = viewModel::answerSuggestion,
            onSaveAsPlace = onSaveStopAsPlace,
            onForgetPlace = viewModel::forgetStopPlace,
            onOpenPlace = onOpenPlace,
            onHidePhoto = viewModel::setPhotoHidden,
            onMovePhoto = viewModel::movePhoto,
            onSetCover = { viewModel.setTripCover(id, it) },
            onAddNewPhotos = { viewModel.addNewPhotos(id) },
            onRereadPhotos = { viewModel.rereadPhotos(id) },
            onExportGpx = { viewModel.exportGpx(id) },
            onImportGpx = pickGpx,
            onMergeStops = viewModel::mergeStops,
            onSplitStop = viewModel::splitStop,
            onDownload = { viewModel.downloadTrip(id) },
            onRemoveDownload = { viewModel.removeDownload(id) }
        )
    )
}

/** What the ViewModel has to say, on whichever screen of the module is in front. */
@Composable
internal fun TripbookSnackbar(viewModel: TripbookViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val host = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { message ->
            host.showSnackbar(message.asString(resources))
            viewModel.snackbarShown()
        }
    }
    SnackbarHost(host, modifier)
    if (state.isWorking) WaitingDialog()
}

/** The server is doing something that cannot be left halfway. */
@Composable
private fun WaitingDialog() {
    Dialog(onDismissRequest = { }) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                CircularProgressIndicator()
                Text(stringResource(R.string.tripbook_working), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** A trip that is being made from photos, and where from. */
private val importedTripSaver = listSaver<Pair<TripDraft, ImportStep>?, String>(
    save = { it?.let { (draft, step) -> listOf(Json.encodeToString(TripDraft.serializer(), draft), step.name) }.orEmpty() },
    restore = { (draft, step) -> Json.decodeFromString(TripDraft.serializer(), draft) to ImportStep.valueOf(step) }
)

/** What the tabs and their button cover at the bottom. */
private val TABS_HEIGHT = 88.dp
private val FAB_HEIGHT = 96.dp
