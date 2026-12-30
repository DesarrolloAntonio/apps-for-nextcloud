package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * Asks for a name, to create something or to rename it.
 *
 * @param emptyError what the field says when confirming with it blank.
 * @param onConfirm it receives the name without spaces around it, and never blank.
 * @param initialName the current name when renaming; while it has not changed there is nothing to confirm.
 */
@Composable
fun NameDialog(
    title: String,
    icon: ImageVector,
    label: String,
    emptyError: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    initialName: String = "",
    placeholder: String? = null,
    inputTestTag: String? = null,
    confirmTestTag: String? = null,
    cancelTestTag: String? = null
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var isError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId` does not reach it:
        // without `exposeTestTags`, UiAutomator does not see the test tags inside. Without `imePadding` the buttons
        // are hidden BEHIND the keyboard.
        modifier = Modifier.exposeTestTags().imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    isError = false
                },
                label = { Text(label) },
                placeholder = placeholder?.let { { Text(it) } },
                isError = isError,
                supportingText = if (isError) {
                    { Text(emptyError) }
                } else null,
                modifier = Modifier.fillMaxWidth().optionalTestTag(inputTestTag),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                modifier = Modifier.optionalTestTag(confirmTestTag),
                onClick = {
                    if (name.isBlank()) {
                        isError = true
                    } else {
                        onConfirm(name.trim())
                    }
                },
                // Only when renaming: a new name can be confirmed blank, and then the field says what is missing.
                enabled = initialName.isEmpty() || name.trim() != initialName
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.optionalTestTag(cancelTestTag)) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
