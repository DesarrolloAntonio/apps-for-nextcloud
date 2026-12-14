package com.desarrollodroide.nextcloudapps.feature.notes.ui.models

import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict

data class NotesUiState(
    val notes: List<Note> = emptyList(),
    val allNotes: List<Note> = emptyList(),
    val categories: List<String> = emptyList(),
    val selectedNote: Note? = null,
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    /**
     * The note that is currently open is being saved.
     *
     * Separate from [isLoading] on purpose: that one also turns on when the list reloads in the
     * background, so using it in the editor would show "Saving…" when nothing is being saved. And
     * saving can really take a while: the server locks the file and waits of 20-30 s have been seen.
     */
    val isSavingNote: Boolean = false,
    /** True only during a pull-to-refresh, so the pull spinner is reliably
     *  driven by the VM (separate from [isLoading], which shows the full-screen
     *  loader on the initial/empty load). */
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val showFavoritesOnly: Boolean = false,
    val sortBy: NoteSortBy = NoteSortBy.LAST_MODIFIED,
    val viewMode: NoteViewMode = NoteViewMode.LIST,
    val isEditing: Boolean = false,
    /**
     * Id of the note the editor is editing, or null if it is a new note.
     *
     * This used to be deduced from [selectedNote], which also serves as "which row is highlighted
     * in the list". Anything that cleared the selection (tapping a category in the sidebar, the
     * favorites filter) left `isEditing` and the editor buffer intact but `selectedNote` null, and
     * saving created a NEW note while the original kept the old content. In the tablet 3-pane
     * layout the sidebar is visible AT THE SAME TIME as the editor, so it was a normal click, not
     * a rare case.
     *
     * Separating the two things makes saving correct wherever the selection clearing comes from.
     */
    val editingNoteId: Int? = null,
    val editTitle: String = "",
    val editContent: String = "",
    val editCategory: String = "",
    val showDeleteDialog: Boolean = false,
    val showCategoryDialog: Boolean = false,
    val snackbarMessage: String? = null,
    // Offline-first: notes queued for sync, and notes parked in a deferred 412 conflict.
    val pendingSyncCount: Int = 0,
    /** Which ones they are: the row of each one carries the "Pending" mark, like Deck boards. */
    val pendingNoteIds: Set<Int> = emptySet(),
    val conflictCount: Int = 0,
    /** With both versions of each note: without them the tray is chosen blind. */
    val conflicts: List<NoteConflict> = emptyList(),
    /**
     * Which note is being resolved right now in the conflicts tray, or `null`.
     *
     * The ViewModel holds it and not the sheet because the sheet **cannot know when it ends**: it
     * only sees the list of conflicts, and a resolution that fails does not change it. With the
     * state in the sheet, "Resolving…" kept spinning **forever** as soon as the resolution failed,
     * as seen with a note shared read-only, where none of the three options can work.
     */
    val resolvingConflictId: Int? = null,
    /**
     * Why the last resolution failed, to draw it **inside the tray**.
     *
     * `snackbarMessage` does not work here: the tray is a `ModalBottomSheet` and the snackbar
     * appears below it, so the user saw the three buttons fail without a single explanation.
     */
    val resolveConflictError: String? = null,
    // Phone list style (Compact chips vs Sidebar categories); ignored on tablet.
    val listStyle: NotesListStyle = NotesListStyle.COMPACT
)

enum class NoteSortBy {
    LAST_MODIFIED,
    TITLE_ASC,
    TITLE_DESC
}

enum class NoteViewMode {
    GRID,
    LIST
}
