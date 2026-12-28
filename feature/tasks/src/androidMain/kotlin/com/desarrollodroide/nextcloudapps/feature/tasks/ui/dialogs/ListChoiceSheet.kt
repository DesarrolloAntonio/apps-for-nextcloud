package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive.ListRows
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList

/** @param selectedId the one the task is in, which is not another choice. */
@Composable
internal fun ListChoiceSheet(
    title: String,
    lists: List<TaskList>,
    selectedId: Long?,
    onPick: (TaskList) -> Unit,
    onDismiss: () -> Unit
) {
    TasksSheet(onDismiss, title = title) {
        ListRows(lists, onListClick = { if (it.id == selectedId) onDismiss() else onPick(it) }, selectedId = selectedId)
    }
}
