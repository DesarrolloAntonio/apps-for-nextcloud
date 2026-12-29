package com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TasksPane
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.fullText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.text
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.AddTaskSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.FIRST_LIST_COLOR
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.ListChoiceSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.NewListSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.ProblemsSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.TaskDraftSaver
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.newListId
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskDraft
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TasksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyDetailPane
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch

/**
 * Where one is, as the scaffold keeps it: a task, or what is shown in its list. It is a number because it has to
 * survive the death of the process: the positive ones are a list, the negative ones a view.
 */
internal fun TasksView.asPlace(): Long = -(ordinal + 1L)
private fun Long.asView(): TasksView = if (this > 0) TasksView.LIST else TasksView.entries[(-this - 1).toInt()]

/**
 * On a phone, one thing at a time: the bar at the bottom goes between today, the week and the lists, and from there to
 * a list and to a task. On a tablet the lists stay at the left, and the open task goes next to its list if it fits.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun TasksAdaptiveScreen(
    viewModel: TasksViewModel,
    listsViewModel: TaskListsViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Without asking for it, a window is never told to be wider than "expanded".
    val window = currentWindowAdaptiveInfo(supportLargeAndXLargeWidth = true)
    val isExpanded = window.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    val fitsThree = window.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND)
    val directive = calculatePaneScaffoldDirective(window).let {
        if (fitsThree) it.copy(maxHorizontalPartitions = 3) else it
    }
    val navigator = rememberListDetailPaneScaffoldNavigator<Long>(scaffoldDirective = directive)
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var isNewListOpen by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = OptionalDraftSaver) { mutableStateOf<TaskDraft?>(null) }
    var isProblemsOpen by rememberSaveable { mutableStateOf(false) }
    val doing = rememberListsDoing()
    val actions = rememberTaskActions(viewModel, listsViewModel) { draft = viewModel.newDraft(parentId = it) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onScreenOpened() }

    // The scaffold says where one is, and the ViewModel follows: after the death of the process the first one comes
    // back to its place and the second one starts from nothing.
    val place = navigator.currentDestination
    LaunchedEffect(place?.pane, place?.contentKey, tab, isExpanded) {
        val key = place?.contentKey
        when (place?.pane) {
            ListDetailPaneScaffoldRole.Extra -> key?.let(viewModel::openTask)
            ListDetailPaneScaffoldRole.Detail -> {
                viewModel.closeTask()
                key?.let { viewModel.goTo(it.asView(), it.takeIf { id -> id > 0 }) }
            }
            else -> {
                viewModel.closeTask()
                // A tablet always has something next to the lists.
                if (isExpanded) navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, TasksView.TODAY.asPlace())
                else tab.view?.let { viewModel.goTo(it, null) }
            }
        }
    }

    // The first list is created without asking, as the web does: without one there is nothing to do here.
    val firstListName = stringResource(R.string.tasks_first_list_name)
    LaunchedEffect(state.needsFirstList) {
        if (state.needsFirstList) viewModel.createList(NewTaskList(newListId(), firstListName, FIRST_LIST_COLOR))
    }
    // The sheet closes when the list is there, and not before: with a failure, what was written stays.
    var wasCreating by remember { mutableStateOf(false) }
    LaunchedEffect(state.isCreatingList) {
        if (wasCreating && !state.isCreatingList && state.createListError == null) isNewListOpen = false
        wasCreating = state.isCreatingList
    }

    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let {
            snackbar.showSnackbar(it.asString(resources))
            viewModel.clearSnackbar()
        }
    }

    val undoLabel = stringResource(R.string.tasks_undo)
    val undoText = state.undoOffer?.let { offer ->
        offer.next?.let { stringResource(R.string.tasks_done_next, it.fullText(state.now)) } ?: offer.message.asString()
    }
    LaunchedEffect(state.undoOffer) {
        // It goes when the offer does: the ViewModel counts the time.
        val offer = state.undoOffer ?: return@LaunchedEffect
        val answer = snackbar.showSnackbar(undoText.orEmpty(), undoLabel, duration = SnackbarDuration.Indefinite)
        if (answer == SnackbarResult.ActionPerformed) viewModel.undo(offer) else viewModel.undoOver(offer)
    }

    fun openPlace(key: Long) { scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, key) } }
    fun openTask(id: Long) { scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Extra, id) } }
    fun goBack() { scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) } }

    LaunchedEffect(state.taskToOpen) {
        state.taskToOpen?.let {
            openTask(it)
            viewModel.taskOpened()
        }
    }
    // The open task may go away: deleted here, or on the server while it was being read.
    var hadTask by remember { mutableStateOf(false) }
    LaunchedEffect(state.openTask == null) {
        val isInTask = navigator.currentDestination?.pane == ListDetailPaneScaffoldRole.Extra
        if (hadTask && state.openTask == null && isInTask) goBack()
        hadTask = state.openTask != null
    }

    // The open list may go away too. With nothing left to see in it, it goes back, and the notice says why.
    LaunchedEffect(state.isListGone) {
        if (!state.isListGone) return@LaunchedEffect
        while (navigator.currentDestination?.pane != ListDetailPaneScaffoldRole.List) {
            if (!navigator.navigateBack(BackNavigationBehavior.PopLatest)) break
        }
    }

    if (state.lists.isEmpty()) {
        WithoutLists(state, viewModel::refresh, onBackClick)
        return
    }

    Box(Modifier.fillMaxSize()) {
        NavigableListDetailPaneScaffold(
            navigator = navigator,
            defaultBackBehavior = BackNavigationBehavior.PopLatest,
            listPane = {
                AnimatedPane(Modifier.preferredWidth(300.dp)) {
                    if (isExpanded) {
                        TasksPane(
                            title = stringResource(UiR.string.common_tasks),
                            onBackClick = onBackClick,
                            // Next to another bar with its own blur, the tones would not match.
                            hasBlur = false,
                            isRefreshing = state.isRefreshing,
                            onRefresh = viewModel::refresh
                        ) { padding ->
                            TaskListsContent(
                                state = state,
                                views = state.views,
                                showsSelected = true,
                                contentPadding = padding,
                                onViewClick = { openPlace(it.asPlace()) },
                                onListClick = { openPlace(it.id) },
                                onNewListClick = { isNewListOpen = true },
                                doing = doing,
                                listsViewModel = listsViewModel
                            )
                        }
                    } else {
                        PhoneHome(
                            state = state,
                            viewModel = viewModel,
                            actions = actions,
                            doing = doing,
                            listsViewModel = listsViewModel,
                            tab = tab,
                            onTabClick = { tab = it },
                            onBackClick = onBackClick,
                            onPlaceClick = ::openPlace,
                            onTaskClick = ::openTask,
                            onNewListClick = { isNewListOpen = true },
                            onNewTaskClick = { draft = viewModel.newDraft() },
                            onProblemsClick = { isProblemsOpen = true }
                        )
                    }
                }
            },
            detailPane = {
                AnimatedPane {
                    TasksOfPlace(
                        state = state,
                        viewModel = viewModel,
                        actions = actions,
                        doing = doing,
                        listsViewModel = listsViewModel,
                        onBackClick = if (isExpanded) null else ::goBack,
                        onTaskClick = ::openTask,
                        onTodayClick = { openPlace(TasksView.TODAY.asPlace()) },
                        onNewTaskClick = { draft = viewModel.newDraft() },
                        onProblemsClick = { isProblemsOpen = true }
                    )
                }
            },
            extraPane = {
                AnimatedPane(Modifier.preferredWidth(476.dp)) {
                    state.openTask?.let { detail ->
                        OpenTask(
                            detail = detail,
                            state = state,
                            viewModel = viewModel,
                            actions = actions,
                            onBackClick = if (isExpanded) null else ::goBack,
                            onTaskClick = ::openTask
                        )
                    } ?: EmptyDetailPane(
                        icon = Icons.Filled.Checklist,
                        title = stringResource(R.string.tasks_select_a_task),
                        message = stringResource(R.string.tasks_select_a_task_why)
                    )
                }
            }
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp))
    }

    if (isNewListOpen) {
        NewListSheet(
            isCreating = state.isCreatingList,
            error = state.createListError?.asString(),
            onCreate = viewModel::createList,
            onDismiss = { isNewListOpen = false; viewModel.clearCreateListError() }
        )
    }
    draft?.let { initial ->
        AddTaskSheet(
            initial = initial,
            lists = state.writableLists,
            parentTitle = initial.parentId?.let { viewModel.titleOf(it) }
                ?.ifBlank { stringResource(R.string.tasks_untitled) },
            now = state.now,
            onAdd = { task, opens -> draft = null; viewModel.add(task, opens) },
            onAddEach = { draft = null; viewModel.addEach(it) },
            onDismiss = { draft = null }
        )
    }
    val views = if (isExpanded) TasksView.gathering else TasksView.gathering - Tab.entries.mapNotNull { it.view }.toSet()
    ListsDoingHost(doing, views, state, viewModel, listsViewModel, snackbar)
    if (isProblemsOpen) Problems(state, viewModel, onDismiss = { isProblemsOpen = false })
}

private val OptionalDraftSaver = Saver<TaskDraft?, Any>(
    save = { draft -> draft?.let { with(TaskDraftSaver) { save(it) } } },
    restore = { TaskDraftSaver.restore(it) }
)

/** The questions about what the server did not take. When none is left it closes by itself. */
@Composable
private fun Problems(state: TasksUiState, viewModel: TasksViewModel, onDismiss: () -> Unit) {
    var savingTaskId by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(state.problems.isEmpty()) { if (state.problems.isEmpty()) onDismiss() }
    if (state.problems.isNotEmpty()) {
        ProblemsSheet(
            problems = state.problems,
            now = state.now,
            onAnswer = viewModel::answer,
            onSaveInList = { savingTaskId = it },
            onDismiss = onDismiss
        )
    }
    state.problems.firstOrNull { it.task.id == savingTaskId }?.let { problem ->
        ListChoiceSheet(
            title = stringResource(R.string.tasks_save_in_list),
            lists = state.listsToSave(problem),
            selectedId = null,
            onPick = { savingTaskId = null; viewModel.answer(problem.task.id, TaskAnswer.SaveIn(it.id)) },
            onDismiss = { savingTaskId = null }
        )
    }
}

/** Only if one is not there yet: showing a view again would lose what is being searched. */
private fun TasksViewModel.goTo(view: TasksView, listId: Long?) {
    val now = uiState.value
    if (now.view != view || now.listId != listId) show(view, listId)
}

/** Until there is a list there is nothing else to show: either it is on its way or it could not be created. */
@Composable
private fun WithoutLists(state: TasksUiState, onRetry: () -> Unit, onBackClick: () -> Unit) {
    TasksPane(title = stringResource(UiR.string.common_tasks), onBackClick = onBackClick) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            val error = state.error
            when {
                error == null -> {
                    CircularProgressIndicator()
                    if (state.isCreatingList || state.needsFirstList) {
                        Text(stringResource(R.string.tasks_creating_first_list))
                    }
                }
                else -> {
                    Text(
                        text = stringResource(R.string.tasks_no_lists),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.tasks_no_lists_why),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = error.asString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(onClick = onRetry) { Text(stringResource(UiR.string.common_try_again)) }
                }
            }
        }
    }
}
