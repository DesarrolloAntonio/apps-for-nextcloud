package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun DeleteBookmarkDialog(
    bookmarkTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId`
        // does not reach it: without this, the test tags inside are invisible to UiAutomator even
        // though they are on screen.
        modifier = Modifier.exposeTestTags(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(stringResource(R.string.bookmarks_move_to_trash)) },
        text = {
            Text(stringResource(R.string.bookmarks_will_be_moved_to_the_trash_you_can_restore, bookmarkTitle))
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("bm_dlg_delete_bookmark_confirm")) {
                Text(stringResource(R.string.bookmarks_move_to_trash))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_delete_bookmark_cancel")) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}
