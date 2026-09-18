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
        // Un `Dialog` abre su propia raíz de composición, así que el
        // `testTagsAsResourceId` de MainActivity no llega: sin esto los testTag de
        // dentro son invisibles para UiAutomator aunque se vean en pantalla.
        // `imePadding`: sin esto los botones se van DEBAJO del teclado (`BM-A3`).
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
                // El botón de confirmar no tenía `testTag` y el de cancelar sí, así que los tests
                // sólo podían pulsarlo por su texto en inglés. Un identificador no cuesta nada y
                // sobrevive a que alguien cambie la palabra.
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
