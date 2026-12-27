package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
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
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R as UiR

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
        title = { Text(stringResource(R.string.deck_add_list_title_case)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.deck_list_title_title_case)) },
                modifier = Modifier.fillMaxWidth(),
                // Without this, Enter ADDS A NEWLINE to the title and the column is created with it.
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(title.trim()) },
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
private fun AddStackDialogPreview() {
    AppTheme { AddStackDialog(onDismiss = {}, onAdd = {}) }
}
