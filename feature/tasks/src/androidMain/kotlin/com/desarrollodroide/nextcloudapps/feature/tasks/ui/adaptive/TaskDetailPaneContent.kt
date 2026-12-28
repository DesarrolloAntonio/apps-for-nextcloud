package com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.ListName
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.SectionHeader
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskAttribute
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskAttributes
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskItem
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskNotes
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskTitleField
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.fullText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.groupShape
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.priorityText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.shownTitle
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.text
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.PriorityOptions
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskDetail
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done from an open task. */
@Immutable
internal class TaskDetailActions(
    val onOpen: (taskId: Long) -> Unit,
    val onToggleSubtasks: (taskId: Long, isExpanded: Boolean) -> Unit,
    val onSetDone: (taskId: Long, isDone: Boolean) -> Unit,
    val onRename: (taskId: Long, title: String, from: String) -> Unit,
    val onNotes: (taskId: Long, notes: String, from: String) -> Unit,
    val onPriority: (taskId: Long, priority: Int) -> Unit,
    val onEditDates: (startsWithStart: Boolean) -> Unit,
    val onEditTags: () -> Unit,
    val onMove: () -> Unit,
    val onDelete: () -> Unit,
    val onAddSubtask: () -> Unit
)

/**
 * A task with everything it has. It is changed right where it is read.
 *
 * @param onBackClick null on a tablet, where the task is next to its list.
 */
@Composable
internal fun TaskDetailPaneContent(
    detail: TaskDetail,
    now: TaskDate,
    onBackClick: (() -> Unit)?,
    actions: TaskDetailActions
) {
    val task = detail.task
    val canChange = detail.canChange
    // What is being written in one task must not end up in the next one that is opened.
    key(task.id) {
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()
                .testTag("task_detail")
        ) {
            // It does not scroll: the way back is always there, and nothing goes under the clock.
            if (onBackClick != null) TopBar(detail, onBackClick, actions) else Spacer(Modifier.statusBarsPadding())
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                Header(detail, isAlone = onBackClick != null, actions)
                Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
                    if (canChange) {
                        DoneButton(task.isClosed) { actions.onSetDone(task.id, !task.isClosed) }
                    } else {
                        Box(Modifier.padding(top = 12.dp)) { ReadOnlyNotice(detail.list) }
                    }
                    val attributes = attributesOf(task, now, actions.takeIf { canChange })
                    val missing = if (canChange) missingOf(task, actions) else emptyList()
                    if (attributes.isNotEmpty() || missing.isNotEmpty()) {
                        TaskAttributes(
                            attributes = attributes,
                            modifier = Modifier.padding(top = 12.dp),
                            missing = if (missing.isEmpty()) null else ({ missing.forEach { it() } })
                        )
                    }
                    Subtasks(detail, now, actions)
                    TaskNotes(task.notes, canChange) { notes, from -> actions.onNotes(task.id, notes, from) }
                }
            }
        }
    }
}

@Composable
private fun DoneButton(isDone: Boolean, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 56.dp).testTag("task_done")
    val content: @Composable RowScope.() -> Unit = {
        Icon(Icons.Filled.CheckCircle, contentDescription = null)
        Text(
            text = stringResource(if (isDone) R.string.tasks_mark_as_not_done else R.string.tasks_mark_as_done),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
    if (isDone) {
        FilledTonalButton(onClick, modifier, content = content)
    } else {
        Button(onClick, modifier, content = content)
    }
}

@Composable
private fun Subtasks(detail: TaskDetail, now: TaskDate, actions: TaskDetailActions) {
    if (detail.subtasks.isEmpty() && !detail.canChange) return
    val own = detail.subtasks.filter { it.depth == 0 }
    SectionHeader(
        text = stringResource(R.string.tasks_subtasks),
        aside = if (own.isEmpty()) null else {
            stringResource(R.string.tasks_done_of, own.count { it.task.isClosed }, own.size)
        },
        isFirst = false,
        action = if (!detail.canChange) null else ({
            AddButton(stringResource(UiR.string.common_add), actions.onAddSubtask, "task_add_subtask")
        })
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        detail.subtasks.forEachIndexed { index, row ->
            TaskItem(
                row = row,
                now = now,
                shape = groupShape(index, detail.subtasks.size),
                onClick = { actions.onOpen(row.task.id) },
                onSetDone = { actions.onSetDone(row.task.id, it) },
                onToggleSubtasks = { actions.onToggleSubtasks(row.task.id, !row.isExpanded) }
            )
        }
    }
}

@Composable
private fun TopBar(detail: TaskDetail, onBackClick: () -> Unit, actions: TaskDetailActions) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .statusBarsPadding().padding(horizontal = 20.dp).padding(top = 8.dp).heightIn(min = 48.dp)
    ) {
        HeaderButton(Icons.AutoMirrored.Filled.ArrowBack, UiR.string.common_back, onBackClick)
        if (detail.canChange) MoreMenu(actions)
    }
}

/** @param isAlone false on a tablet, where the task is a card next to its list and has no [TopBar]. */
@Composable
private fun Header(detail: TaskDetail, isAlone: Boolean, actions: TaskDetailActions) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = if (isAlone) RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp) else RoundedCornerShape(32.dp),
        modifier = Modifier.fillMaxWidth()
            .then(if (isAlone) Modifier else Modifier.padding(16.dp))
    ) {
        // Without it the title would take the focus, and the keyboard would open just by coming in. Under the rest, so
        // that it takes no room between this and the bar.
        FocusSink()
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 22.dp)
        ) {
            if (isAlone) {
                detail.list?.let { ListName(it, Modifier.padding(top = 8.dp)) }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)
                ) {
                    Box(Modifier.weight(1f)) { detail.list?.let { ListName(it) } }
                    if (detail.canChange) MoreMenu(actions)
                }
            }
            if (detail.canChange) {
                TaskTitleField(detail.task.title) { title, from -> actions.onRename(detail.task.id, title, from) }
            } else {
                Text(
                    text = detail.task.shownTitle(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
            }
            detail.parent?.let { parent ->
                TextButton(onClick = { actions.onOpen(parent.id) }) {
                    Text(stringResource(R.string.tasks_inside, parent.shownTitle()))
                }
            }
            if (detail.task.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp)
                        .then(if (detail.canChange) Modifier.clickable(onClick = actions.onEditTags) else Modifier)
                ) { detail.task.tags.forEach { Tag(it) } }
            }
        }
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, label: Int, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground
        )
    ) { Icon(icon, stringResource(label)) }
}

