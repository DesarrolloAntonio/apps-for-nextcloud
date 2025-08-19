package com.desarrollodroide.nextcloudapps.bookmarks.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarkFolder
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarkTag
import com.desarrollodroide.nextcloudapps.model.core.NextcloudAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BookmarksUiState(
    val bookmarks: List<Bookmark> = emptyList(),
    val tags: List<BookmarkTag> = emptyList(),
    val folders: List<BookmarkFolder> = emptyList(),
    val selectedTags: Set<String> = emptySet(),
    val selectedFolder: Long? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val viewMode: ViewMode = ViewMode.GRID,
    val showArchived: Boolean = false,
    val sortBy: SortBy = SortBy.DATE_MODIFIED
)

enum class ViewMode {
    GRID, LIST
}

enum class SortBy {
    DATE_MODIFIED, TITLE, CLICK_COUNT
}

class BookmarksViewModel(
    private val repository: BookmarksRepository,
    private val account: NextcloudAccount
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(BookmarksUiState())
    val uiState: StateFlow<BookmarksUiState> = _uiState.asStateFlow()
    
    init {
        loadBookmarks()
        loadTags()
        loadFolders()
        observeBookmarks()
    }
    
    private fun observeBookmarks() {
        viewModelScope.launch {
            repository.observeBookmarks(
                account = account,
                tags = if (_uiState.value.selectedTags.isNotEmpty()) {
                    _uiState.value.selectedTags.toList()
                } else null,
                folder = _uiState.value.selectedFolder,
                archived = if (_uiState.value.showArchived) true else null
            ).collect { bookmarks ->
                _uiState.update { state ->
                    state.copy(
                        bookmarks = sortBookmarks(bookmarks, state.sortBy)
                    )
                }
            }
        }
    }
    
    fun loadBookmarks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            
            repository.getBookmarks(
                account = account,
                tags = if (_uiState.value.selectedTags.isNotEmpty()) {
                    _uiState.value.selectedTags.toList()
                } else null,
                folder = _uiState.value.selectedFolder,
                archived = if (_uiState.value.showArchived) true else null
            ).fold(
                onSuccess = { bookmarks ->
                    _uiState.update { state ->
                        state.copy(
                            bookmarks = sortBookmarks(bookmarks, state.sortBy),
                            isLoading = false,
                            isRefreshing = false
                        )
                    }
                },
                onFailure = { exception ->
                    _uiState.update { state ->
                        state.copy(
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
        loadBookmarks()
        loadTags()
        loadFolders()
    }
    
    private fun loadTags() {
        viewModelScope.launch {
            repository.getTags(account).fold(
                onSuccess = { tags ->
                    _uiState.update { it.copy(tags = tags) }
                },
                onFailure = { /* Handle silently */ }
            )
        }
    }
    
    private fun loadFolders() {
        viewModelScope.launch {
            repository.getFolders(account).fold(
                onSuccess = { folders ->
                    _uiState.update { it.copy(folders = folders) }
                },
                onFailure = { /* Handle silently */ }
            )
        }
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
        loadBookmarks()
    }
    
    fun selectFolder(folderId: Long?) {
        _uiState.update { it.copy(selectedFolder = folderId) }
        loadBookmarks()
    }
    
    fun search(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        
        if (query.isBlank()) {
            loadBookmarks()
            return
        }
        
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            repository.searchBookmarks(
                account = account,
                query = query
            ).fold(
                onSuccess = { bookmarks ->
                    _uiState.update { state ->
                        state.copy(
                            bookmarks = sortBookmarks(bookmarks, state.sortBy),
                            isLoading = false
                        )
                    }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = exception.message
                        )
                    }
                }
            )
        }
    }
    
    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            repository.deleteBookmark(account, bookmarkId).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            bookmarks = state.bookmarks.filter { it.id != bookmarkId }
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
    
    fun archiveBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            val bookmark = _uiState.value.bookmarks.find { it.id == bookmarkId } ?: return@launch
            
            repository.updateBookmark(
                account = account,
                bookmarkId = bookmarkId,
                request = com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest(
                    archived = !bookmark.archived
                )
            ).fold(
                onSuccess = { updatedBookmark ->
                    if (!_uiState.value.showArchived && updatedBookmark.archived) {
                        _uiState.update { state ->
                            state.copy(
                                bookmarks = state.bookmarks.filter { it.id != bookmarkId }
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                bookmarks = state.bookmarks.map {
                                    if (it.id == bookmarkId) updatedBookmark else it
                                }
                            )
                        }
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
    
    fun openBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            repository.clickBookmark(account, bookmarkId)
        }
    }
    
    fun toggleViewMode() {
        _uiState.update { state ->
            state.copy(
                viewMode = if (state.viewMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID
            )
        }
    }
    
    fun toggleShowArchived() {
        _uiState.update { state ->
            state.copy(showArchived = !state.showArchived)
        }
        loadBookmarks()
    }
    
    fun setSortBy(sortBy: SortBy) {
        _uiState.update { state ->
            state.copy(
                sortBy = sortBy,
                bookmarks = sortBookmarks(state.bookmarks, sortBy)
            )
        }
    }
    
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
    
    private fun sortBookmarks(bookmarks: List<Bookmark>, sortBy: SortBy): List<Bookmark> {
        return when (sortBy) {
            SortBy.DATE_MODIFIED -> bookmarks.sortedByDescending { it.lastModified }
            SortBy.TITLE -> bookmarks.sortedBy { it.title.lowercase() }
            SortBy.CLICK_COUNT -> bookmarks.sortedByDescending { it.clickCount }
        }
    }
}
