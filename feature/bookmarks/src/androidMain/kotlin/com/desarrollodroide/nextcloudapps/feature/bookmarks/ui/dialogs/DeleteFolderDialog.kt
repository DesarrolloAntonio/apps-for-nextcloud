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
        // Un `Dialog` abre su propia raíz de composición, así que el
        // `testTagsAsResourceId` de MainActivity no llega: sin esto los testTag de
        // dentro son invisibles para UiAutomator aunque se vean en pantalla.
        modifier = Modifier.exposeTestTags(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        // Medido contra el servidor (2026-08-20), no supuesto: borrar una carpeta la manda a la
        // PAPELERA junto con sus subcarpetas —las dos se pueden restaurar—, y los marcadores de
        // dentro NO se borran: sobreviven sin carpeta. La web lo llama «Colocar carpeta en la
        // papelera de reciclaje» y ni siquiera pide confirmación.
        //
        // Antes esto decía «se borra» y sólo hablaba de los marcadores; iOS decía justo lo
        // contrario («se borra todo lo de dentro, no se puede deshacer»). Las dos mentían.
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
