package com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.DatesSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.ListChoiceSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.TagsSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskDetail
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TasksViewModel
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.tasks.R

/** What opens from the bottom to change something of the task. */
private enum class Editing { START, DUE, TAGS, LIST }

/** The open task with what opens over it. */
@Composable
internal fun OpenTask(
    detail: TaskDetail,
    state: TasksUiState,
    viewModel: TasksViewModel,
    onBackClick: (() -> Unit)?,
    onTaskClick: (Long) -> Unit,
    onAddSubtask: () -> Unit
) = key(detail.task.id) {
    val task = detail.task
    var editing by rememberSaveable { mutableStateOf<Editing?>(null) }
    TaskDetailPaneContent(
        detail = detail,
        now = state.now,
        onBackClick = onBackClick,
        actions = TaskDetailActions(
            onOpen = onTaskClick,
            onToggleSubtasks = viewModel::setExpanded,
            onSetDone = viewModel::setDone,
            onRename = viewModel::rename,
            onNotes = viewModel::setNotes,
            onPriority = viewModel::setPriority,
            onEditDates = { startsWithStart -> editing = if (startsWithStart) Editing.START else Editing.DUE },
            onEditTags = { editing = Editing.TAGS },
            onMove = { editing = Editing.LIST },
            onDelete = { viewModel.delete(task.id) },
            onAddSubtask = onAddSubtask
        )
    )
    when (editing) {
        null -> Unit
        Editing.START, Editing.DUE -> DatesSheet(
            initial = TaskDates(task.start, task.due),
            startsWithStart = editing == Editing.START,
            now = state.now,
            onSave = { dates, from -> editing = null; viewModel.setDates(task.id, dates, from) },
            onDismiss = { editing = null }
        )
        Editing.TAGS -> TagsSheet(
            initial = task.tags,
            known = viewModel.knownTags(),
            onSave = { tags, from -> editing = null; viewModel.setTags(task.id, tags, from) },
            onDismiss = { editing = null }
        )
        Editing.LIST -> ListChoiceSheet(
            title = stringResource(R.string.tasks_move_to_list),
            lists = state.writableLists,
            selectedId = task.listId,
            onPick = { editing = null; viewModel.moveTo(task.id, it.id) },
            onDismiss = { editing = null }
        )
    }
}
