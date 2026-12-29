package com.desarrollodroide.nextcloudapps.feature.tripbook.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Place
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.TripPane
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.TripbookScreen
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.TripbookSettingsActions
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.TripbookSettingsContent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.TripbookSnackbar
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.keptWhile
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.point
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.placeActions
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlaceDetailContent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlaceFormActions
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PlaceFormScreen
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.AddressSearchViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.PlaceFormViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripbookViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GoneContent
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.toPlaceDraft
import com.desarrollodroide.nextcloudapps.tripbook.R
import kotlinx.serialization.json.Json
import org.koin.compose.viewmodel.koinViewModel

interface TripbookNavigator {
    fun navigateUp()
    fun openPlace(placeId: String)

    /** The first screen, without the ones on top of it. */
    fun backToMain()

    /** Null for a new one, that can start with what there is of a stop of a trip. */
    fun openPlaceForm(placeId: String?, fromStopId: String? = null)
    fun openTrip(tripId: String)
    fun openSettings()

    /** The entry of the whole graph: its screens share the ViewModel, and with it the filters and the data. */
    fun graphEntry(): NavBackStackEntry
}

fun NavGraphBuilder.tripbookNavGraph(navigator: TripbookNavigator) {
    navigation(route = TripbookRoutes.GRAPH, startDestination = TripbookRoutes.MAIN) {
        composable(TripbookRoutes.MAIN) { entry ->
            TripbookScreen(
                viewModel = sharedViewModel(navigator, entry),
                onBackClick = navigator::navigateUp,
                onOpenPlace = navigator::openPlace,
                onOpenPlaceForm = { navigator.openPlaceForm(it) },
                onSaveStopAsPlace = { navigator.openPlaceForm(null, fromStopId = it) },
                onOpenTrip = navigator::openTrip,
                onOpenSettings = navigator::openSettings
            )
        }

        composable(
            route = TripbookRoutes.PLACE,
            arguments = listOf(navArgument(TripbookRoutes.PLACE_ID) { type = NavType.StringType })
        ) { entry ->
            val placeId = entry.savedStateHandle.get<String>(TripbookRoutes.PLACE_ID).orEmpty()
            PlaceRoute(placeId, sharedViewModel(navigator, entry), navigator)
        }

        composable(
            route = TripbookRoutes.TRIP,
            arguments = listOf(navArgument(TripbookRoutes.TRIP_ID) { type = NavType.StringType })
        ) { entry ->
            val tripId = entry.savedStateHandle.get<String>(TripbookRoutes.TRIP_ID).orEmpty()
            TripRoute(tripId, sharedViewModel(navigator, entry), navigator)
        }

        composable(
            route = TripbookRoutes.PLACE_FORM,
            arguments = listOf(
                navArgument(TripbookRoutes.PLACE_ID) {
                    type = NavType.StringType
                    nullable = true
                },
                navArgument(TripbookRoutes.STOP_ID) {
                    type = NavType.StringType
                    nullable = true
                }
            )
        ) { entry ->
            val placeId = entry.savedStateHandle.get<String>(TripbookRoutes.PLACE_ID)
            val stopId = entry.savedStateHandle.get<String>(TripbookRoutes.STOP_ID)
            PlaceFormRoute(placeId, stopId, sharedViewModel(navigator, entry), navigator)
        }

        composable(TripbookRoutes.SETTINGS) { entry -> SettingsRoute(sharedViewModel(navigator, entry), navigator) }
    }
}

@Composable
private fun sharedViewModel(navigator: TripbookNavigator, entry: NavBackStackEntry): TripbookViewModel {
    val owner = remember(entry) { navigator.graphEntry() }
    val viewModel = koinViewModel<TripbookViewModel>(viewModelStoreOwner = owner)
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onScreenOpened() }
    return viewModel
}

