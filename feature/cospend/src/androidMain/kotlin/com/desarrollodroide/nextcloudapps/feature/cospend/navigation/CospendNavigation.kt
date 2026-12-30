package com.desarrollodroide.nextcloudapps.feature.cospend.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.CospendAttentionSheet
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.MessageSnackbar
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill.BillActions
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill.BillDetailContent
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill.BillFormActions
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill.BillFormScreen
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.CospendUiState
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.project.BinActions
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.project.BinContent
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.project.ProjectActions
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.project.ProjectContent
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.project.TABS_HEIGHT
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.projects.ProjectsActions
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.projects.ProjectsContent
import com.desarrollodroide.nextcloudapps.feature.cospend.viewmodel.BillFormViewModel
import com.desarrollodroide.nextcloudapps.feature.cospend.viewmodel.CospendViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.GoneContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.UnavailableContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.openOutside
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAvailability
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import kotlinx.serialization.json.Json
import org.koin.compose.viewmodel.koinViewModel

interface CospendNavigator {
    fun navigateUp()
    fun openProject(projectId: String)
    fun openBill(projectId: String, billId: Long)

    /** Without [billId], a new one, which can start as a copy of another one. */
    fun openBillForm(projectId: String, billId: Long? = null, copyOf: Long? = null)
    fun openBin(projectId: String)

    /** The entry of the whole graph: its screens share the ViewModel, and with it the data. */
    fun graphEntry(): NavBackStackEntry
}

fun NavGraphBuilder.cospendNavGraph(navigator: CospendNavigator) {
    val projectId = navArgument(CospendRoutes.PROJECT_ID) { type = NavType.StringType }
    fun idOf(name: String) = navArgument(name) {
        type = NavType.LongType
        defaultValue = 0L
    }
    navigation(route = CospendRoutes.GRAPH, startDestination = CospendRoutes.MAIN) {
        composable(CospendRoutes.MAIN) { entry -> MainRoute(sharedViewModel(navigator, entry), navigator) }

        composable(CospendRoutes.PROJECT, listOf(projectId)) { entry ->
            WithProject(entry.projectId, sharedViewModel(navigator, entry), navigator) { project, state, viewModel ->
                ProjectPane(project, state, viewModel, navigator)
            }
        }

        composable(CospendRoutes.BILL, listOf(projectId, idOf(CospendRoutes.BILL_ID))) { entry ->
            val billId = entry.id(CospendRoutes.BILL_ID)
            WithProject(entry.projectId, sharedViewModel(navigator, entry), navigator) { project, state, viewModel ->
                BillRoute(billId, project, state, viewModel, navigator)
            }
        }

        composable(CospendRoutes.BIN, listOf(projectId)) { entry ->
            WithProject(entry.projectId, sharedViewModel(navigator, entry), navigator) { project, state, viewModel ->
                BinRoute(project, state, viewModel, navigator)
            }
        }

        composable(
            CospendRoutes.BILL_FORM, listOf(projectId, idOf(CospendRoutes.BILL_ID), idOf(CospendRoutes.COPY_OF))
        ) { entry ->
            BillFormRoute(
                entry.projectId, entry.id(CospendRoutes.BILL_ID).takeIf { it != 0L },
                entry.id(CospendRoutes.COPY_OF).takeIf { it != 0L }, sharedViewModel(navigator, entry), navigator
            )
        }
    }
}

private val NavBackStackEntry.projectId: String get() = savedStateHandle.get<String>(CospendRoutes.PROJECT_ID).orEmpty()
private fun NavBackStackEntry.id(name: String): Long = savedStateHandle.get<Long>(name) ?: 0L

@Composable
private fun sharedViewModel(navigator: CospendNavigator, entry: NavBackStackEntry): CospendViewModel {
    val owner = remember(entry) { navigator.graphEntry() }
    return koinViewModel(viewModelStoreOwner = owner)
}

