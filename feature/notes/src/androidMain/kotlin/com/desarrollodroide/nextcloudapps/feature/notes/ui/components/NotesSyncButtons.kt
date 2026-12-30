package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** For the bar of the entry screen: what is still to be uploaded and what is in conflict. Without either, nothing. */
@Composable
internal fun NotesSyncButtons(
    pendingCount: Int,
    conflictCount: Int,
    onSyncClick: () -> Unit,
    onConflictsClick: () -> Unit
) {
    if (pendingCount > 0) {
        TopBarButton(
            icon = Icons.Default.Sync,
            contentDescription = stringResource(UiR.string.common_sync_pending_changes),
            onClick = onSyncClick,
            count = pendingCount
        )
    }
    if (conflictCount > 0) {
        TopBarButton(
            icon = Icons.Default.Warning,
            contentDescription = stringResource(R.string.notes_sync_conflicts),
            onClick = onConflictsClick,
            count = conflictCount
        )
    }
}
