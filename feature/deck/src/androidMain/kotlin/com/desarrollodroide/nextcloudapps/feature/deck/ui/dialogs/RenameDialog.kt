package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Changes the name of a board, a list or a card. It opens ready to write, and there is nothing to save until the name
 * is another one.
 *
 * @param onConfirm it receives the name without spaces around it. It has to take the dialog off the screen.
 * @param maxLength null if the server does not mind. Otherwise what is written is counted under the field.
 */
@Composable
fun RenameDialog(
    title: String,
    label: String,
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    maxLength: Int? = null
) {
    var name by rememberSaveable { mutableStateOf(currentName) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        // `imePadding`: without it the buttons end up BEHIND the keyboard.
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(text = title, fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (maxLength == null || it.length <= maxLength) name = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                label = { Text(label) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                supportingText = maxLength?.let { { Text("${name.length}/$it") } }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank() && name.trim() != currentName
            ) {
                Text(text = stringResource(UiR.string.common_save), fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
        },
        shape = RoundedCornerShape(16.dp)
    )
}

@ThemePreviews
@Composable
private fun RenameDialogPreview() {
    AppTheme {
        RenameDialog(
            title = stringResource(R.string.deck_edit_card_title),
            label = stringResource(R.string.deck_card_title),
            currentName = "Shopping",
            onDismiss = {},
            onConfirm = {},
            maxLength = CARD_TITLE_MAX_LENGTH
        )
    }
}
