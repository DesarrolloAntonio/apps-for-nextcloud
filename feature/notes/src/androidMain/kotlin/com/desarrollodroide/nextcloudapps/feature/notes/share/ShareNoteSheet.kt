package com.desarrollodroide.nextcloudapps.feature.notes.share

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.LabelOff
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareActions
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareLoading
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareMessage
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharePickerRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSectionLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSheet

/** «Save to Notes»: título y texto editables y la categoría. Guardar cierra; no abre la app. */
@Composable
fun ShareNoteSheet(
    state: ShareNoteState,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onSave: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit
) {
    ShareSheet(title = "Save to Notes", icon = Icons.AutoMirrored.Filled.StickyNote2, onDismiss = onDismiss) {
        when (state) {
            ShareNoteState.Loading, is ShareNoteState.Saved -> ShareLoading()
            ShareNoteState.NotSignedIn -> ShareMessage(
                text = "Sign in to NextcloudApps first to save notes.",
                action = "Open app",
                onAction = onOpenApp,
                onDismiss = onDismiss
            )
            ShareNoteState.NothingToSave -> ShareMessage(text = "There's nothing to save.", onDismiss = onDismiss)
            is ShareNoteState.Ready -> {
                OutlinedTextField(
                    value = state.title,
                    onValueChange = onTitleChange,
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.size(12.dp))
                OutlinedTextField(
                    value = state.content,
                    onValueChange = onContentChange,
                    label = { Text("Text") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                ShareSectionLabel("Category")
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                    item(key = "__none") {
                        SharePickerRow(
                            title = "No category",
                            icon = Icons.AutoMirrored.Filled.LabelOff,
                            selected = state.selectedCategory == NO_CATEGORY,
                            onClick = { onCategorySelected(NO_CATEGORY) }
                        )
                    }
                    items(state.categories, key = { it }) { category ->
                        SharePickerRow(
                            title = category,
                            icon = Icons.AutoMirrored.Filled.Label,
                            selected = state.selectedCategory == category,
                            onClick = { onCategorySelected(category) }
                        )
                    }
                }

                ShareActions(
                    error = state.error,
                    isSaving = state.isSaving,
                    saveEnabled = state.title.isNotBlank() || state.content.isNotBlank(),
                    onSave = onSave,
                    onDismiss = onDismiss
                )
            }
        }
    }
}
