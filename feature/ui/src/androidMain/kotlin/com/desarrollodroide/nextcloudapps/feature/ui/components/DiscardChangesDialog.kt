package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * Asks before losing what has been written and not saved. It does not close itself: both answers have to take it off the
 * screen.
 *
 * @param text what is lost, or null for the general one.
 */
@Composable
fun DiscardChangesDialog(onKeepEditing: () -> Unit, onDiscard: () -> Unit, text: String? = null) = AlertDialog(
    modifier = Modifier.exposeTestTags(),
    onDismissRequest = onKeepEditing,
    title = { Text(stringResource(R.string.common_discard_changes)) },
    text = { Text(text ?: stringResource(R.string.common_discard_changes_text)) },
    confirmButton = {
        TextButton(onClick = onDiscard, modifier = Modifier.testTag("discard_confirm")) {
            Text(stringResource(R.string.common_discard), color = MaterialTheme.colorScheme.error)
        }
    },
    dismissButton = {
        TextButton(onClick = onKeepEditing, modifier = Modifier.testTag("discard_keep_editing")) {
            Text(stringResource(R.string.common_keep_editing))
        }
    }
)
