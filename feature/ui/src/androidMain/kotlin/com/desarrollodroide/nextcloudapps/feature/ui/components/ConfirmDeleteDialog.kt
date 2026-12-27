package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * Asks before deleting something.
 *
 * It does not close itself: [onConfirm] has to take it off the screen.
 *
 * @param text what is lost, or where it can be recovered from.
 * @param confirmText null, "Delete".
 * @param icon null, none, and then the title goes to the left and not in the middle.
 * @param isDestructive false leaves the confirm button in the usual colour instead of `error`.
 * @param textMaxLines beyond them [text] is cut with an ellipsis, for a name inside it that can be very long.
 */
@Composable
fun ConfirmDeleteDialog(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmText: String? = null,
    icon: ImageVector? = Icons.Default.Delete,
    confirmTestTag: String? = null,
    cancelTestTag: String? = null,
    isDestructive: Boolean = true,
    textMaxLines: Int = Int.MAX_VALUE
) {
    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId`
        // does not reach it: without this, the test tags inside are invisible to UiAutomator even
        // though they are on screen.
        modifier = Modifier.exposeTestTags(),
        onDismissRequest = onDismiss,
        icon = icon?.let {
            { Icon(imageVector = it, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
        },
        title = { Text(title) },
        text = {
            Text(
                text = text,
                maxLines = textMaxLines,
                overflow = if (textMaxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.optionalTestTag(confirmTestTag),
                colors = if (isDestructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                }
            ) {
                Text(confirmText ?: stringResource(R.string.common_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.optionalTestTag(cancelTestTag)) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@ThemePreviews
@Composable
private fun ConfirmDeleteDialogPreview() {
    AppTheme {
        ConfirmDeleteDialog(
            title = "Delete note",
            text = "\"Shopping\" will be deleted. This can't be undone.",
            onDismiss = {},
            onConfirm = {}
        )
    }
}

@ThemePreviews
@Composable
private fun ConfirmDeleteDialogWithoutIconPreview() {
    AppTheme {
        ConfirmDeleteDialog(
            title = "Empty trash?",
            text = "Everything in it will be deleted for good.",
            onDismiss = {},
            onConfirm = {},
            confirmText = "Empty trash",
            icon = null
        )
    }
}
