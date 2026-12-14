package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags

@Composable
fun RenameFolderDialog(
    currentTitle: String,
    onDismiss: () -> Unit,
    onRename: (newTitle: String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(currentTitle) }
    var titleError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId`
        // does not reach it: without this, the test tags inside are invisible to UiAutomator even
        // though they are on screen.
        // `imePadding`: without it the buttons go BEHIND the keyboard.
        modifier = Modifier.exposeTestTags().imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Rename Folder") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleError = false
                },
                label = { Text("Folder name") },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text("Folder name cannot be empty") }
                } else null,
                modifier = Modifier.fillMaxWidth().testTag("bm_dlg_rename_folder_name"),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                // The confirm button had no `testTag` while the cancel one did, so tests could only tap it
                // by its English text. An identifier costs nothing and survives a wording change.
                modifier = Modifier.testTag("bm_dlg_rename_folder_confirm"),
                onClick = {
                    if (title.isBlank()) {
                        titleError = true
                    } else {
                        onRename(title.trim())
                    }
                },
                enabled = title.trim() != currentTitle
            ) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_rename_folder_cancel")) {
                Text("Cancel")
            }
        }
    )
}
