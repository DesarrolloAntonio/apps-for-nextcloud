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
        // Checked against the server, not assumed: deleting a folder sends it to the TRASH together
        // with its subfolders (both can be restored), and the bookmarks inside are NOT deleted: they
        // survive without a folder. The web calls it "Move folder to the recycle bin" and does not
        // even ask for confirmation. The text must say that, not "everything inside is deleted".
        title = { Text("Move folder to trash") },
        text = {
            Text(
                "\"$folderTitle\" and its subfolders go to the trash, where you can restore " +
                    "them. The bookmarks inside stay, but without a folder."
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
