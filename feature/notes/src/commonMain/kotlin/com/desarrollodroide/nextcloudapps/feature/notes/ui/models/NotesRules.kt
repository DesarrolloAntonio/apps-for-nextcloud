package com.desarrollodroide.nextcloudapps.feature.notes.ui.models

import com.desarrollodroide.nextcloudapps.model.notes.Note

/** Why there are no notes in the list. */
enum class EmptyNotesReason {
    NO_NOTES,
    NO_SEARCH_RESULTS,
    NO_CATEGORY_NOTES,
    NO_FAVORITES
}

val NotesUiState.emptyReason: EmptyNotesReason
    get() = when {
        searchQuery.isNotBlank() -> EmptyNotesReason.NO_SEARCH_RESULTS
        showFavoritesOnly -> EmptyNotesReason.NO_FAVORITES
        selectedCategory != null -> EmptyNotesReason.NO_CATEGORY_NOTES
        else -> EmptyNotesReason.NO_NOTES
    }

/** Whether the list is showing [category]: null is all the notes and an empty name, the ones without a category. */
fun NotesUiState.isShowing(category: String?): Boolean = !showFavoritesOnly && selectedCategory == category

/**
 * The note in the editor, or null if it is a new one.
 *
 * It is found by [NotesUiState.editingNoteId] and not with [NotesUiState.selectedNote], which is the row highlighted in
 * the list: tapping a category or the favorites filter clears it, and the editor of an existing note would turn into
 * the one of a new note, without its star and trash buttons.
 */
val NotesUiState.editedNote: Note?
    get() = editingNoteId?.let { id -> allNotes.firstOrNull { it.id == id } }

/**
 * Nextcloud Notes takes the title from the first line, so a note with only a body can be saved. It is only blocked when
 * there is NOTHING to save, which the server rejects ("Note must have a title or content").
 */
val NotesUiState.isDraftBlank: Boolean
    get() = editTitle.isBlank() && editContent.isBlank()
