package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun RenameFolderDialog(
    currentTitle: String,
    onDismiss: () -> Unit,
    onRename: (newTitle: String) -> Unit
) {
    var title by remember { mutableStateOf(currentTitle) }
    var titleError by remember { mutableStateOf(false) }

    AlertDialog(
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
