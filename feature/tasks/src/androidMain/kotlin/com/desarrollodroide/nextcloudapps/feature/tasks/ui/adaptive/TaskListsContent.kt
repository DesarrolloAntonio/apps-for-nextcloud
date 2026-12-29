package com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.SectionHeader
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.groupShape
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.shownColor
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.text
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Where to go: the views that gather tasks of every list, and the lists.
 *
 * @param views which ones. On a phone the ones of the bar at the bottom are not repeated here.
 * @param showsSelected marks where one is, on a tablet, where this stays in view.
 */
@Composable
internal fun TaskListsContent(
    state: TasksUiState,
    views: List<TasksView>,
    showsSelected: Boolean,
    contentPadding: PaddingValues,
    onViewClick: (TasksView) -> Unit,
    onListClick: (TaskList) -> Unit,
    onNewListClick: () -> Unit,
    doing: ListsDoing,
    listsViewModel: TaskListsViewModel
) {
    val menu: @Composable (TaskList, Boolean, () -> Unit) -> Unit = { list, isOpen, close ->
        ListMenu(isOpen, list, doing, listsViewModel, close)
    }
    val (shared, own) = state.lists.partition { it.isShared }
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                views.forEachIndexed { index, view ->
                    PlaceRow(
                        name = viewName(view),
                        count = state.counts[view] ?: 0,
                        shape = groupShape(index, views.size),
                        isSelected = showsSelected && state.view == view,
                        onClick = { onViewClick(view) },
                        testTag = "tasks_view_${view.name.lowercase()}"
                    ) { ViewIcon(view) }
                }
            }
        }
        item {
            SectionHeader(stringResource(R.string.tasks_your_lists), aside = null, isFirst = false) {
                AddButton(stringResource(R.string.tasks_new_list), onNewListClick, "tasks_new_list")
            }
            ListRows(
                own, onListClick, counts = state.listCounts,
                selectedId = state.listId.takeIf { showsSelected && state.view == TasksView.LIST }, menu = menu
            )
        }
        if (shared.isNotEmpty()) item {
            SectionHeader(stringResource(R.string.tasks_shared_with_you), aside = null, isFirst = false)
            ListRows(
                shared, onListClick, counts = state.listCounts,
                selectedId = state.listId.takeIf { showsSelected && state.view == TasksView.LIST }, menu = menu
            )
        }
        item {
            val more = listOfNotNull(
                Triple(R.string.tasks_reorder_lists, Icons.Outlined.SwapVert, ListDoing.ORDER)
                    .takeIf { state.lists.size > 1 },
                Triple(R.string.tasks_trash, Icons.Outlined.Delete, ListDoing.TRASH),
                Triple(R.string.tasks_options, Icons.Outlined.Tune, ListDoing.OPTIONS)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 18.dp)) {
                more.forEachIndexed { index, (name, icon, what) ->
                    PlaceRow(
                        name = stringResource(name),
                        count = null,
                        shape = groupShape(index, more.size),
                        isSelected = false,
                        onClick = { doing.open(what) },
                        testTag = "tasks_${what.name.lowercase()}"
                    ) {
                        PlaceIcon(
                            icon, MaterialTheme.colorScheme.surfaceContainerHighest,
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * @param counts null where how many tasks they have is beside the point.
 * @param menu what opens by holding one of them.
 */
@Composable
internal fun ListRows(
    lists: List<TaskList>,
    onListClick: (TaskList) -> Unit,
    counts: Map<Long, Int>? = null,
    selectedId: Long? = null,
    menu: (@Composable (list: TaskList, isOpen: Boolean, close: () -> Unit) -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        lists.forEachIndexed { index, list ->
            PlaceRow(
                name = list.name,
                detail = list.ownerName?.let {
                    if (list.canWrite) it else stringResource(R.string.tasks_owner_read_only, it)
                },
                count = counts?.let { it[list.id] ?: 0 },
                shape = groupShape(index, lists.size),
                isSelected = list.id == selectedId,
                isLocked = !list.canWrite,
                onClick = { onListClick(list) },
                testTag = "tasks_list_${list.id}",
                menuName = stringResource(R.string.tasks_list_options, list.name),
                menu = menu?.let { { isOpen, close -> it(list, isOpen, close) } }
            ) {
                val color = list.shownColor()
                PlaceIcon(Icons.Filled.Checklist, color, if (color.luminance() > 0.45f) Color.Black else Color.White)
            }
        }
    }
}

/** Next to the name of a section, to put something in it. */
@Composable
internal fun AddButton(text: String, onClick: () -> Unit, testTag: String) {
    TextButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(text, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
internal fun viewName(view: TasksView): String = stringResource(
    when (view) {
        TasksView.TODAY -> UiR.string.common_today
        TasksView.WEEK -> R.string.tasks_next_7_days
        TasksView.IMPORTANT -> R.string.tasks_important
        TasksView.ALL -> R.string.tasks_all_tasks
        TasksView.CURRENT -> R.string.tasks_view_current
        TasksView.COMPLETED -> R.string.tasks_completed
        TasksView.LIST -> UiR.string.common_tasks
    }
)

@Composable
private fun ViewIcon(view: TasksView) = PlaceIcon(
    icon = when (view) {
        TasksView.TODAY -> Icons.Outlined.EventAvailable
        TasksView.WEEK -> Icons.Outlined.CalendarMonth
        TasksView.IMPORTANT -> Icons.Filled.Star
        TasksView.COMPLETED -> Icons.Filled.CheckCircle
        TasksView.CURRENT -> Icons.AutoMirrored.Outlined.TrendingUp
        else -> Icons.Outlined.Inbox
    },
    container = MaterialTheme.colorScheme.secondaryContainer,
    ink = MaterialTheme.colorScheme.onSecondaryContainer
)

@Composable
private fun PlaceIcon(icon: ImageVector, container: Color, ink: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(40.dp).clip(ExpressiveShape.Squircle.asShape()).background(container)
    ) { Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(21.dp)) }
}

@Composable
private fun PlaceRow(
    name: String,
    count: Int?,
    shape: Shape,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    detail: String? = null,
    isLocked: Boolean = false,
    menuName: String? = null,
    menu: (@Composable (isOpen: Boolean, close: () -> Unit) -> Unit)? = null,
    icon: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var isMenuOpen by remember { mutableStateOf(false) }
    Surface(
        shape = shape,
        color = if (isSelected) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .combinedClickable(
                    onClick = onClick, onLongClick = menu?.let { { isMenuOpen = true } }, onLongClickLabel = menuName
                )
                .heightIn(min = 60.dp).padding(start = 12.dp, end = 18.dp, top = 8.dp, bottom = 8.dp)
        ) {
            icon()
            Column(Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                detail?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                menu?.let { Box { it(isMenuOpen) { isMenuOpen = false } } }
            }
            if (isLocked) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            count?.let {
                Text(it.toString(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
