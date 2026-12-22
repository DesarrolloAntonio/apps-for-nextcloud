package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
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
fun RenameFolderDialog(
    currentTitle: String,
    onDismiss: () -> Unit,
    onRename: (newTitle: String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(currentTitle) }
    var titleError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId` does not reach it:
        // without `exposeTestTags`, UiAutomator does not see the test tags inside. Without `imePadding` the buttons
        // are hidden BEHIND the keyboard.
        modifier = Modifier.exposeTestTags().imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.bookmarks_rename_folder)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleError = false
                },
                label = { Text(stringResource(UiR.string.common_folder_name)) },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text(stringResource(R.string.bookmarks_folder_name_cannot_be_empty)) }
                } else null,
                modifier = Modifier.fillMaxWidth().testTag("bm_dlg_rename_folder_name"),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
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
                Text(stringResource(UiR.string.common_rename))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_rename_folder_cancel")) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}