@Composable
private fun PlaceRoute(placeId: String, viewModel: TripbookViewModel, navigator: TripbookNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var isWriting by remember { mutableStateOf(false) }
    val item = keptWhile(isWriting, placeId, state.place(placeId))
    Box(Modifier.fillMaxSize()) {
        if (item != null) {
            PlaceDetailContent(
                item = item,
                visits = state.visitsTo(placeId),
                collections = state.library.collections,
                images = state.images,
                actions = placeActions(viewModel, placeId, { navigator.openPlaceForm(it) }, navigator::backToMain, navigator::navigateUp),
                onBackClick = navigator::navigateUp,
                isGone = state.place(placeId) == null,
                onWritingChange = { isWriting = it }
            )
        } else {
            GoneContent(
                Icons.Filled.Place, stringResource(R.string.tripbook_place_is_gone),
                stringResource(R.string.tripbook_is_gone_hint), state.isRead, navigator::navigateUp, testTag = "tb_gone"
            )
        }
        TripbookSnackbar(viewModel, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@Composable
private fun TripRoute(tripId: String, viewModel: TripbookViewModel, navigator: TripbookNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var isWriting by remember { mutableStateOf(false) }
    val trip = keptWhile(isWriting, tripId, state.trip(tripId))
    Box(Modifier.fillMaxSize()) {
        if (trip != null) {
            TripPane(
                trip = trip,
                viewModel = viewModel,
                onOpenPlace = navigator::openPlace,
                onSaveStopAsPlace = { navigator.openPlaceForm(null, fromStopId = it) },
                onClose = navigator::navigateUp,
                isWide = false,
                onBackClick = navigator::navigateUp,
                isGone = state.trip(tripId) == null,
                onWritingChange = { isWriting = it }
            )
        } else {
            GoneContent(
                Icons.Filled.Luggage, stringResource(R.string.tripbook_trip_is_gone),
                stringResource(R.string.tripbook_is_gone_hint), state.isRead, navigator::navigateUp, testTag = "tb_gone"
            )
        }
        TripbookSnackbar(viewModel, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@Composable
private fun PlaceFormRoute(
    placeId: String?,
    fromStopId: String?,
    viewModel: TripbookViewModel,
    navigator: TripbookNavigator
) {
    val formViewModel = koinViewModel<PlaceFormViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val form by formViewModel.uiState.collectAsStateWithLifecycle()
    // The ViewModel outlives a rotation, but not the system closing the app to give its memory to another one.
    var writing by rememberSaveable(stateSaver = writingSaver) { mutableStateOf(null) }
    LaunchedEffect(placeId) {
        writing?.let { (draft, original) -> formViewModel.restore(draft, original) }
        val fromStop = fromStopId?.let { viewModel.uiState.value.stop(it) }
        formViewModel.open(placeId, fromStop?.toPlaceDraft() ?: PlaceDraft())
    }
    LaunchedEffect(form.draft, form.original, form.isReady) {
        if (form.isReady) writing = form.draft to form.original
    }
    LaunchedEffect(form.savedId) {
        form.savedId?.let { id ->
            navigator.navigateUp()
            viewModel.placeSaved(id, form.photosToImport, form.original.fromStopId)
        }
    }
    PlaceFormScreen(
        form = form,
        nearby = remember(state.library) { state.library.places.mapNotNull { it.place.point } },
        actions = PlaceFormActions(
            onEdit = formViewModel::edit,
            onTagText = formViewModel::setTagText,
            onAddTag = formViewModel::addTag,
            onRemoveTag = formViewModel::removeTag,
            onToggleCollection = formViewModel::toggleCollection,
            onSaveCategory = formViewModel::saveCategory,
            onDeleteCategory = formViewModel::deleteCategory,
            onNewCollection = { collection -> formViewModel.createCollection(collection) },
            onSave = formViewModel::save,
            onClose = navigator::navigateUp,
            onFillIn = formViewModel::fillIn,
            onStopFillingIn = formViewModel::stopFillingIn,
            onToggleSuggestion = formViewModel::toggleSuggestion,
            onFindLocations = formViewModel::findLocations,
            onChooseLocation = formViewModel::chooseLocation,
            onCloseLocations = formViewModel::closeLocations
        )
    )
}

@Composable
private fun SettingsRoute(viewModel: TripbookViewModel, navigator: TripbookNavigator) {
    val searchViewModel = koinViewModel<AddressSearchViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val search by searchViewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadImmich() }
    Box(Modifier.fillMaxSize()) {
        TripbookSettingsContent(
            settings = state.library.settings,
            tags = remember(state.library) { state.library.tags },
            immich = state.immich,
            isSaving = state.isWorking,
            search = search,
            nearby = remember(state.library) { state.library.places.mapNotNull { it.place.point } },
            actions = TripbookSettingsActions(
                onQueryChange = searchViewModel::setQuery,
                onSearch = searchViewModel::search,
                onCloseFound = searchViewModel::closeFound,
                onHomeChange = {
                    searchViewModel.clear()
                    viewModel.setHome(it)
                },
                onPhotoFolderChange = viewModel::setPhotoFolder,
                onMatchRadiusChange = viewModel::setMatchRadius,
                onRenameTag = viewModel::renameTag,
                onRemoveTag = viewModel::removeTag,
                onConnectImmich = viewModel::connectImmich,
                onDisconnectImmich = viewModel::disconnectImmich,
                onBackClick = navigator::navigateUp
            )
        )
        TripbookSnackbar(viewModel, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

/** The place as it is written and as it was opened. */
private val writingSaver = listSaver<Pair<PlaceDraft, PlaceDraft>?, String>(
    save = { places -> places?.toList().orEmpty().map { Json.encodeToString(PlaceDraft.serializer(), it) } },
    restore = { saved -> saved.map { Json.decodeFromString(PlaceDraft.serializer(), it) }.let { it[0] to it[1] } }
)
