package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive.viewName
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.ListName
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.groupShape
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.ViewVisibility
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.tasks.R

/**
 * How the tasks are seen on this device.
 *
 * @param views the ones that may be there or not.
 */
@Composable
internal fun OptionsSheet(
    state: TasksUiState,
    views: List<TasksView>,
    onDefaultList: (listId: Long?) -> Unit,
    onViewVisibility: (TasksView, ViewVisibility) -> Unit,
    onDismiss: () -> Unit
) = TasksSheet(onDismiss, title = stringResource(R.string.tasks_options)) {
    Text(stringResource(R.string.tasks_default_list), fontWeight = FontWeight.SemiBold)
    val last = stringResource(R.string.tasks_default_list_last)
    val chosen = state.writableLists.firstOrNull { it.id == state.defaultListId }
    Choice(
        text = chosen?.name ?: last,
        options = listOf<Pair<Long?, String>>(null to last) + state.writableLists.map { it.id to it.name },
        chosen = chosen?.id,
        onChoose = onDefaultList
    )
    Text(stringResource(R.string.tasks_views_shown), fontWeight = FontWeight.SemiBold)
    val names = mapOf(
        ViewVisibility.ALWAYS to stringResource(R.string.tasks_view_always),
        ViewVisibility.WITH_TASKS to stringResource(R.string.tasks_view_with_tasks),
        ViewVisibility.NEVER to stringResource(R.string.tasks_view_never)
    )
    Column {
        for (view in views) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(viewName(view), Modifier.weight(1f))
                val visibility = state.visibilityOf(view)
                Choice(names.getValue(visibility), names.toList(), visibility) { onViewVisibility(view, it) }
            }
        }
    }
}

/** @param onSave with every list, in their new order. */
@Composable
internal fun OrderListsSheet(
    lists: List<TaskList>,
    isBusy: Boolean,
    error: String?,
    onSave: (List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    var order by rememberSaveable { mutableStateOf(lists.map { it.id }) }
    val shown = order.mapNotNull { id -> lists.firstOrNull { it.id == id } }
    fun move(id: Long, step: Int) {
        val to = order.indexOf(id) + step
        order = (order - id).let { it.take(to) + id + it.drop(to) }
    }
    TasksSheet(onDismiss, title = stringResource(R.string.tasks_reorder_lists)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            shown.forEachIndexed { index, list ->
                Surface(shape = groupShape(index, shown.size), color = MaterialTheme.colorScheme.background) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp)
                    ) {
                        ListName(list, Modifier.weight(1f))
                        IconButton(onClick = { move(list.id, -1) }, enabled = index > 0) {
                            Icon(
                                Icons.Outlined.KeyboardArrowUp, stringResource(R.string.tasks_list_up, list.name)
                            )
                        }
                        IconButton(
                            onClick = { move(list.id, 1) },
                            enabled = index < shown.lastIndex,
                            modifier = Modifier.testTag("tasks_list_down_$index")
                        ) {
                            Icon(
                                Icons.Outlined.KeyboardArrowDown, stringResource(R.string.tasks_list_down, list.name)
                            )
                        }
                    }
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        SheetButtons({ onSave(order) }, onDismiss, "tasks_order_save", canSave = !isBusy)
    }
}
