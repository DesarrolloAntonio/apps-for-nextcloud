package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags

@Composable
fun DeleteBookmarkDialog(
    bookmarkTitle: String,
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
        title = { Text("Move to trash") },
        text = {
            Text("\"$bookmarkTitle\" will be moved to the trash. You can restore it from there.")
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("bm_dlg_delete_bookmark_confirm")) {
                Text("Move to trash")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_delete_bookmark_cancel")) {
                Text("Cancel")
            }
        }
    )
}
