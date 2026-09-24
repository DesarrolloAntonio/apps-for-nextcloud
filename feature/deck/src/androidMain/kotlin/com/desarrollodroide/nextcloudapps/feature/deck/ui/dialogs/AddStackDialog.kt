package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStackDialog(
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    
    AlertDialog(
        // `imePadding`: sin esto los botones se van DEBAJO del teclado (`BM-A3`).
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text("Add List") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("List Title") },
                modifier = Modifier.fillMaxWidth(),
                // QA-A13-08: sin esto el Intro METE UN SALTO DE LÍNEA en el título, y la columna
                // se crea con él. Los diálogos de renombrar ya lo tenían; los de crear, no.
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(title.trim()) },
                enabled = title.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
