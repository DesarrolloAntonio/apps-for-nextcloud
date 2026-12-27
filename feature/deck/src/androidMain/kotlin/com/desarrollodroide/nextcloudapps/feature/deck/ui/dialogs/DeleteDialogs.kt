package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Asks before deleting one thing: a card, a comment, a label… Neither this one nor [DeleteWithContentsDialog] closes
 * itself: [onConfirm] has to take it off the screen.
 *
 * @param confirmText null, "Delete".
 */
@Composable
fun DeleteDialog(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmText: String? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText ?: stringResource(UiR.string.common_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
        }
    )
}

/** The one for a list or a board, with a warning: everything inside goes with it. */
@Composable
fun DeleteWithContentsDialog(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(text = title, fontSize = 20.sp, fontWeight = FontWeight.Bold) },
        text = { Text(text = text, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(text = stringResource(UiR.string.common_delete), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
        }
    )
}

@ThemePreviews
@Composable
private fun DeleteDialogPreview() {
    AppTheme {
        DeleteDialog(
            title = stringResource(R.string.deck_delete_card),
            text = stringResource(R.string.deck_delete_this_cant_be_undone, "Shopping"),
            onDismiss = {},
            onConfirm = {}
        )
    }
}

@ThemePreviews
@Composable
private fun DeleteWithContentsDialogPreview() {
    AppTheme {
        DeleteWithContentsDialog(
            title = stringResource(R.string.deck_delete_board_title_case),
            text = stringResource(R.string.deck_delete_with_all_its_lists_and_cards_for_a, "My Project Board"),
            onDismiss = {},
            onConfirm = {}
        )
    }
}
