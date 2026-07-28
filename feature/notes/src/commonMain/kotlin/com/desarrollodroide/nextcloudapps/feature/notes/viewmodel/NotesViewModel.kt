package com.desarrollodroide.nextcloudapps.feature.notes.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ResolveNoteConflictUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.SyncNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteSortBy
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteViewMode
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NotesViewModel(
    private val getNotesUseCase: GetNotesUseCase,
    private val manageNotesUseCase: ManageNotesUseCase,
    private val syncNotesUseCase: SyncNotesUseCase,
    private val resolveNoteConflictUseCase: ResolveNoteConflictUseCase,
    private val sessionUseCase: SessionUseCase,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val logger = Logger.withTag("NotesViewModel")

    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    private var loadNotesJob: Job? = null
    private var observeJob: Job? = null

    init {
        observeListStyle()
        loadCurrentAccount()
    }

    /** Reflect the persisted phone list style (Compact/Sidebar) into the UI state. */
    private fun observeListStyle() {
        viewModelScope.launch {
            settingsRepository.getNotesListStyle().collect { style ->
                _uiState.update { it.copy(listStyle = style) }
            }
        }
    }

    /** Persist the phone list style; the observer above updates the UI state. */
    fun setNotesListStyle(style: NotesListStyle) {
        viewModelScope.launch { settingsRepository.setNotesListStyle(style) }
    }

    private fun loadCurrentAccount() {
        // Set loading immediately so the UI shows a spinner instead of the empty
        // state while Room emits its first (possibly empty) snapshot and the
        // network sync hasn't started yet.
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let { account ->
                // 1. Start observing Room (SOT) - reactive updates
                observeNotesFromRoom(account)
                // 2. Observe offline-first sync state (pending + conflicts)
                observeSyncCounts(account)
                // 3. Sync from network in background
                syncFromNetwork()
            } ?: run {
                _uiState.update { it.copy(isLoading = false, error = "No active session found") }
            }
        }
    }

    private fun observeNotesFromRoom(account: NextcloudAccount) {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            getNotesUseCase.observeNotes(account).collect { cachedNotes ->
                logger.d { "Room emitted ${cachedNotes.size} notes" }
                val categories = cachedNotes.map { it.category }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                _uiState.update {
                    it.copy(
                        allNotes = cachedNotes,
                        categories = categories
                    )
                }
                applyFilters()
            }
        }
    }

    private fun observeSyncCounts(account: NextcloudAccount) {
        viewModelScope.launch {
            syncNotesUseCase.observePendingSyncCount(account).collect { count ->
                _uiState.update { it.copy(pendingSyncCount = count) }
            }
        }
        viewModelScope.launch {
            resolveNoteConflictUseCase.observeConflicts(account).collect { conflicts ->
                _uiState.update { it.copy(conflicts = conflicts, conflictCount = conflicts.size) }
            }
        }
    }

    /**
     * Resolve a deferred 412 conflict on a note (offline-first F2). The conflict-resolution UI is
     * still pending, but the capability is wired so a tray can call this with the user's choice.
     */
    fun resolveConflict(noteId: Int, resolution: NoteConflictResolution) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            resolveNoteConflictUseCase(account, noteId, resolution)
                .onFailure { error ->
                    logger.e(error) { "Failed to resolve conflict for note $noteId" }
                    _uiState.update {
                        it.copy(snackbarMessage = error.message ?: "Failed to resolve conflict")
                    }
                }
            // Room observer + conflict flow reflect the resolved state automatically.
        }
    }

    fun loadNotes() {
        syncFromNetwork(isRefresh = false)
    }

    /** Pull-to-refresh entry point: drives [NotesUiState.isRefreshing] instead of
     *  [NotesUiState.isLoading], so the pull spinner (not the full-screen loader) shows. */
    fun refresh() {
        syncFromNetwork(isRefresh = true)
    }

    private fun syncFromNetwork(isRefresh: Boolean = false) {
        val account = currentAccount ?: return
        loadNotesJob?.cancel()
        loadNotesJob = viewModelScope.launch {
            _uiState.update {
                if (isRefresh) it.copy(isRefreshing = true, error = null)
                else it.copy(isLoading = true, error = null)
            }

            // Offline-first: drain any queued create/update/delete first so the server has our
            // local changes before we read back the merged state.
            syncNotesUseCase.push(account)

            getNotesUseCase(account = account).onSuccess {
                // Room observer will pick up the cached data automatically
                _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
            }.onFailure { error ->
                val hasCachedData = _uiState.value.allNotes.isNotEmpty()
                if (hasCachedData) {
                    logger.d { "Network failed, showing cached notes" }
                } else {
                    logger.e(error) { "Failed to load notes" }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (hasCachedData) null
                            else (error.message ?: "Failed to load notes")
                    )
                }
            }
        }
    }

    private fun applyFilters() {
        val state = _uiState.value
        var filtered = state.allNotes

        // selectedCategory: null = all notes, "" = uncategorized (notes with no
        // category), any other value = that exact category.
        when (state.selectedCategory) {
            null -> { /* all notes */ }
            "" -> filtered = filtered.filter { it.category.isBlank() }
            else -> filtered = filtered.filter { it.category == state.selectedCategory }
        }
        if (state.showFavoritesOnly) {
            filtered = filtered.filter { it.favorite }
        }
        if (state.searchQuery.isNotBlank()) {
            val query = state.searchQuery.lowercase()
            filtered = filtered.filter { note ->
                note.title.lowercase().contains(query) ||
                    note.content.lowercase().contains(query) ||
                    note.category.lowercase().contains(query)
            }
        }

        val sorted = when (state.sortBy) {
            NoteSortBy.LAST_MODIFIED -> filtered.sortedByDescending { it.modified }
            NoteSortBy.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            NoteSortBy.TITLE_DESC -> filtered.sortedByDescending { it.title.lowercase() }
        }
        _uiState.update { it.copy(notes = sorted) }
    }

    fun updateSortBy(sortBy: NoteSortBy) {
        _uiState.update { it.copy(sortBy = sortBy) }
        applyFilters()
    }

    fun updateViewMode(viewMode: NoteViewMode) {
        _uiState.update { it.copy(viewMode = viewMode) }
    }

    fun selectNote(note: Note?) {
        _uiState.update { it.copy(selectedNote = note) }
    }

    fun selectCategory(category: String?) {
        _uiState.update {
            it.copy(
                selectedCategory = category,
                showFavoritesOnly = false,
                selectedNote = null
            )
        }
        applyFilters()
    }

    fun toggleFavoritesFilter() {
        _uiState.update {
            it.copy(
                showFavoritesOnly = !it.showFavoritesOnly,
                selectedCategory = null,
                selectedNote = null
            )
        }
        applyFilters()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        applyFilters()
    }

    fun startEditing(note: Note) {
        _uiState.update {
            it.copy(
                isEditing = true,
                selectedNote = note,
                // COMMON-6: la identidad de lo que se edita se fija AQUÍ y no vuelve a deducirse
                // de selectedNote, que cambia con la selección de la lista.
                editingNoteId = note.id,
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
                editingNoteId = null,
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
                editingNoteId = null,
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

            // COMMON-6: se ramifica por editingNoteId, NO por selectedNote.
            val editingId = state.editingNoteId
            val result = if (editingId != null) {
                manageNotesUseCase.updateNote(
                    account = account,
                    noteId = editingId,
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
                        editingNoteId = null,
                        editTitle = "",
                        editContent = "",
                        editCategory = "",
                        isLoading = false,
                        snackbarMessage = if (editingId != null) {
                            "Note updated"
                        } else {
                            "Note created"
                        }
                    )
                }
                // Room observer will pick up the change automatically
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
                    // Optimistic soft-delete: observeVisibleNotes already hides PENDING_DELETE rows,
                    // so the Room observer drops it from the list — no manual list surgery, and no
                    // need to cancel the sync (anti-clobber protects non-SYNCED rows from the pull).
                    _uiState.update {
                        it.copy(
                            selectedNote = null,
                            isEditing = false,
                            isLoading = false,
                            snackbarMessage = "Note deleted"
                        )
                    }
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
                    // Room observer will pick up the change automatically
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
