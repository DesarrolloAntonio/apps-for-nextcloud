package com.desarrollodroide.nextcloudapps.notes.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.NotesRepository
import com.desarrollodroide.nextcloudapps.model.core.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class NotesUiState(
    val notes: List<NoteWithMetadata> = emptyList(),
    val categories: List<NoteCategory> = emptyList(),
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val showOnlyFavorites: Boolean = false,
    val viewMode: NotesViewMode = NotesViewMode.LIST,
    val sortBy: NotesSortBy = NotesSortBy.MODIFIED
)

class NotesViewModel(
    private val repository: NotesRepository,
    private val account: NextcloudAccount
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()
    
    private val _searchQuery = MutableStateFlow("")
    
    init {
        loadNotes()
        observeNotes()
        observeCategories()
        setupSearch()
    }
    
    private fun setupSearch() {
        _searchQuery
            .debounce(300)
            .distinctUntilChanged()
            .onEach { query ->
                _uiState.update { it.copy(searchQuery = query) }
                filterNotes()
            }
            .launchIn(viewModelScope)
    }
    
    private fun observeNotes() {
        viewModelScope.launch {
            repository.observeNotes(
                account = account,
                category = _uiState.value.selectedCategory,
                favorite = if (_uiState.value.showOnlyFavorites) true else null
            ).collect { notes ->
                val notesWithMetadata = notes.map { note ->
                    createNoteWithMetadata(note)
                }
                _uiState.update { state ->
                    state.copy(
                        notes = sortNotes(notesWithMetadata, state.sortBy)
                    )
                }
            }
        }
    }
    
    private fun observeCategories() {
        viewModelScope.launch {
            repository.observeCategories(account).collect { categories ->
                _uiState.update { it.copy(categories = categories) }
            }
        }
    }
    
    fun loadNotes() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            
            repository.getNotes(
                account = account,
                category = _uiState.value.selectedCategory,
                favorite = if (_uiState.value.showOnlyFavorites) true else null
            ).fold(
                onSuccess = { notes ->
                    val notesWithMetadata = notes.map { note ->
                        createNoteWithMetadata(note)
                    }
                    _uiState.update { state ->
                        state.copy(
                            notes = sortNotes(notesWithMetadata, state.sortBy),
                            isLoading = false,
                            isRefreshing = false
                        )
                    }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = exception.message
                        )
                    }
                }
            )
        }
    }
    
    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true) }
        loadNotes()
    }
    
    fun selectCategory(category: String?) {
        _uiState.update { it.copy(selectedCategory = category) }
        loadNotes()
    }
    
    fun toggleFavorites() {
        _uiState.update { it.copy(showOnlyFavorites = !it.showOnlyFavorites) }
        loadNotes()
    }
    
    fun search(query: String) {
        _searchQuery.value = query
    }
    
    private fun filterNotes() {
        val query = _uiState.value.searchQuery.lowercase()
        if (query.isEmpty()) {
            loadNotes()
            return
        }
        
        viewModelScope.launch {
            val filteredNotes = _uiState.value.notes.filter { noteWithMeta ->
                val note = noteWithMeta.note
                note.title.lowercase().contains(query) ||
                note.content.lowercase().contains(query) ||
                note.category?.lowercase()?.contains(query) == true
            }
            
            _uiState.update { state ->
                state.copy(notes = sortNotes(filteredNotes, state.sortBy))
            }
        }
    }
    
    fun deleteNote(noteId: Long) {
        viewModelScope.launch {
            repository.deleteNote(account, noteId).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            notes = state.notes.filter { it.note.id != noteId }
                        )
                    }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = exception.message)
                    }
                }
            )
        }
    }
    
    fun toggleFavorite(noteId: Long) {
        viewModelScope.launch {
            val note = _uiState.value.notes.find { it.note.id == noteId }?.note ?: return@launch
            
            repository.favoriteNote(
                account = account,
                noteId = noteId,
                favorite = !note.favorite
            ).fold(
                onSuccess = { updatedNote ->
                    _uiState.update { state ->
                        state.copy(
                            notes = state.notes.map { noteWithMeta ->
                                if (noteWithMeta.note.id == noteId) {
                                    noteWithMeta.copy(note = updatedNote)
                                } else {
                                    noteWithMeta
                                }
                            }
                        )
                    }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = exception.message)
                    }
                }
            )
        }
    }
    
    fun setViewMode(viewMode: NotesViewMode) {
        _uiState.update { it.copy(viewMode = viewMode) }
    }
    
    fun setSortBy(sortBy: NotesSortBy) {
        _uiState.update { state ->
            state.copy(
                sortBy = sortBy,
                notes = sortNotes(state.notes, sortBy)
            )
        }
    }
    
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
    
    private fun createNoteWithMetadata(note: Note): NoteWithMetadata {
        val wordCount = note.content.split("\\s+".toRegex()).size
        val characterCount = note.content.length
        val readingTime = (wordCount / 200).coerceAtLeast(1) // Assuming 200 words per minute
        
        val hasTodos = note.content.contains("- [ ]") || note.content.contains("- [x]")
        val todoCount = "- \\[ \\]".toRegex().findAll(note.content).count()
        val completedTodoCount = "- \\[x\\]".toRegex().findAll(note.content).count()
        val hasImages = note.content.contains("![") || note.content.contains("<img")
        
        return NoteWithMetadata(
            note = note,
            wordCount = wordCount,
            characterCount = characterCount,
            readingTime = readingTime,
            hasImages = hasImages,
            hasTodos = hasTodos,
            todoCount = todoCount,
            completedTodoCount = completedTodoCount
        )
    }
    
    private fun sortNotes(notes: List<NoteWithMetadata>, sortBy: NotesSortBy): List<NoteWithMetadata> {
        return when (sortBy) {
            NotesSortBy.MODIFIED -> notes.sortedByDescending { it.note.modified }
            NotesSortBy.TITLE -> notes.sortedBy { it.note.title.lowercase() }
            NotesSortBy.CATEGORY -> notes.sortedBy { it.note.category?.lowercase() ?: "" }
            NotesSortBy.FAVORITE -> notes.sortedByDescending { it.note.favorite }
        }
    }
}
