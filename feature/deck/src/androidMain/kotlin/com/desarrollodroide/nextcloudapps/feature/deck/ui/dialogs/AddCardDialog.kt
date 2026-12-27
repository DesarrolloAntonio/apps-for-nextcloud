package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun AddCardDialog(
    stackTitle: String,
    onDismiss: () -> Unit,
    onAdd: (title: String, description: String) -> Unit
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
                    onValueChange = { if (it.length <= CARD_TITLE_MAX_LENGTH) title = it },
                    label = { Text(stringResource(R.string.deck_card_title_title_case)) },
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("${title.length}/$CARD_TITLE_MAX_LENGTH") },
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

@ThemePreviews
@Composable
private fun AddCardDialogPreview() {
    AppTheme { AddCardDialog(stackTitle = "To do", onDismiss = {}, onAdd = { _, _ -> }) }
}
