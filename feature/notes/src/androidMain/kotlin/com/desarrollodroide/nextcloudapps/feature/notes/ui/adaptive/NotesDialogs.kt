package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.CategoryDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.NoteConflictSheet
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.notes.R

/** What [overlays] says that is open. */
@Composable
internal fun NotesDialogs(
    state: NotesUiState,
    viewModel: NotesViewModel,
    overlays: NotesOverlays,
    /** The note in the editor has been deleted: its pane has to go too. */
    onOpenNoteDeleted: () -> Unit
) {
    overlays.deletedNoteId?.let(viewModel::currentNote)?.let { note ->
        DeleteNoteDialog(
            note = note,
            onDismiss = { overlays.deletedNoteId = null },
            onConfirm = {
                // Read before deleting it, which closes the editor in the ViewModel. When another note is deleted from
                // the list, nothing has to move.
                val isOpen = state.editingNoteId == note.id
                viewModel.deleteNote(note.id)
                overlays.deletedNoteId = null
                if (isOpen) onOpenNoteDeleted()
            }
        )
    }
    if (overlays.isDraftCategoryOpen) {
        CategoryDialog(
            currentCategory = state.editCategory,
            existingCategories = state.categories,
            onCategorySelected = { category ->
                viewModel.updateEditCategory(category)
                overlays.isDraftCategoryOpen = false
            },
            onDismiss = { overlays.isDraftCategoryOpen = false }
        )
    }
    overlays.categorizedNoteId?.let(viewModel::currentNote)?.let { note ->
        CategoryDialog(
            currentCategory = note.category,
            existingCategories = state.categories,
            onCategorySelected = { category ->
                viewModel.setCategory(note, category)
                overlays.categorizedNoteId = null
            },
            onDismiss = { overlays.categorizedNoteId = null }
        )
    }
    // The tray closes once every conflict has been resolved.
    LaunchedEffect(state.conflictCount) {
        if (state.conflictCount == 0) overlays.areConflictsOpen = false
    }
    if (overlays.areConflictsOpen && state.conflicts.isNotEmpty()) {
        NoteConflictSheet(
            conflicts = state.conflicts,
            onResolve = viewModel::resolveConflict,
            resolvingId = state.resolvingConflictId,
            resolveError = state.resolveConflictError?.asString(),
            onDismiss = { overlays.areConflictsOpen = false }
        )
    }
}

@Composable
private fun DeleteNoteDialog(note: Note, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    ConfirmDeleteDialog(
        title = stringResource(R.string.notes_delete_note_question),
        // Not "permanently": Nextcloud sends the note to the Files trash, and from there it can be recovered.
        text = stringResource(
            R.string.notes_will_be_moved_to_the_servers_trash,
            note.title.ifBlank { stringResource(R.string.notes_untitled) }
        ),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        textMaxLines = 3
    )
}
