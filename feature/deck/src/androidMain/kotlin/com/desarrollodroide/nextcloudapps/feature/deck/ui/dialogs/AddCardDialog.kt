package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCardDialog(
    stackTitle: String,
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    
    AlertDialog(
        // `imePadding`: con el teclado abierto los botones se quedaban DEBAJO del teclado. Mismo
        // caso que en `CreateBookmarkDialog` (`BM-A3`) y en `ShareFolderDialog`.
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text("Add Card to $stackTitle") },
        text = {
            // Con el teclado abierto el contenido no cabe y el campo de descripción **desaparecía**
            // —justo cuando lo estás escribiendo—. El `AlertDialog` no hace scroll por su cuenta.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 255) title = it },
                    label = { Text("Card Title") },
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("${title.length}/255") },
                    // QA-A13-08: sin esto el Intro METE UN SALTO DE LÍNEA en el título, y la
                    // tarjeta se crea con él —medido contra el servidor: `QA_A11_TarjetaDeB\n`—.
                    // Los diálogos de renombrar ya lo tenían; los de crear, no.
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(title.trim(), description) },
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