@Composable
private fun MainRoute(viewModel: CospendViewModel, navigator: CospendNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onScreenOpened() }
    if (state.isUnavailable) return Unavailable(state, viewModel::refresh, navigator::navigateUp)

    // With only one there is nothing to choose. Another one that arrives later does not take the user out of it.
    var onlyProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    val single = state.projects.singleOrNull()?.id.takeIf { state.isRead && !state.isLoading }
    LaunchedEffect(single) { if (onlyProjectId == null) onlyProjectId = single }
    val project = (onlyProjectId ?: single)?.let(state::project)
    if (project != null) {
        LaunchedEffect(project.id) { viewModel.openProject(project.id) }
        ProjectPane(project, state, viewModel, navigator)
        return
    }
    var isAttentionOpen by rememberSaveable { mutableStateOf(false) }
    WithSnackbar(state, viewModel) {
        ProjectsContent(
            state = state,
            actions = ProjectsActions(
                onProjectClick = navigator::openProject,
                onRefresh = viewModel::refresh,
                onAttentionClick = { isAttentionOpen = true },
                onBackClick = navigator::navigateUp
            )
        )
    }
    if (isAttentionOpen && state.attention.isNotEmpty()) {
        CospendAttentionSheet(state, projectId = null, viewModel::answer, onDismiss = { isAttentionOpen = false })
    }
}

@Composable
private fun Unavailable(state: CospendUiState, onCheckAgain: () -> Unit, onBackClick: () -> Unit) {
    val context = LocalContext.current
    val isOld = state.availability == CospendAvailability.SERVER_TOO_OLD
    UnavailableContent(
        appName = stringResource(R.string.cospend_title),
        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
        accent = ExpressiveAccent.Lilac,
        title = stringResource(if (isOld) R.string.cospend_server_too_old else R.string.cospend_not_installed),
        text = stringResource(if (isOld) R.string.cospend_server_too_old_text else R.string.cospend_not_installed_text),
        isChecking = state.isRefreshing,
        onCheckAgain = onCheckAgain,
        onBackClick = onBackClick,
        testTag = "co_unavailable",
        storeText = stringResource(R.string.cospend_see_in_app_store),
        onOpenStore = { context.openOutside(APP_STORE.toUri()) }
    )
}

/** A screen of a project. It says so if the project is not there any more. */
@Composable
private fun WithProject(
    projectId: String,
    viewModel: CospendViewModel,
    navigator: CospendNavigator,
    content: @Composable (CospendProject, CospendUiState, CospendViewModel) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onScreenOpened() }
    LaunchedEffect(projectId) { viewModel.openProject(projectId) }
    val project = state.project(projectId)
    if (project != null) {
        content(project, state, viewModel)
    } else {
        GoneContent(
            Icons.AutoMirrored.Outlined.ReceiptLong, stringResource(R.string.cospend_project_is_gone),
            stringResource(R.string.cospend_project_is_gone_hint), state.isRead, navigator::navigateUp,
            testTag = "co_gone"
        )
    }
}

@Composable
private fun ProjectPane(
    project: CospendProject,
    state: CospendUiState,
    viewModel: CospendViewModel,
    navigator: CospendNavigator,
) {
    var isAttentionOpen by rememberSaveable { mutableStateOf(false) }
    WithSnackbar(state, viewModel, bottom = TABS_HEIGHT) {
        ProjectContent(
            project = project,
            // Going from one to another, the expenses are still the ones of the first for a moment.
            state = if (state.openProjectId == project.id) state else state.copy(bills = null, bin = emptyList()),
            actions = ProjectActions(
                onBillClick = { navigator.openBill(project.id, it) },
                onNewBill = { navigator.openBillForm(project.id) },
                onBinClick = { navigator.openBin(project.id) },
                onRefresh = viewModel::refresh,
                onAttentionClick = { isAttentionOpen = true },
                onBackClick = navigator::navigateUp
            )
        )
    }
    if (isAttentionOpen && state.attentionIn(project.id).isNotEmpty()) {
        CospendAttentionSheet(state, project.id, viewModel::answer, onDismiss = { isAttentionOpen = false })
    }
}

