package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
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
fun RenameTagDialog(
    currentTag: String,
    onDismiss: () -> Unit,
    onRename: (newTag: String) -> Unit
) {
    var newTag by rememberSaveable { mutableStateOf(currentTag) }
    var tagError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId` does not reach it:
        // without `exposeTestTags`, UiAutomator does not see the test tags inside. Without `imePadding` the buttons
        // are hidden BEHIND the keyboard.
        modifier = Modifier.exposeTestTags().imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Label,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.bookmarks_rename_tag)) },
        text = {
            OutlinedTextField(
                value = newTag,
                onValueChange = {
                    newTag = it
                    tagError = false
                },
                label = { Text(stringResource(R.string.bookmarks_tag_name)) },
                isError = tagError,
                supportingText = if (tagError) {
                    { Text(stringResource(R.string.bookmarks_tag_name_cannot_be_empty)) }
                } else null,
                modifier = Modifier.fillMaxWidth().testTag("bm_dlg_rename_tag_name"),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (newTag.isBlank()) {
                        tagError = true
                    } else {
                        onRename(newTag.trim())
                    }
                },
                enabled = newTag.trim() != currentTag
            ) {
                Text(stringResource(UiR.string.common_rename))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_rename_tag_cancel")) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}
