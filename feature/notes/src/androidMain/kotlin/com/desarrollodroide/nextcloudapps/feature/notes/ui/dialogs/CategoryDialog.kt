package com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun CategoryDialog(
    currentCategory: String,
    existingCategories: List<String>,
    onCategorySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newCategory by remember { mutableStateOf(currentCategory) }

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
