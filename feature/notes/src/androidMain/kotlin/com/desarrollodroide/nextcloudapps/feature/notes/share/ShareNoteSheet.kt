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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareActions
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareLoading
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareMessage
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareModeSwitch
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharePickerRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSectionLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSheet
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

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
    ShareSheet(
        title = stringResource(UiR.string.common_save_to_notes),
        icon = Icons.AutoMirrored.Filled.StickyNote2,
        onDismiss = onDismiss
    ) {
        when (state) {
            ShareNoteState.Loading, is ShareNoteState.Saved -> ShareLoading()
            ShareNoteState.NotSignedIn -> ShareMessage(
                text = stringResource(R.string.notes_sign_in_to_apps_for_nextcloud_first_to_save),
                action = stringResource(UiR.string.common_open_app),
                onAction = onOpenApp,
                onDismiss = onDismiss
            )
            ShareNoteState.NothingToSave -> ShareMessage(
                text = stringResource(R.string.notes_theres_nothing_to_save),
                onDismiss = onDismiss
            )
            is ShareNoteState.Ready -> {
                ShareModeSwitch(
                    newLabel = stringResource(R.string.notes_new_note),
                    appendLabel = stringResource(R.string.notes_add_to_note),
                    appending = state.appending,
                    onAppendingChange = onAppendingChange
                )
                if (!state.appending) {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = onTitleChange,
                        label = { Text(stringResource(R.string.notes_title)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.size(12.dp))
                }
                OutlinedTextField(
                    value = state.content,
                    onValueChange = onContentChange,
                    label = {
                        Text(
                            stringResource(if (state.appending) UiR.string.common_text_to_add else R.string.notes_text)
                        )
                    },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                ShareSectionLabel(stringResource(R.string.notes_category))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = if (state.appending) 160.dp else 260.dp)
                ) {
                    item(key = "__none") {
                        SharePickerRow(
                            title = stringResource(UiR.string.common_no_category),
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
                    ShareSectionLabel(stringResource(R.string.notes_note))
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(stringResource(R.string.notes_search_notes)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.size(8.dp))
                    if (state.notes.isEmpty()) {
                        Text(
                            stringResource(
                                if (state.query.isBlank()) {
                                    R.string.notes_no_notes_in_this_category
                                } else {
                                    R.string.notes_no_notes_match
                                }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                            items(state.notes, key = { it.id }) { note ->
                                SharePickerRow(
                                    title = note.title.ifBlank { stringResource(R.string.notes_untitled) },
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
