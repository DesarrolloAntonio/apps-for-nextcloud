package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun CreateFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var titleError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId` does not reach it:
        // without `exposeTestTags`, UiAutomator does not see the test tags inside. Without `imePadding` the buttons
        // are hidden BEHIND the keyboard.
        modifier = Modifier.exposeTestTags().imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.CreateNewFolder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.bookmarks_new_folder)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleError = false
                },
                label = { Text(stringResource(UiR.string.common_folder_name)) },
                placeholder = { Text(stringResource(R.string.bookmarks_my_folder)) },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text(stringResource(R.string.bookmarks_folder_name_cannot_be_empty)) }
                } else null,
                modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_folder_name"),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                modifier = Modifier.testTag("bm_dlg_create_folder_confirm"),
                onClick = {
                    if (title.isBlank()) {
                        titleError = true
                    } else {
                        onCreate(title.trim())
                    }
                }
            ) {
                Text(stringResource(UiR.string.common_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_create_folder_cancel")) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}