@Composable
private fun BillRoute(
    billId: Long,
    project: CospendProject,
    state: CospendUiState,
    viewModel: CospendViewModel,
    navigator: CospendNavigator,
) {
    var isAttentionOpen by rememberSaveable { mutableStateOf(false) }
    val bill = state.bill(billId)
    if (bill == null) {
        GoneContent(
            Icons.AutoMirrored.Outlined.ReceiptLong, stringResource(R.string.cospend_expense_is_gone),
            stringResource(R.string.cospend_expense_is_gone_hint), state.bills != null, navigator::navigateUp,
            testTag = "co_gone"
        )
    } else {
        WithSnackbar(state, viewModel) {
            BillDetailContent(
                bill = bill,
                project = project,
                actions = BillActions(
                    onEdit = { navigator.openBillForm(project.id, billId) },
                    onDuplicate = { navigator.openBillForm(project.id, copyOf = billId) },
                    onMoveToBin = {
                        viewModel.moveToBin(billId)
                        navigator.navigateUp()
                    },
                    onAttentionClick = { isAttentionOpen = true },
                    onBackClick = navigator::navigateUp
                )
            )
        }
    }
    if (isAttentionOpen && state.attentionIn(project.id).isNotEmpty()) {
        CospendAttentionSheet(state, project.id, viewModel::answer, onDismiss = { isAttentionOpen = false })
    }
}

@Composable
private fun BinRoute(
    project: CospendProject,
    state: CospendUiState,
    viewModel: CospendViewModel,
    navigator: CospendNavigator,
) {
    LaunchedEffect(state.openProjectId) { if (state.openProjectId == project.id) viewModel.binOpened() }
    WithSnackbar(state, viewModel) {
        BinContent(
            project = project,
            state = state,
            actions = BinActions(
                onPutBack = viewModel::putBack,
                onDeleteForGood = viewModel::deleteForGood,
                onEmpty = viewModel::emptyBin,
                onRetry = viewModel::binOpened,
                onBackClick = navigator::navigateUp
            )
        )
    }
}

@Composable
private fun BillFormRoute(
    projectId: String,
    billId: Long?,
    copyOf: Long?,
    viewModel: CospendViewModel,
    navigator: CospendNavigator,
) {
    val formViewModel = koinViewModel<BillFormViewModel>()
    val form by formViewModel.uiState.collectAsStateWithLifecycle()
    // The ViewModel outlives a rotation, but not the system closing the app to give its memory to another one.
    var writing by rememberSaveable(stateSaver = writingSaver) { mutableStateOf(null) }
    LaunchedEffect(projectId, billId) {
        writing?.let { (draft, original) -> formViewModel.restore(draft, original) }
        formViewModel.open(projectId, billId, copyOf)
    }
    LaunchedEffect(form.draft, form.original, form.isReady) {
        if (form.isReady) writing = form.draft to form.original
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(form.savedId) {
        if (form.savedId != null) {
            viewModel.billSaved()
            // Nothing is closed from a screen that is still coming in or is not in front any more. Without waiting for
            // it, the form would stay there with nothing else to do.
            lifecycle.withResumed { navigator.navigateUp() }
        }
    }
    BillFormScreen(
        form = form,
        actions = BillFormActions(
            onEdit = formViewModel::edit,
            onToggleOwer = formViewModel::toggleOwer,
            onSave = formViewModel::save,
            onClose = navigator::navigateUp
        )
    )
}

/** With what the ViewModel has to say, on whichever screen of the module is in front. */
@Composable
private fun WithSnackbar(
    state: CospendUiState,
    viewModel: CospendViewModel,
    bottom: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        content()
        MessageSnackbar(
            state.snackbarMessage, viewModel::snackbarShown,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = bottom)
        )
    }
}

/** The expense as it is written and as it was opened. */
private val writingSaver = listSaver<Pair<CospendBillDraft, CospendBillDraft>?, String>(
    save = { bills -> bills?.toList().orEmpty().map { Json.encodeToString(CospendBillDraft.serializer(), it) } },
    restore = { saved -> saved.map { Json.decodeFromString(CospendBillDraft.serializer(), it) }.let { it[0] to it[1] } }
)

private const val APP_STORE = "https://apps.nextcloud.com/apps/cospend"
