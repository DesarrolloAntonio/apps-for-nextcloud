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
        // `imePadding`: without it the buttons end up BEHIND the keyboard.
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text("Add List") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("List Title") },
                modifier = Modifier.fillMaxWidth(),
                // Without this, Enter ADDS A NEWLINE to the title and the column is created with it. The
                // rename dialogs already handled it; the create ones did not.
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
