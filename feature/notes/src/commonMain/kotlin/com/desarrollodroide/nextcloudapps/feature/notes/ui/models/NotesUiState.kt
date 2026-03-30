package com.desarrollodroide.nextcloudapps.feature.notes.ui.models

import com.desarrollodroide.nextcloudapps.model.notes.Note

data class NotesUiState(
    val notes: List<Note> = emptyList(),
    val allNotes: List<Note> = emptyList(),
    val categories: List<String> = emptyList(),
    val selectedNote: Note? = null,
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val showFavoritesOnly: Boolean = false,
    val sortBy: NoteSortBy = NoteSortBy.LAST_MODIFIED,
    val viewMode: NoteViewMode = NoteViewMode.LIST,
    val isEditing: Boolean = false,
    val editTitle: String = "",
    val editContent: String = "",
    val editCategory: String = "",
    val showDeleteDialog: Boolean = false,
    val showCategoryDialog: Boolean = false,
    val snackbarMessage: String? = null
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
