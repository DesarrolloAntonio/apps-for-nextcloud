package com.desarrollodroide.nextcloudapps.feature.notes.ui.models

import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.says

data class NotesUiState(
    val notes: List<Note> = emptyList(),
    val allNotes: List<Note> = emptyList(),
    val categories: List<String> = emptyList(),
    val selectedNote: Note? = null,
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    /** True only during a pull-to-refresh, so the pull spinner is reliably
     *  driven by the VM (separate from [isLoading], which shows the full-screen
     *  loader on the initial/empty load). */
    val isRefreshing: Boolean = false,
    val error: UiText? = null,
    val showFavoritesOnly: Boolean = false,
    val sortBy: NoteSortBy = NoteSortBy.LAST_MODIFIED,
    val viewMode: NoteViewMode = NoteViewMode.LIST,
    val isEditing: Boolean = false,
    /**
     * Id of the note the editor is editing, or null if it is a new note.
     *
     * It is kept apart from [selectedNote], which is the row highlighted in the list: tapping a category in the
     * sidebar or the favorites filter clears that one while the editor is still open. Deduced from it, saving would
     * create a NEW note and leave the original with the old content.
     */
    val editingNoteId: Int? = null,
    /**
     * Another one for each note that is opened. The id does not tell them apart: it changes when the note is
     * uploaded.
     */
    val editorSession: Int = 0,
    /** Goes up when the text of the editor is set from outside, and not by typing: then the field has to take it. */
    val editorTextVersion: Int = 0,
    val editTitle: String = "",
    val editContent: String = "",
    val editCategory: String = "",
    val showDeleteDialog: Boolean = false,
    val snackbarMessage: UiText? = null,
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
     * The ViewModel holds it and not the sheet because the sheet **cannot know when it ends**: it only sees the list
     * of conflicts, and a resolution that fails does not change it. "Resolving…" would keep spinning forever.
     */
    val resolvingConflictId: Int? = null,
    /**
     * Why the last resolution failed, to draw it **inside the tray**.
     *
     * `snackbarMessage` does not work here: the tray is a `ModalBottomSheet` and the snackbar appears below it.
     */
    val resolveConflictError: UiText? = null,
    // Phone list style (Compact chips vs Sidebar categories); ignored on tablet.
    val listStyle: NotesListStyle = NotesListStyle.COMPACT
) {
    /** There is nothing to show because the server does not have the app. Nor is anything being written. */
    val isAppMissing: Boolean
        get() = allNotes.isEmpty() && !isEditing && error.says(UiMessage.APP_NOT_ON_SERVER)
}

enum class NoteSortBy {
    LAST_MODIFIED,
    TITLE_ASC,
    TITLE_DESC
}

enum class NoteViewMode {
    GRID,
    LIST
}
