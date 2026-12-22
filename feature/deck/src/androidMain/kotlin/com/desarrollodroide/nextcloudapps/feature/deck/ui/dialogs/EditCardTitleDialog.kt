package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditCardTitleDialog(
    currentTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(currentTitle) }
    val focusRequester = remember { FocusRequester() }
    
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    
    AlertDialog(
        // `imePadding`: without it the buttons end up BEHIND the keyboard.
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.deck_edit_card_title),
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 255) title = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    label = { Text(stringResource(R.string.deck_card_title)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    supportingText = { Text("${title.length}/255") }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (title.isNotBlank() && title != currentTitle) {
                        onConfirm(title.trim())
                    }
                },
                enabled = title.isNotBlank() && title.trim() != currentTitle
            ) {
                Text(
                    text = stringResource(UiR.string.common_save),
                    fontWeight = FontWeight.Medium
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(UiR.string.common_cancel))
            }
        },
        shape = RoundedCornerShape(16.dp)
    )
}
