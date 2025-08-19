package com.desarrollodroide.nextcloudapps.bookmarks.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarkFolder
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarkTag
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.core.NextcloudAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

data class AddEditBookmarkUiState(
    val bookmarkId: Long? = null,
    val url: String = "",
    val title: String = "",
    val description: String = "",
    val selectedTags: Set<String> = emptySet(),
    val selectedFolders: Set<Long> = emptySet(),
    val availableTags: List<BookmarkTag> = emptyList(),
    val availableFolders: List<BookmarkFolder> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val isEditMode: Boolean = false,
    val autoFetchMetadata: Boolean = true,
    val saveSuccess: Boolean = false
)

class AddEditBookmarkViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: BookmarksRepository,
    private val account: NextcloudAccount
) : ViewModel() {
    
    private val bookmarkId: Long? = savedStateHandle.get<Long>("bookmarkId")
    
    private val _uiState = MutableStateFlow(AddEditBookmarkUiState())
    val uiState: StateFlow<AddEditBookmarkUiState> = _uiState.asStateFlow()
    
    init {
        loadTagsAndFolders()
        bookmarkId?.let { loadBookmark(it) }
    }
    
    private fun loadBookmark(id: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isEditMode = true) }
            
            repository.getBookmark(account, id).fold(
                onSuccess = { bookmark ->
                    _uiState.update { state ->
                        state.copy(
                            bookmarkId = bookmark.id,
                            url = bookmark.url,
                            title = bookmark.title,
                            description = bookmark.description ?: "",
                            selectedTags = bookmark.tags.toSet(),
                            selectedFolders = bookmark.folders.toSet(),
                            isLoading = false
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
    
    private fun loadTagsAndFolders() {
        viewModelScope.launch {
            repository.getTags(account).fold(
                onSuccess = { tags ->
                    _uiState.update { it.copy(availableTags = tags) }
                },
                onFailure = { /* Handle silently */ }
            )
            
            repository.getFolders(account).fold(
                onSuccess = { folders ->
                    _uiState.update { it.copy(availableFolders = folders) }
                },
                onFailure = { /* Handle silently */ }
            )
        }
    }
    
    fun updateUrl(url: String) {
        _uiState.update { it.copy(url = url) }
        
        // Auto-fetch metadata when URL is valid
        if (url.isValidUrl() && _uiState.value.autoFetchMetadata && !_uiState.value.isEditMode) {
            fetchMetadata(url)
        }
    }
    
    fun updateTitle(title: String) {
        _uiState.update { it.copy(title = title) }
    }
    
    fun updateDescription(description: String) {
        _uiState.update { it.copy(description = description) }
    }
    
    fun toggleTag(tag: String) {
        _uiState.update { state ->
            val newTags = if (tag in state.selectedTags) {
                state.selectedTags - tag
            } else {
                state.selectedTags + tag
            }
            state.copy(selectedTags = newTags)
        }
    }
    
    fun addNewTag(tag: String) {
        if (tag.isNotBlank()) {
            _uiState.update { state ->
                state.copy(selectedTags = state.selectedTags + tag.trim())
            }
        }
    }
    
    fun toggleFolder(folderId: Long) {
        _uiState.update { state ->
            val newFolders = if (folderId in state.selectedFolders) {
                state.selectedFolders - folderId
            } else {
                state.selectedFolders + folderId
            }
            state.copy(selectedFolders = newFolders)
        }
    }
    
    private fun fetchMetadata(url: String) {
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoading = true) }
                
                // Fetch the webpage
                val doc: Document = Jsoup.connect(url)
                    .userAgent("Mozilla/5.0")
                    .timeout(5000)
                    .get()
                
                // Extract title
                val title = doc.title() ?: 
                    doc.select("meta[property=og:title]").attr("content") ?: 
                    doc.select("meta[name=title]").attr("content") ?: ""
                
                // Extract description
                val description = doc.select("meta[name=description]").attr("content") ?: 
                    doc.select("meta[property=og:description]").attr("content") ?: ""
                
                _uiState.update { state ->
                    state.copy(
                        title = if (state.title.isEmpty()) title else state.title,
                        description = if (state.description.isEmpty()) description else state.description,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                // Silently fail, user can manually enter title/description
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }
    
    fun saveBookmark() {
        val state = _uiState.value
        
        // Validation
        if (!state.url.isValidUrl()) {
            _uiState.update { it.copy(error = "Please enter a valid URL") }
            return
        }
        
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            
            val result = if (state.isEditMode && state.bookmarkId != null) {
                // Update existing bookmark
                repository.updateBookmark(
                    account = account,
                    bookmarkId = state.bookmarkId,
                    request = UpdateBookmarkRequest(
                        url = state.url,
                        title = state.title.ifEmpty { state.url },
                        description = state.description.ifEmpty { null },
                        tags = state.selectedTags.toList(),
                        folders = state.selectedFolders.toList()
                    )
                )
            } else {
                // Create new bookmark
                repository.createBookmark(
                    account = account,
                    url = state.url,
                    title = state.title.ifEmpty { state.url },
                    description = state.description.ifEmpty { null },
                    tags = state.selectedTags.toList(),
                    folders = state.selectedFolders.toList()
                )
            }
            
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, saveSuccess = true) }
                },
                onFailure = { exception ->
                    _uiState.update { it.copy(
                        isSaving = false,
                        error = exception.message ?: "Failed to save bookmark"
                    )}
                }
            )
        }
    }
    
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}

private fun String.isValidUrl(): Boolean {
    return try {
        val url = java.net.URL(this)
        url.protocol in listOf("http", "https")
    } catch (e: Exception) {
        false
    }
}
