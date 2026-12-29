package com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive

import android.net.Uri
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
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.ListName
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.SectionHeader
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskActions
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskAttribute
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskAttributes
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskItem
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskMenu
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskNotes
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskTitleField
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.accessText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.fullText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.groupShape
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.linksIn
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.priorityText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.shownTitle
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.statusText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.text
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.PriorityOptions
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskDetail
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.openOutside
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done from an open task. */
@Immutable
internal class TaskDetailActions(
    val onOpen: (taskId: Long) -> Unit,
    /** What can be done with any task: with this one, and with the ones inside. */
    val ofTasks: TaskActions,
    val onRename: (taskId: Long, title: String, from: String) -> Unit,
    val onNotes: (taskId: Long, notes: String, from: String) -> Unit,
    val onPriority: (taskId: Long, priority: Int) -> Unit,
    val onEditDates: (startsWithStart: Boolean) -> Unit,
    val onEditTags: () -> Unit,
    val onEditRepeat: () -> Unit,
    val onEditReminders: () -> Unit,
    val onEditProgress: () -> Unit,
    val onEditCompletedAt: () -> Unit,
    val onEditLocation: () -> Unit,
    val onEditUrl: () -> Unit,
    val onStatus: (TaskStatus) -> Unit,
    val onAccess: (TaskAccess) -> Unit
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
                        // One that was cancelled can still be done.
                        val isDone = task.status == TaskStatus.COMPLETED
                        DoneButton(isDone) { actions.ofTasks.onSetDone(task.id, !isDone) }
                    } else {
                        Box(Modifier.padding(top = 12.dp)) { ReadOnlyNotice(detail.list) }
                    }
                    val attributes = attributesOf(detail, now, actions.takeIf { canChange })
                    val missing = if (canChange) missingOf(detail, actions) else emptyList()
                    if (attributes.isNotEmpty() || missing.isNotEmpty()) {
                        TaskAttributes(
                            attributes = attributes,
                            modifier = Modifier.padding(top = 12.dp),
                            missing = if (missing.isEmpty()) null else ({ missing.forEach { it() } })
                        )
                    }
                    Subtasks(detail, now, actions)
                    TaskNotes(task.notes, canChange) { notes, from -> actions.onNotes(task.id, notes, from) }
                    Since(task, now)
                }
            }
        }
    }
}