@Composable
private fun MoreMenu(actions: TaskDetailActions) {
    var isOpen by remember { mutableStateOf(false) }
    Box(Modifier.testTag("task_more")) {
        HeaderButton(Icons.Filled.MoreVert, UiR.string.common_more_options) { isOpen = true }
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                text = stringResource(R.string.tasks_move_to_list),
                icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                onClick = { isOpen = false; actions.onMove() },
                modifier = Modifier.testTag("task_move")
            )
            AppDropdownMenuItem(
                text = stringResource(UiR.string.common_delete),
                icon = Icons.Outlined.Delete,
                isDestructive = true,
                onClick = { isOpen = false; actions.onDelete() },
                modifier = Modifier.testTag("task_delete")
            )
        }
    }
}

@Composable
private fun Tag(name: String) {
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/** The only links that are opened. */
private val PAGE = Regex("^https?://", RegexOption.IGNORE_CASE)

/** What the task does not have, as buttons to put it. */
@Composable
private fun missingOf(task: Task, actions: TaskDetailActions): List<@Composable () -> Unit> = buildList {
    if (task.due == null) add { Missing(R.string.tasks_due_date) { actions.onEditDates(false) } }
    if (task.start == null) add { Missing(R.string.tasks_start_date) { actions.onEditDates(true) } }
    if (task.priority == 0) add {
        var isOpen by remember { mutableStateOf(false) }
        Box {
            Missing(R.string.tasks_priority) { isOpen = true }
            PriorityMenu(isOpen, task, actions) { isOpen = false }
        }
    }
    if (task.tags.isEmpty()) add { Missing(UiR.string.common_tags, actions.onEditTags) }
}

@Composable
private fun Missing(name: Int, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(stringResource(name)) },
        leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp)) }
    )
}

@Composable
private fun PriorityMenu(isOpen: Boolean, task: Task, actions: TaskDetailActions, onDismiss: () -> Unit) {
    AppDropdownMenu(expanded = isOpen, onDismissRequest = onDismiss) {
        PriorityOptions(task.priority) { onDismiss(); actions.onPriority(task.id, it) }
    }
}

/**
 * What this app does not let change is told too: other apps set it, and it counts.
 *
 * @param actions null if nothing can be changed.
 */
@Composable
private fun attributesOf(task: Task, now: TaskDate, actions: TaskDetailActions?): List<TaskAttribute> {
    val uriHandler = LocalUriHandler.current
    var isPriorityOpen by remember { mutableStateOf(false) }
    return buildList {
        if (task.isClosed) {
            task.completedAt?.let {
                val label = stringResource(R.string.tasks_done_on)
                add(TaskAttribute(Icons.Outlined.EventAvailable, label, it.fullText(now)))
            }
        }
        task.due?.let {
            add(
                TaskAttribute(
                    Icons.Outlined.CalendarToday, stringResource(R.string.tasks_due), it.fullText(now),
                    isLate = !task.isClosed && it.isBefore(now),
                    onEdit = actions?.let { { it.onEditDates(false) } }
                )
            )
        }
        task.start?.let {
            add(
                TaskAttribute(
                    Icons.Outlined.PlayArrow, stringResource(R.string.tasks_start), it.fullText(now),
                    onEdit = actions?.let { { it.onEditDates(true) } }
                )
            )
        }
        if (task.priority > 0) {
            add(
                TaskAttribute(
                    Icons.Outlined.Flag, stringResource(R.string.tasks_priority), priorityText(task.priority),
                    onEdit = actions?.let { { isPriorityOpen = true } },
                    menu = actions?.let { { PriorityMenu(isPriorityOpen, task, it) { isPriorityOpen = false } } }
                )
            )
        }
        if (task.percent in 1..99 && !task.isClosed) {
            add(
                TaskAttribute(
                    Icons.AutoMirrored.Outlined.TrendingUp, stringResource(R.string.tasks_progress),
                    stringResource(R.string.tasks_percent, task.percent)
                )
            )
        }
        task.repeat?.let {
            add(TaskAttribute(Icons.Outlined.Repeat, stringResource(R.string.tasks_repeats), it.text()))
        }
        if (task.reminders.isNotEmpty()) {
            val label = stringResource(R.string.tasks_set_in_another_app, stringResource(R.string.tasks_reminder))
            val reminders = task.reminders.map { it.text(now) }
            add(TaskAttribute(Icons.Outlined.Notifications, label, reminders.joinToString("\n")))
        }
        if (task.location.isNotBlank()) {
            add(TaskAttribute(Icons.Outlined.Place, stringResource(R.string.tasks_location), task.location))
        }
        if (task.url.isNotBlank()) {
            add(
                TaskAttribute(
                    Icons.Outlined.Link, stringResource(R.string.tasks_link), task.url,
                    // Only a page: another app may have written any other thing there.
                    onClick = { uriHandler.openUri(task.url) }.takeIf { PAGE.containsMatchIn(task.url) }
                )
            )
        }
    }
}
