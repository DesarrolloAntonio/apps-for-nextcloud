package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.fullText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.groupShape
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskListsUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TrashedItem
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What was deleted on the server, tasks and lists, to have it back or to get rid of it. */
@Composable
internal fun TrashSheet(
    state: TaskListsUiState,
    now: TaskDate,
    viewModel: TaskListsViewModel,
    onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { viewModel.openTrash() }
    var isEmptying by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<TrashedItem?>(null) }
    TasksSheet(onDismiss, title = stringResource(R.string.tasks_trash), isScrollable = false) {
        val trash = state.trash
        state.error?.let {
            Text(it.asString(), color = MaterialTheme.colorScheme.error)
            if (trash == null) TextButton(viewModel::openTrash) { Text(stringResource(UiR.string.common_try_again)) }
        }
        when {
            trash == null -> if (state.error == null) Busy()
            !trash.isThere -> Text(stringResource(R.string.tasks_trash_none))
            trash.items.isEmpty() -> Text(stringResource(R.string.tasks_trash_empty))
            else -> {
                trash.keptDays?.let {
                    Text(
                        text = pluralStringResource(R.plurals.tasks_trash_kept, it, it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    itemsIndexed(trash.items, key = { _, item -> item.id }) { index, item ->
                        Surface(
                            shape = groupShape(index, trash.items.size),
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier.animateItem()
                        ) {
                            Trashed(
                                item, now, !state.isBusy,
                                onRestore = { viewModel.restore(item) },
                                onDelete = { deleting = item }
                            )
                        }
                    }
                }
                TextButton(
                    onClick = { isEmptying = true },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.align(Alignment.End).testTag("tasks_trash_empty")
                ) { Text(stringResource(R.string.tasks_trash_empty_it)) }
            }
        }
    }
    if (isEmptying) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.tasks_trash_empty_question),
            text = stringResource(R.string.tasks_trash_empty_why),
            onDismiss = { isEmptying = false },
            onConfirm = { isEmptying = false; viewModel.deleteForGood(state.trash?.items.orEmpty()) }
        )
    }
    deleting?.let { item ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.tasks_trash_delete_question),
            text = stringResource(R.string.tasks_trash_delete_why, item.title),
            onDismiss = { deleting = null },
            onConfirm = { deleting = null; viewModel.deleteForGood(listOf(item)) },
            confirmTestTag = "tasks_trash_confirm"
        )
    }
}

@Composable
private fun Trashed(
    item: TrashedItem,
    now: TaskDate,
    isEnabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val title = item.title.ifBlank { stringResource(R.string.tasks_untitled) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 16.dp, end = 4.dp)
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            val where = if (item.isList) stringResource(R.string.tasks_trash_list) else item.listName
            val since = item.deletedAt?.let { stringResource(R.string.tasks_trash_deleted, it.fullText(now)) }
            Text(
                text = listOfNotNull(where, since).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onRestore, enabled = isEnabled) {
            Icon(Icons.Outlined.RestoreFromTrash, stringResource(R.string.tasks_trash_restore_item, title))
        }
        IconButton(onClick = onDelete, enabled = isEnabled) {
            Icon(Icons.Outlined.DeleteForever, stringResource(R.string.tasks_trash_delete_item, title))
        }
    }
}
