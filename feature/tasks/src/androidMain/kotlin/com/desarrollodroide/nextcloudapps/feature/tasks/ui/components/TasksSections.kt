package com.desarrollodroide.nextcloudapps.feature.tasks.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSection
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSection.Kind
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.feature.ui.components.StayAtTop
import com.desarrollodroide.nextcloudapps.feature.ui.components.connectedListItemShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.positionOf
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.tasks.R
import kotlinx.coroutines.flow.firstOrNull
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The tasks of a view, section by section.
 *
 * @param onTodayClick where the week goes for the ones of today, which it only counts. Null shows them as the rest.
 */
@Composable
internal fun TasksSections(
    sections: List<TasksSection>,
    view: TasksView,
    now: TaskDate,
    contentPadding: PaddingValues,
    onTaskClick: (Long) -> Unit,
    onSetDone: (taskId: Long, isDone: Boolean) -> Unit,
    onToggleSubtasks: (taskId: Long, isExpanded: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    selectedTaskId: Long? = null,
    onTodayClick: (() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null
) {
    var showsDone by rememberSaveable(view) { mutableStateOf(false) }
    // The first section, or its first task: with the tasks still coming, "Overdue" may be put above "Today".
    val first = sections.firstOrNull()
    StayAtTop(state, listOf(header != null, first?.kind, first?.day, first?.rows?.firstOrNull()?.task?.id))
    LazyColumn(state = state, contentPadding = contentPadding, modifier = modifier.fillMaxSize()) {
        header?.let { item(key = "header") { it() } }
        sections.forEachIndexed { index, section ->
            val key = "${section.kind}-${section.day?.epochDay}"
            val isFirst = index == 0
            when {
                section.kind == Kind.DONE -> {
                    item(key = key) {
                        FoldRow(
                            text = stringResource(
                                if (view == TasksView.TODAY) R.string.tasks_done_today else R.string.tasks_completed
                            ),
                            count = section.count,
                            isOpen = showsDone,
                            onClick = { showsDone = !showsDone },
                            modifier = Modifier.padding(top = if (isFirst) 4.dp else 16.dp, bottom = 3.dp).animateItem()
                        )
                    }
                    if (showsDone) {
                        rows(
                            section, key, now, showsDay = true,
                            selectedTaskId, onTaskClick, onSetDone, onToggleSubtasks
                        )
                    }
                }
                section.kind == Kind.TODAY && view == TasksView.WEEK && onTodayClick != null -> {
                    item(key = key) {
                        SectionHeader(stringResource(UiR.string.common_today), section.count.toString(), isFirst)
                        SummaryRow(
                            icon = Icons.Outlined.EventAvailable,
                            text = pluralStringResource(R.plurals.tasks_count, section.count, section.count),
                            onClick = onTodayClick
                        )
                    }
                }
                else -> {
                    if (section.kind != Kind.TASKS) item(key = key) { NamedHeader(section, now, isFirst) }
                    rows(
                        section, key, now,
                        showsDay = section.kind == Kind.TASKS || section.kind == Kind.OVERDUE,
                        selectedTaskId, onTaskClick, onSetDone, onToggleSubtasks
                    )
                }
            }
        }
    }
}

private fun LazyListScope.rows(
    section: TasksSection,
    key: String,
    now: TaskDate,
    showsDay: Boolean,
    selectedTaskId: Long?,
    onTaskClick: (Long) -> Unit,
    onSetDone: (Long, Boolean) -> Unit,
    onToggleSubtasks: (Long, Boolean) -> Unit
) {
    itemsIndexed(section.rows, key = { _, row -> "$key-${row.task.id}" }) { index, row ->
        TaskItem(
            row = row,
            now = now,
            shape = groupShape(index, section.rows.size),
            showsDay = showsDay,
            isSelected = row.task.id == selectedTaskId,
            onClick = { onTaskClick(row.task.id) },
            onSetDone = { onSetDone(row.task.id, it) },
            onToggleSubtasks = { onToggleSubtasks(row.task.id, !row.isExpanded) },
            modifier = Modifier.padding(bottom = 3.dp).animateItem()
        )
    }
}

@Composable
private fun NamedHeader(section: TasksSection, now: TaskDate, isFirst: Boolean) = when (section.kind) {
    Kind.OVERDUE -> SectionHeader(
        stringResource(R.string.tasks_overdue), section.count.toString(), isFirst, MaterialTheme.colorScheme.error
    )
    Kind.DAY -> {
        val day = section.day ?: now
        if (day.epochDay == now.epochDay + 1) {
            SectionHeader(stringResource(R.string.tasks_tomorrow), day.dayWith("EEEMMMd"), isFirst)
        } else {
            SectionHeader(day.dayWith("EEEE"), day.dayWith("MMMd"), isFirst)
        }
    }
    else -> SectionHeader(stringResource(UiR.string.common_today), section.count.toString(), isFirst)
}

@Composable
internal fun SectionHeader(
    text: String,
    aside: String?,
    isFirst: Boolean,
    color: Color = MaterialTheme.colorScheme.onSurface,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        // A button is taller than the text, and brings its own air.
        modifier = Modifier.padding(
            start = 4.dp,
            end = if (action == null) 4.dp else 0.dp,
            top = if (isFirst) 4.dp else if (action == null) 18.dp else 10.dp,
            bottom = if (action == null) 8.dp else 0.dp
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.semantics { heading() }
        )
        aside?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        action?.let {
            Spacer(Modifier.weight(1f))
            it()
        }
    }
}

@Composable
private fun SummaryRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().testTag("tasks_week_today")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** The closed tasks, which are there but do not get in the way. */
@Composable
private fun FoldRow(text: String, count: Int, isOpen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().testTag("tasks_done")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(22.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(count.toString(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Icon(
                imageVector = if (isOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = stringResource(
                    if (isOpen) UiR.string.common_collapse else UiR.string.common_expand
                )
            )
        }
    }
}

internal fun groupShape(index: Int, size: Int): Shape = connectedListItemShape(positionOf(index, size))
