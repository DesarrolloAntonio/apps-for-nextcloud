package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags

@Composable
fun RenameTagDialog(
    currentTag: String,
    onDismiss: () -> Unit,
    onRename: (newTag: String) -> Unit
) {
    var newTag by rememberSaveable { mutableStateOf(currentTag) }
    var tagError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        // Un `Dialog` abre su propia raíz de composición, así que el
        // `testTagsAsResourceId` de MainActivity no llega: sin esto los testTag de
        // dentro son invisibles para UiAutomator aunque se vean en pantalla.
        // `imePadding`: sin esto los botones se van DEBAJO del teclado (`BM-A3`).
        modifier = Modifier.exposeTestTags().imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Label,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Rename Tag") },
        text = {
            OutlinedTextField(
                value = newTag,
                onValueChange = {
                    newTag = it
                    tagError = false
                },
                label = { Text("Tag name") },
                isError = tagError,
                supportingText = if (tagError) {
                    { Text("Tag name cannot be empty") }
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
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_rename_tag_cancel")) {
                Text("Cancel")
            }
        }
    )
}
