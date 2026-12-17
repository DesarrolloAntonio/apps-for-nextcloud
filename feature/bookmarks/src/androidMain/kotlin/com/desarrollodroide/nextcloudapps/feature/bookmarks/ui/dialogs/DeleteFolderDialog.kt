package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags

@Composable
fun DeleteFolderDialog(
    folderTitle: String,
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
        // Deleting a folder sends it to the trash with everything inside. The bookmarks do not show up there on their
        // own, but they come back when the folder is restored.
        title = { Text("Move folder to trash") },
        text = {
            Text(
                "\"$folderTitle\" goes to the trash with its subfolders and bookmarks. " +
                    "Restoring the folder brings them back."
            )
        },
        confirmButton = {
            TextButton(
                modifier = Modifier.testTag("bm_dlg_delete_folder_confirm"),
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Move to trash")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_delete_folder_cancel")) {
                Text("Cancel")
            }
        }
    )
}
