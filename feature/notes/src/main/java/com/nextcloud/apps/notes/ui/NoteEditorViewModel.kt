package com.desarrollodroide.nextcloudapps.notes.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.NotesRepository
import com.desarrollodroide.nextcloudapps.model.core.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteCategory
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class NoteEditorUiState(
    val noteId: Long? = null,
    val content: String = "",
    val title: String = "",
    val category: String? = null,
    val isFavorite: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val isEditMode: Boolean = false,
    val hasChanges: Boolean = false,
    val lastSaved: Long? = null,
    val availableCategories: List<NoteCategory> = emptyList(),
    val wordCount: Int = 0,
    val characterCount: Int = 0,
    val isReadOnly: Boolean = false,
    val saveSuccess: Boolean = false,
    val showCategoryDialog: Boolean = false,
    val autoSaveEnabled: Boolean = true
)

@OptIn(FlowPreview::class)
class NoteEditorViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: NotesRepository,
    private val account: NextcloudAccount
) : ViewModel() {
    
    private val noteId: Long? = savedStateHandle.get<Long>("noteId")
    
    private val _uiState = MutableStateFlow(NoteEditorUiState())
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()
    
    private val _content = MutableStateFlow("")
    private val originalContent = MutableStateFlow("")
    
    init {
        loadCategories()
        noteId?.let { loadNote(it) }
        
        // Auto-save setup
        _content
            .debounce(2000) // Wait 2 seconds after user stops typing
            .filter { it != originalContent.value }
            .filter { _uiState.value.autoSaveEnabled && _uiState.value.isEditMode }
            .onEach { autoSave() }
            .launchIn(viewModelScope)
        
        // Update word and character count
        _content
            .onEach { content ->
                val words = content.split("\\s+".toRegex()).filter { it.isNotEmpty() }.size
                val characters = content.length
                _uiState.update { 
                    it.copy(
                        wordCount = words,
                        characterCount = characters,
                        hasChanges = content != originalContent.value
                    )
                }
            }
            .launchIn(viewModelScope)
    }
    
    private fun loadNote(id: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isEditMode = true) }
            
            repository.getNote(account, id).fold(
                onSuccess = { note ->
                    val title = extractTitleFromContent(note.content)
                    _content.value = note.content
                    originalContent.value = note.content
                    
                    _uiState.update { state ->
                        state.copy(
                            noteId = note.id,
                            content = note.content,
                            title = title,
                            category = note.category,
                            isFavorite = note.favorite,
                            isReadOnly = note.readonly,
                            isLoading = false,
                            lastSaved = note.modified
                        )
                    }
                },
                onFailure = { exception ->
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            error = exception.message
                        )
                    }
                }
            )
        }
    }
    
    private fun loadCategories() {
        viewModelScope.launch {
            repository.observeCategories(account).collect { categories ->
                _uiState.update { it.copy(availableCategories = categories) }
            }
        }
    }
    
    fun updateContent(content: String) {
        _content.value = content
        val title = extractTitleFromContent(content)
        _uiState.update { it.copy(content = content, title = title) }
    }
    
    fun setCategory(category: String?) {
        _uiState.update { it.copy(category = category, hasChanges = true) }
    }
    
    fun toggleFavorite() {
        _uiState.update { it.copy(isFavorite = !it.isFavorite, hasChanges = true) }
    }
    
    fun toggleAutoSave() {
        _uiState.update { it.copy(autoSaveEnabled = !it.autoSaveEnabled) }
    }
    
    fun showCategoryDialog(show: Boolean) {
        _uiState.update { it.copy(showCategoryDialog = show) }
    }
    
    private fun autoSave() {
        if (_uiState.value.isEditMode && _uiState.value.noteId != null) {
            saveNote(showSuccess = false)
        }
    }
    
    fun saveNote(showSuccess: Boolean = true) {
        val state = _uiState.value
        
        if (state.content.isBlank()) {
            _uiState.update { it.copy(error = "Note content cannot be empty") }
            return
        }
        
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            
            val result = if (state.isEditMode && state.noteId != null) {
                repository.updateNote(
                    account = account,
                    noteId = state.noteId,
                    content = state.content,
                    category = state.category,
                    favorite = state.isFavorite
                )
            } else {
                repository.createNote(
                    account = account,
                    content = state.content,
                    category = state.category,
                    favorite = state.isFavorite
                )
            }
            
            result.fold(
                onSuccess = { note ->
                    originalContent.value = note.content
                    _uiState.update { 
                        it.copy(
                            noteId = note.id,
                            isSaving = false,
                            hasChanges = false,
                            lastSaved = note.modified,
                            isEditMode = true,
                            saveSuccess = showSuccess
                        )
                    