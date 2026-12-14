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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareActions
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareLoading
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareMessage
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareModeSwitch
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharePickerRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSectionLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSheet

/**
 * "Save to Notes": editable title and text, and the category. Saving closes; it does not open the app.
 *
 * With "Add to note" the title disappears and, below the categories, the list of notes of the
 * chosen one appears (with search): what is shared is appended to the end of the selected note.
 */
@Composable
fun ShareNoteSheet(
    state: ShareNoteState,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onAppendingChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onNoteSelected: (Int) -> Unit,
    onSave: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit
) {
    ShareSheet(title = "Save to Notes", icon = Icons.AutoMirrored.Filled.StickyNote2, onDismiss = onDismiss) {
        when (state) {
            ShareNoteState.Loading, is ShareNoteState.Saved -> ShareLoading()
            ShareNoteState.NotSignedIn -> ShareMessage(
                text = "Sign in to Apps for Nextcloud first to save notes.",
                action = "Open app",
                onAction = onOpenApp,
                onDismiss = onDismiss
            )
            ShareNoteState.NothingToSave -> ShareMessage(text = "There's nothing to save.", onDismiss = onDismiss)
            is ShareNoteState.Ready -> {
                ShareModeSwitch(
                    newLabel = "New note",
                    appendLabel = "Add to note",
                    appending = state.appending,
                    onAppendingChange = onAppendingChange
                )
                if (!state.appending) {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = onTitleChange,
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.size(12.dp))
                }
                OutlinedTextField(
                    value = state.content,
                    onValueChange = onContentChange,
                    label = { Text(if (state.appending) "Text to add" else "Text") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                ShareSectionLabel("Category")
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = if (state.appending) 160.dp else 260.dp)
                ) {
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

                if (state.appending) {
                    ShareSectionLabel("Note")
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = { Text("Search notes") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.size(8.dp))
                    if (state.notes.isEmpty()) {
                        Text(
                            if (state.query.isBlank()) "No notes in this category." else "No notes match.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                            items(state.notes, key = { it.id }) { note ->
                                SharePickerRow(
                                    title = note.title,
                                    icon = Icons.AutoMirrored.Filled.StickyNote2,
                                    selected = state.selectedNoteId == note.id,
                                    onClick = { onNoteSelected(note.id) }
                                )
                            }
                        }
                    }
                }

                ShareActions(
                    error = state.error,
                    isSaving = state.isSaving,
                    saveEnabled = if (state.appending) {
                        state.content.isNotBlank() && state.selectedNoteId != null
                    } else {
                        state.title.isNotBlank() || state.content.isNotBlank()
                    },
                    onSave = onSave,
                    onDismiss = onDismiss
                )
            }
        }
    }
}
