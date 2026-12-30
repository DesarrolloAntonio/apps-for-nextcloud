package com.desarrollodroide.nextcloudapps.feature.tasks.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoveUp
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done with a task without opening it. */
@Stable
internal class TaskActions(
    val onSetDone: (taskId: Long, isDone: Boolean) -> Unit,
    val onSetImportant: (taskId: Long, isImportant: Boolean) -> Unit,
    val onSetExpanded: (taskId: Long, isExpanded: Boolean) -> Unit,
    val onSetPinned: (taskId: Long, isPinned: Boolean) -> Unit,
    val onHideClosedSubtasks: (taskId: Long, isHidden: Boolean) -> Unit,
    val onAddSubtask: (taskId: Long) -> Unit,
    val onDuplicate: (taskId: Long) -> Unit,
    val onMove: (taskId: Long) -> Unit,
    /** It opens where to choose in which one. */
    val onPutInside: (taskId: Long) -> Unit,
    val onTakeOut: (taskId: Long) -> Unit,
    val onShowInCalendar: (epochDay: Long) -> Unit,
    val onExport: (taskId: Long) -> Unit,
    val onDelete: (taskId: Long) -> Unit
)

/**
 * The menu of a task, the same in its row and when it is open.
 *
 * @param subtasksDone how many of the ones inside are closed.
 * @param isInside whether it is in another one.
 * @param canChange false leaves only what does not change it.
 * @param onStep moves it before or after its neighbour: for who cannot drag it. Null where there is no order by hand.
 */
@Composable
internal fun TaskMenu(
    isOpen: Boolean,
    task: Task,
    subtasksDone: Int,
    isInside: Boolean,
    canChange: Boolean,
    actions: TaskActions,
    onDismiss: () -> Unit,
    onStep: ((step: Int) -> Unit)? = null
) = AppDropdownMenu(expanded = isOpen, onDismissRequest = onDismiss) {
    @Composable
    fun item(text: Int, icon: ImageVector, tag: String, isDestructive: Boolean = false, onClick: () -> Unit) =
        AppDropdownMenuItem(
            text = stringResource(text),
            icon = icon,
            isDestructive = isDestructive,
            onClick = { onDismiss(); onClick() },
            modifier = Modifier.testTag(tag)
        )
    val id = task.id
    if (canChange) {
        if (onStep != null) {
            item(R.string.tasks_move_up, Icons.Outlined.KeyboardArrowUp, "task_up") { onStep(-1) }
            item(R.string.tasks_move_down, Icons.Outlined.KeyboardArrowDown, "task_down") { onStep(1) }
            AppDropdownMenuDivider()
        }
        item(R.string.tasks_add_subtask, Icons.Outlined.Add, "task_menu_subtask") { actions.onAddSubtask(id) }
        item(if (task.pinned) R.string.tasks_unpin else R.string.tasks_pin, Icons.Outlined.PushPin, "task_pin") {
            actions.onSetPinned(id, !task.pinned)
        }
        if (subtasksDone > 0) {
            val isHidden = task.hidesClosedSubtasks
            item(
                if (isHidden) R.string.tasks_show_closed_subtasks else R.string.tasks_hide_closed_subtasks,
                if (isHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                "task_hide_closed"
            ) { actions.onHideClosedSubtasks(id, !isHidden) }
        }
        AppDropdownMenuDivider()
        item(R.string.tasks_duplicate, Icons.Outlined.ContentCopy, "task_duplicate") { actions.onDuplicate(id) }
        item(R.string.tasks_move_to_list, Icons.AutoMirrored.Outlined.DriveFileMove, "task_move") { actions.onMove(id) }
        item(R.string.tasks_put_inside, Icons.Outlined.SubdirectoryArrowRight, "task_put_inside") {
            actions.onPutInside(id)
        }
        if (isInside) item(R.string.tasks_take_out, Icons.Outlined.MoveUp, "task_take_out") { actions.onTakeOut(id) }
        AppDropdownMenuDivider()
    }
    (task.due ?: task.start)?.let { date ->
        item(R.string.tasks_show_in_calendar, Icons.Outlined.CalendarMonth, "task_calendar") {
            actions.onShowInCalendar(date.epochDay)
        }
    }
    item(R.string.tasks_export, Icons.Outlined.FileUpload, "task_export") { actions.onExport(id) }
    if (canChange) {
        item(UiR.string.common_delete, Icons.Outlined.Delete, "task_delete", isDestructive = true) {
            actions.onDelete(id)
        }
    }
}
