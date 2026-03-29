package com.desarrollodroide.nextcloudapps.feature.notes.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NotesViewModel(
    private val getNotesUseCase: GetNotesUseCase,
    private val manageNotesUseCase: ManageNotesUseCase,
    private val sessionUseCase: SessionUseCase
) : ViewModel() {

    private val logger = Logger.withTag("NotesViewModel")

    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    private var loadNotesJob: Job? = null

    init {
        loadCurrentAccount()
    }

    private fun loadCurrentAccount() {
        viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let { account ->
                // Show cached data immediately (Room as SOT)
                loadCachedData(account)
                // Then sync from network in background
                loadNotes()
            } ?: run {
                _uiState.update { it.copy(error = "No active session found") }
            }
        }
    }

    private suspend fun loadCachedData(account: NextcloudAccount) {
        try {
            val cachedNotes = getNotesUseCase.observeNotes(account)
                .firstOrNull() ?: emptyList()

            if (cachedNotes.isNotEmpty()) {
                logger.d { "Loaded ${cachedNotes.size} cached notes" }
                val categories = cachedNotes.map { it.category }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                _uiState.update {
                    it.copy(
                        notes = cachedNotes,
                        categories = categories
                    )
                }
            }
        } catch (e: Exception) {
            logger.w(e) { "Failed to load cached data" }
        }
    }

    fun loadNotes() {
        val account = currentAccount ?: return
        loadNotesJob?.cancel()
        loadNotesJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            getNotesUseCase(
                account = account,
                category = _uiState.value.selectedCategory,
                searchQuery = _uiState.value.searchQuery.ifBlank { null }
            ).onSuccess { notes ->
                val filtered = if (_uiState.value.showFavoritesOnly) {
                    notes.filter { it.favorite }
                } else {
                    notes
                }
                val sorted = filtered.sortedByDescending { it.modified }
                val categories = notes.map { it.category }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()

                _uiState.update {
                    it.copy(
                        notes = sorted,
                        categories = categories,
                        isLoading = false,
                        error = null
                    )
                }
            }.onFailure { error ->
                // Graceful degradation: if cached data exists, show it silently
                val hasCachedData = _uiState.value.notes.isNotEmpty()
                if (hasCachedData) {
                    logger.d { "Network failed, showing cached notes" }
                } else {
                    logger.e(error) { "Failed to load notes" }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = if (hasCachedData) null else (error.message ?: "Failed to load notes")
                    )
                }
            }
        }
    }

    fun selectNote(note: Note?) {
        _uiState.update { it.copy(selectedNote = note) }
    }

    fun selectCategory(category: String?) {
        _uiState.update {
            it.copy(
                selectedCategory = category,
                selectedNote = null
            )
        }
        loadNotes()
    }

    fun toggleFavoritesFilter() {
        _uiState.update {
            it.copy(
                showFavoritesOnly = !it.showFavoritesOnly,
                selectedNote = null
            )
        }
        loadNotes()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        loadNotes()
    }

    fun startEditing(note: Note) {
        _uiState.update {
            it.copy(
                isEditing = true,
                selectedNote = note,
                editTitle = note.title,
                editContent = note.content,
                editCategory = note.category
            )
        }
    }

    fun startNewNote() {
        _uiState.update {
            it.copy(
                isEditing = true,
                selectedNote = null,
                editTitle = "",
                editContent = "",
                editCategory = it.selectedCategory ?: ""
            )
        }
    }

    fun updateEditTitle(title: String) {
        _uiState.update { it.copy(editTitle = title) }
    }

    fun updateEditContent(content: String) {
        _uiState.update { it.copy(editContent = content) }
    }

    fun updateEditCategory(category: String) {
        _uiState.update { it.copy(editCategory = category) }
    }

    fun cancelEditing() {
        _uiState.update {
            it.copy(
                isEditing = false,
                editTitle = "",
                editContent = "",
                editCategory = ""
            )
        }
    }

    fun saveNote() {
        val account = currentAccount ?: return
        val state = _uiState.value

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val result = if (state.selectedNote != null) {
                manageNotesUseCase.updateNote(
                    account = account,
                    noteId = state.selectedNote.id,
                    title = state.editTitle,
                    content = state.editContent,
                    category = state.editCategory
                )
            } else {
                manageNotesUseCase.createNote(
                    account = account,
                    title = state.editTitle,
                    content = state.editContent,
                    category = state.editCategory
                )
            }

            result.onSuccess { savedNote ->
                _uiState.update {
                    it.copy(
                        isEditing = false,
                        selectedNote = savedNote,
                        editTitle = "",
                        editContent = "",
                        editCategory = "",
                        snackbarMessage = if (state.selectedNote != null) {
                            "Note updated"
                        } else {
                            "Note created"
                        }
                    )
                }
                loadNotes()
            }.onFailure { error ->
                logger.e(error) { "Failed to save note" }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        snackbarMessage = error.message ?: "Failed to save note"
                    )
                }
            }
        }
    }

    fun deleteNote(noteId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, showDeleteDialog = false) }
            manageNotesUseCase.deleteNote(account, noteId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            selectedNote = null,
                            isEditing = false,
                            snackbarMessage = "Note deleted"
                        )
                    }
                    loadNotes()
                }
                .onFailure { error ->
                    logger.e(error) { "Failed to delete note" }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            snackbarMessage = error.message ?: "Failed to delete note"
                        )
                    }
                }
        }
    }

    fun toggleFavorite(note: Note) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageNotesUseCase.toggleFavorite(account, note)
                .onSuccess { updatedNote ->
                    if (_uiState.value.selectedNote?.id == note.id) {
                        _uiState.update { it.copy(selectedNote = updatedNote) }
                    }
                    loadNotes()
                }
                .onFailure { error ->
                    logger.e(error) { "Failed to toggle favorite" }
                    _uiState.update {
                        it.copy(snackbarMessage = error.message ?: "Failed to update note")
                    }
                }
        }
    }

    fun showDeleteDialog(show: Boolean) {
        _uiState.update { it.copy(showDeleteDialog = show) }
    }

    fun showCategoryDialog(show: Boolean) {
        _uiState.update { it.copy(showCategoryDialog = show) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
