package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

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
        // `imePadding`: without it the buttons end up BEHIND the keyboard.
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.deck_add_card_to, stackTitle)) },
        text = {
            // With the keyboard open the content does not fit, and `AlertDialog` does not scroll by itself: the
            // description field would **disappear** just while you are typing in it.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 255) title = it },
                    label = { Text(stringResource(R.string.deck_card_title_title_case)) },
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("${title.length}/255") },
                    // Without this, Enter ADDS A NEWLINE to the title and the card is created with it (the server
                    // stores the trailing `\n`).
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.deck_description_optional)) },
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
                Text(stringResource(UiR.string.common_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}
