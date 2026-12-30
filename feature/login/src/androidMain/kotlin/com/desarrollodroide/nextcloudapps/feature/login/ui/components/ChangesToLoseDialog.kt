package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import com.desarrollodroide.nextcloudapps.login.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Another account is about to sign in, and that deletes what the previous one has not uploaded. */
@Composable
internal fun ChangesToLoseDialog(
    changes: String,
    onGoOn: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        // A touch outside is not an answer.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.login_changes_to_lose_title)) },
        text = { Text(changes) },
        confirmButton = {
            TextButton(onClick = onGoOn) {
                Text(stringResource(R.string.login_lose_changes), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(UiR.string.common_cancel)) } }
    )
}
