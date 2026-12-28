package com.desarrollodroide.nextcloudapps.feature.tasks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskSync
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * A task of a list.
 *
 * @param showsDay false where the section already says it, so that only the time is told.
 */
@Composable
internal fun TaskItem(
    row: TaskRow,
    now: TaskDate,
    shape: Shape,
    showsDay: Boolean,
    onClick: () -> Unit,
    onSetDone: (Boolean) -> Unit,
    onToggleSubtasks: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false
) {
    val task = row.task
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = shape,
        color = if (isSelected) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
        modifier = modifier.fillMaxWidth().testTag("task_${task.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable(onClick = onClick)
                .heightIn(min = 52.dp)
                .padding(start = (4 + 28 * row.depth).dp, end = 16.dp)
        ) {
            TaskMark(task, onSetDone.takeIf { row.canChange })
            Column(modifier = Modifier.weight(1f).padding(vertical = 10.dp)) {
                TaskTitle(task)
                TaskFacts(row, now, showsDay)
            }
            if (task.isImportant && !task.isClosed) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = stringResource(R.string.tasks_important),
                    tint = importantColor(),
                    modifier = Modifier.padding(start = 8.dp).size(20.dp)
                )
            }
            if (row.subtasks > 0) {
                IconButton(onClick = onToggleSubtasks, modifier = Modifier.padding(start = 4.dp)) {
                    Icon(
                        imageVector = if (row.isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = stringResource(
                            if (row.isExpanded) R.string.tasks_hide_subtasks else R.string.tasks_show_subtasks,
                            task.shownTitle()
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun Task.shownTitle(): String = title.ifBlank { stringResource(R.string.tasks_untitled) }

@Composable
private fun TaskTitle(task: Task) {
    Text(
        text = task.shownTitle(),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (task.isClosed) FontWeight.Normal else FontWeight.SemiBold,
        textDecoration = if (task.isClosed) TextDecoration.LineThrough else null,
        color = if (task.isClosed) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Whether the task is done. A ring while it is not, and one of the shapes of the app when it is.
 *
 * @param onSetDone null if it cannot be changed.
 */
@Composable
private fun TaskMark(task: Task, onSetDone: ((Boolean) -> Unit)?) {
    val isDone = task.isClosed
    val name = if (onSetDone != null) {
        stringResource(R.string.tasks_done_checkbox, task.shownTitle())
    } else {
        stringResource(if (isDone) R.string.tasks_state_done else R.string.tasks_state_not_done)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(48.dp).clip(CircleShape)
            .then(
                if (onSetDone == null) {
                    Modifier.alpha(0.4f)
                } else {
                    Modifier.toggleable(value = isDone, role = Role.Checkbox, onValueChange = onSetDone)
                }
            )
            .semantics { contentDescription = name }
            .testTag("task_mark_${task.id}")
    ) {
        if (isDone) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(28.dp).clip(ExpressiveShape.Sunny.asShape())
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(17.dp)
                )
            }
        } else {
            Box(Modifier.size(26.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
        }
    }
}

@Composable
private fun TaskFacts(row: TaskRow, now: TaskDate, showsDay: Boolean) {
    val task = row.task
    val date = if (task.isClosed) null else task.due ?: task.start
    val isLate = !task.isClosed && task.due?.isBefore(now) == true
    // A day that is behind is always told: under "Today" it would look like it is for today.
    val dateText = date?.let {
        if (showsDay || it.epochDay < now.epochDay) it.fullText(now) else it.timeText()
    }
    if (row.list == null && dateText == null && row.subtasks == 0 && task.repeat == null && task.tags.isEmpty() &&
        task.notes.isBlank() && task.sync == TaskSync.SAVED
    ) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        row.list?.let { ListName(it) }
        dateText?.let {
            Fact(
                text = it,
                icon = Icons.Outlined.CalendarToday.takeIf { showsDay || isLate },
                color = if (isLate) MaterialTheme.colorScheme.error else null
            )
        }
        if (row.subtasks > 0) {
            Fact(
                text = stringResource(R.string.tasks_done_of, row.subtasksDone, row.subtasks),
                icon = Icons.Outlined.SubdirectoryArrowRight
            )
        }
        task.repeat?.takeIf { !task.isClosed }?.let { Fact(it.text(), Icons.Outlined.Repeat) }
        task.tags.take(MAX_TAGS).forEach { Fact(it, Icons.AutoMirrored.Outlined.Label) }
        if (task.notes.isNotBlank()) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Notes,
                contentDescription = stringResource(UiR.string.common_notes),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        when (task.sync) {
            TaskSync.SAVED -> Unit
            TaskSync.WAITING -> Fact(stringResource(R.string.tasks_not_uploaded), Icons.Outlined.CloudOff)
            TaskSync.NEEDS_YOU -> Fact(
                stringResource(R.string.tasks_needs_you), Icons.Outlined.ErrorOutline, MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun Fact(text: String, icon: ImageVector?, color: Color? = null) {
    val ink = color ?: MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        icon?.let { Icon(it, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp)) }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (color != null) FontWeight.SemiBold else null,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The name goes with its color: the color alone would say nothing to who does not tell it apart. */
@Composable
internal fun ListName(list: TaskList, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        Box(Modifier.size(10.dp).background(list.shownColor(), CircleShape))
        Text(
            text = list.name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The color the user gave the list on the server, which any app may have changed. */
@Composable
internal fun TaskList.shownColor(): Color =
    color?.let(::colorOf) ?: MaterialTheme.colorScheme.primary

/** @param hex `#RRGGBB`. With anything else there is no color. */
internal fun colorOf(hex: String): Color? =
    hex.removePrefix("#").toLongOrNull(radix = 16)?.let { Color(0xFF000000 or it) }

@Composable
internal fun importantColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFFE9C46A) else Color(0xFF8A5A00)

private const val MAX_TAGS = 3
