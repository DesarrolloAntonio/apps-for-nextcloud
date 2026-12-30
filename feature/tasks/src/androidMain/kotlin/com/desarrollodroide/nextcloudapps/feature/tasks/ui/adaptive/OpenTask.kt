package com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskActions
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.DatesSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.LineSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.ListChoiceSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.MomentDialogs
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.ParentSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.ProgressSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.RemindersSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.RepeatSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.TagsSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskDetail
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TasksViewModel
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.tasks.R

/** What opens to change something of the task. */
private enum class Editing { START, DUE, TAGS, REPEAT, REMINDERS, PROGRESS, COMPLETED_AT, LOCATION, URL }

/** The open task with what opens over it. */
@Composable
internal fun OpenTask(
    detail: TaskDetail,
    state: TasksUiState,
    viewModel: TasksViewModel,
    actions: TaskActions,
    onBackClick: (() -> Unit)?,
    onTaskClick: (Long) -> Unit
) = key(detail.task.id) {
    val task = detail.task
    var editing by rememberSaveable { mutableStateOf<Editing?>(null) }
    val close = { editing = null }
    TaskDetailPaneContent(
        detail = detail,
        now = state.now,
        onBackClick = onBackClick,
        actions = TaskDetailActions(
            onOpen = onTaskClick,
            ofTasks = actions,
            onRename = viewModel::rename,
            onNotes = viewModel::setNotes,
            onPriority = viewModel::setPriority,
            onEditDates = { startsWithStart -> editing = if (startsWithStart) Editing.START else Editing.DUE },
            onEditTags = { editing = Editing.TAGS },
            onEditRepeat = { editing = Editing.REPEAT },
            onEditReminders = { editing = Editing.REMINDERS },
            onEditProgress = { editing = Editing.PROGRESS },
            onEditCompletedAt = { editing = Editing.COMPLETED_AT },
            onEditLocation = { editing = Editing.LOCATION },
            onEditUrl = { editing = Editing.URL },
            onStatus = { viewModel.setStatus(task.id, it) },
            onAccess = { viewModel.setAccess(task.id, it) }
        )
    )
    when (editing) {
        null -> Unit
        Editing.START, Editing.DUE -> DatesSheet(
            initial = TaskDates(task.start, task.due),
            startsWithStart = editing == Editing.START,
            now = state.now,
            onSave = { dates, from -> close(); viewModel.setDates(task.id, dates, from) },
            onDismiss = close
        )
        Editing.TAGS -> TagsSheet(
            initial = task.tags,
            known = state.tags,
            onSave = { tags, from -> close(); viewModel.setTags(task.id, tags, from) },
            onDismiss = close
        )
        Editing.REPEAT -> RepeatSheet(
            initial = task.repeat,
            day = task.due ?: task.start ?: state.now,
            onSave = { close(); viewModel.setRepeat(task.id, it) },
            onDismiss = close
        )
        Editing.REMINDERS -> RemindersSheet(
            initial = task.reminders,
            dates = TaskDates(task.start, task.due),
            now = state.now,
            onSave = { reminders, from -> close(); viewModel.setReminders(task.id, reminders, from) },
            onDismiss = close
        )
        Editing.PROGRESS -> ProgressSheet(
            initial = task.percent,
            onSave = { close(); if (it != task.percent) viewModel.setPercent(task.id, it) },
            onDismiss = close
        )
        Editing.COMPLETED_AT -> MomentDialogs(
            initial = task.completedAt ?: state.now,
            onPick = { viewModel.setCompletedAt(task.id, it) },
            onDismiss = close
        )
        Editing.LOCATION -> LineSheet(
            title = stringResource(R.string.tasks_location),
            hint = stringResource(R.string.tasks_location_hint),
            initial = task.location,
            isAddress = false,
            onSave = { close(); viewModel.setLocation(task.id, it) },
            onDismiss = close
        )
        Editing.URL -> LineSheet(
            title = stringResource(R.string.tasks_link),
            hint = stringResource(R.string.tasks_link_hint),
            initial = task.url,
            isAddress = true,
            onSave = { close(); viewModel.setUrl(task.id, it) },
            onDismiss = close
        )
    }
}

/** What can be done with any task, and what opens to ask for the rest: in which list, or in which other one. */
@Composable
internal fun rememberTaskActions(
    viewModel: TasksViewModel,
    listsViewModel: TaskListsViewModel,
    onAddSubtask: (taskId: Long) -> Unit
): TaskActions {
    var moving by rememberSaveable { mutableStateOf<Long?>(null) }
    var nesting by rememberSaveable { mutableStateOf<Long?>(null) }
    val addSubtask by rememberUpdatedState(onAddSubtask)
    moving?.let { id ->
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        ListChoiceSheet(
            title = stringResource(R.string.tasks_move_to_list),
            lists = state.writableLists,
            selectedId = viewModel.listOf(id),
            onPick = { moving = null; viewModel.moveTo(id, it.id) },
            onDismiss = { moving = null }
        )
    }
    nesting?.let { id ->
        ParentSheet(
            options = remember(id) { viewModel.parentsFor(id) },
            onPick = { nesting = null; viewModel.nest(id, it) },
            onDismiss = { nesting = null }
        )
    }
    return remember(viewModel, listsViewModel) {
        TaskActions(
            onSetDone = viewModel::setDone,
            onSetImportant = viewModel::setImportant,
            onSetExpanded = viewModel::setExpanded,
            onSetPinned = viewModel::setPinned,
            onHideClosedSubtasks = viewModel::setClosedSubtasksHidden,
            onAddSubtask = { addSubtask(it) },
            onDuplicate = viewModel::duplicate,
            onMove = { moving = it },
            onPutInside = { nesting = it },
            onTakeOut = { viewModel.nest(it, null) },
            onShowInCalendar = listsViewModel::openInCalendar,
            onExport = viewModel::export,
            onDelete = viewModel::delete
        )
    }
}
