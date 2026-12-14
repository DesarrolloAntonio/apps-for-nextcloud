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
        // `imePadding`: with the keyboard open the buttons ended up BEHIND it. Same case as in
        // `CreateBookmarkDialog` and `ShareFolderDialog`.
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text("Add Card to $stackTitle") },
        text = {
            // With the keyboard open the content does not fit and the description field **disappeared**,
            // just while you are typing in it. `AlertDialog` does not scroll by itself.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 255) title = it },
                    label = { Text("Card Title") },
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("${title.length}/255") },
                    // Without this, Enter ADDS A NEWLINE to the title and the card is created with it (the
                    // server stores the trailing `\n`). The rename dialogs already handled it; the create ones
                    // did not.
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
