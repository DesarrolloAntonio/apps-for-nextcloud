package com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun CategoryDialog(
    currentCategory: String,
    existingCategories: List<String>,
    onCategorySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // Saved: turning the device does not lose what has been typed.
    var newCategory by rememberSaveable { mutableStateOf(currentCategory) }

    AlertDialog(
        // `imePadding`: without it the buttons go UNDER the keyboard.
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Label,
                contentDescription = null
            )
        },
        title = {
            Text(stringResource(R.string.notes_set_category))
        },
        text = {
            // With the keyboard open and several categories, the field at the bottom does not fit in the dialog. The
            // chips' `LazyRow` is horizontal, so it does not clash with this vertical scroll.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                // Existing categories as chips
                if (existingCategories.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.notes_existing_categories),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(existingCategories) { category ->
                            FilterChip(
                                selected = newCategory == category,
                                onClick = { newCategory = category },
                                label = { Text(category) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Text field for new/custom category
                OutlinedTextField(
                    value = newCategory,
                    onValueChange = { newCategory = it },
                    label = { Text(stringResource(R.string.notes_category_name)) },
                    placeholder = { Text(stringResource(R.string.notes_enter_category)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCategorySelected(newCategory.trim()) }
            ) {
                Text(stringResource(UiR.string.common_apply))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (currentCategory.isNotBlank()) {
                    TextButton(
                        onClick = { onCategorySelected("") }
                    ) {
                        Text(stringResource(UiR.string.common_remove))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(UiR.string.common_cancel))
                }
            }
        }
    )
}

@ThemePreviews
@Composable
private fun CategoryDialogPreview() = AppTheme {
    CategoryDialog(
        currentCategory = "Work",
        existingCategories = listOf("Personal", "Recipes", "Work"),
        onCategorySelected = {},
        onDismiss = {}
    )
}