/** When it was created and changed for the last time. */
@Composable
private fun Since(task: Task, now: TaskDate) = Column(Modifier.padding(top = 18.dp, start = 4.dp)) {
    val created = task.createdAt?.let { stringResource(R.string.tasks_created_on, it.fullText(now)) }
    val modified = task.modifiedAt?.let { stringResource(R.string.tasks_modified_on, it.fullText(now)) }
    for (text in listOfNotNull(created, modified)) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
    SectionHeader(
        text = stringResource(R.string.tasks_subtasks),
        aside = if (detail.subtasksCount == 0) null else {
            stringResource(R.string.tasks_done_of, detail.subtasksDone, detail.subtasksCount)
        },
        isFirst = false,
        action = if (!detail.canChange) null else ({
            AddButton(
                stringResource(UiR.string.common_add), { actions.ofTasks.onAddSubtask(detail.task.id) },
                "task_add_subtask"
            )
        })
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        detail.subtasks.forEachIndexed { index, row ->
            TaskItem(
                row = row,
                now = now,
                shape = groupShape(index, detail.subtasks.size),
                onClick = { actions.onOpen(row.task.id) },
                actions = actions.ofTasks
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
        MoreMenu(detail, actions)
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
                    MoreMenu(detail, actions)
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
            for (link in linksIn(detail.task.title)) OpenLink(link)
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
private fun MoreMenu(detail: TaskDetail, actions: TaskDetailActions) {
    var isOpen by remember { mutableStateOf(false) }
    Box(Modifier.testTag("task_more")) {
        HeaderButton(Icons.Filled.MoreVert, UiR.string.common_more_options) { isOpen = true }
        TaskMenu(
            isOpen = isOpen,
            task = detail.task,
            // Hidden, they are not among the rest.
            subtasksDone = detail.subtasksDone,
            isInside = detail.parent != null,
            canChange = detail.canChange,
            actions = actions.ofTasks,
            onDismiss = { isOpen = false }
        )
    }
}

/** A page that is named in the title, where it cannot be touched because it is written there. */
@Composable
private fun OpenLink(link: String) {
    val uriHandler = LocalUriHandler.current
    AssistChip(
        onClick = { runCatching { uriHandler.openUri(link) } },
        label = {
            Text(
                text = stringResource(R.string.tasks_open_link, link.substringAfter("://").removeSuffix("/")),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
        modifier = Modifier.testTag("task_title_link")
    )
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

/** Null if it is not a page. Many are written without how they begin. */
private fun pageOf(url: String): String? = when {
    PAGE.containsMatchIn(url) -> url
    ADDRESS.matches(url) -> "https://$url"
    else -> null
}

private val PAGE = Regex("^https?://", RegexOption.IGNORE_CASE)
private val ADDRESS = Regex("[\\w-]+(\\.[\\w-]+)+(/\\S*)?")

/** What the task does not have, as buttons to put it. */
@Composable
private fun missingOf(detail: TaskDetail, actions: TaskDetailActions): List<@Composable () -> Unit> = buildList {
    val task = detail.task
    if (task.due == null) add { Missing(R.string.tasks_due_date, "task_add_due") { actions.onEditDates(false) } }
    if (task.start == null) add { Missing(R.string.tasks_start_date, "task_add_start") { actions.onEditDates(true) } }
    if (task.priority == 0) add {
        MissingWithMenu(R.string.tasks_priority, "task_add_priority") { isOpen, close ->
            PriorityMenu(isOpen, task, actions, close)
        }
    }
    if (task.tags.isEmpty()) add { Missing(UiR.string.common_tags, "task_add_tags", actions.onEditTags) }
    if (task.status == TaskStatus.NEEDS_ACTION) add {
        MissingWithMenu(R.string.tasks_status, "task_add_status") { isOpen, close ->
            StatusMenu(isOpen, task, actions, close)
        }
    }
    if (task.percent == 0 && !task.isClosed) {
        add { Missing(R.string.tasks_progress, "task_add_progress", actions.onEditProgress) }
    }
    // It is counted from one of its dates.
    if (task.repeat == null && (task.due ?: task.start) != null) {
        add { Missing(R.string.tasks_repeat, "task_add_repeat", actions.onEditRepeat) }
    }
    if (task.reminders.isEmpty()) add { Missing(R.string.tasks_reminder, "task_add_reminder", actions.onEditReminders) }
    if (task.location.isBlank()) add { Missing(R.string.tasks_location, "task_add_location", actions.onEditLocation) }
    if (task.url.isBlank()) add { Missing(R.string.tasks_link, "task_add_url", actions.onEditUrl) }
    if (task.access == TaskAccess.PUBLIC && detail.list?.isShared == false) add {
        MissingWithMenu(R.string.tasks_access, "task_add_access") { isOpen, close ->
            AccessMenu(isOpen, task, actions, close)
        }
    }
}

@Composable
private fun MissingWithMenu(name: Int, tag: String, menu: @Composable (isOpen: Boolean, close: () -> Unit) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        Missing(name, tag) { isOpen = true }
        menu(isOpen) { isOpen = false }
    }
}

@Composable
private fun Missing(name: Int, tag: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        modifier = Modifier.testTag(tag),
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

@Composable
private fun StatusMenu(isOpen: Boolean, task: Task, actions: TaskDetailActions, onDismiss: () -> Unit) {
    AppDropdownMenu(expanded = isOpen, onDismissRequest = onDismiss) {
        for (status in TaskStatus.entries) {
            AppDropdownMenuSelectableItem(
                text = statusText(status),
                selected = status == task.status,
                onClick = { onDismiss(); if (status != task.status) actions.onStatus(status) },
                modifier = Modifier.testTag("task_status_${status.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun AccessMenu(isOpen: Boolean, task: Task, actions: TaskDetailActions, onDismiss: () -> Unit) {
    AppDropdownMenu(expanded = isOpen, onDismissRequest = onDismiss) {
        for (access in TaskAccess.entries) {
            AppDropdownMenuSelectableItem(
                text = accessText(access),
                selected = access == task.access,
                onClick = { onDismiss(); if (access != task.access) actions.onAccess(access) },
                modifier = Modifier.testTag("task_access_${access.name.lowercase()}")
            )
        }
    }
}

/** @param actions null if nothing can be changed. */
@Composable
private fun attributesOf(detail: TaskDetail, now: TaskDate, actions: TaskDetailActions?): List<TaskAttribute> {
    val task = detail.task
    val context = LocalContext.current
    var isPriorityOpen by remember { mutableStateOf(false) }
    var isStatusOpen by remember { mutableStateOf(false) }
    var isAccessOpen by remember { mutableStateOf(false) }
    return buildList {
        if (task.status != TaskStatus.NEEDS_ACTION) {
            add(
                TaskAttribute(
                    Icons.Outlined.Adjust, stringResource(R.string.tasks_status), statusText(task.status),
                    onEdit = actions?.let { { isStatusOpen = true } },
                    menu = actions?.let { { StatusMenu(isStatusOpen, task, it) { isStatusOpen = false } } }
                )
            )
        }
        if (task.status == TaskStatus.COMPLETED) {
            task.completedAt?.let {
                val label = stringResource(R.string.tasks_done_on)
                val date = it.fullText(now)
                add(TaskAttribute(Icons.Outlined.EventAvailable, label, date, onEdit = actions?.onEditCompletedAt))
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
                    stringResource(R.string.tasks_percent, task.percent), onEdit = actions?.onEditProgress
                )
            )
        }
        task.repeat?.let {
            val label = stringResource(R.string.tasks_repeats)
            add(TaskAttribute(Icons.Outlined.Repeat, label, it.text(), onEdit = actions?.onEditRepeat))
        }
        if (task.reminders.isNotEmpty()) {
            val dates = TaskDates(task.start, task.due)
            val reminders = task.reminders.map { it.text(now, dates) }
            add(
                TaskAttribute(
                    Icons.Outlined.Notifications, stringResource(R.string.tasks_reminders), reminders.joinToString("\n"),
                    onEdit = actions?.onEditReminders
                )
            )
        }
        if (task.location.isNotBlank()) {
            // A page, or something to look for in a map.
            val link = linksIn(task.location).firstOrNull()?.toUri() ?: "geo:0,0?q=${Uri.encode(task.location)}".toUri()
            add(
                TaskAttribute(
                    Icons.Outlined.Place, stringResource(R.string.tasks_location), task.location,
                    onClick = { context.openOutside(link) }, onEdit = actions?.onEditLocation
                )
            )
        }
        if (task.url.isNotBlank()) {
            add(
                TaskAttribute(
                    Icons.Outlined.Link, stringResource(R.string.tasks_link), task.url,
                    // Only a page: another app may have written any other thing there.
                    onClick = pageOf(task.url)?.let { page -> { context.openOutside(page.toUri()) } },
                    onEdit = actions?.onEditUrl
                )
            )
        }
        if (task.access != TaskAccess.PUBLIC) {
            // Who sees it is for the owner of the list to say.
            val own = actions?.takeIf { detail.list?.isShared == false }
            add(
                TaskAttribute(
                    Icons.Outlined.Lock, stringResource(R.string.tasks_access), accessText(task.access),
                    onEdit = own?.let { { isAccessOpen = true } },
                    menu = own?.let { { AccessMenu(isAccessOpen, task, it) { isAccessOpen = false } } }
                )
            )
        }
    }
}
