package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.*
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BookmarksViewModel(
    private val getBookmarksUseCase: GetBookmarksUseCase,
    private val manageBookmarksUseCase: ManageBookmarksUseCase,
    private val manageFoldersUseCase: ManageFoldersUseCase,
    private val manageTagsUseCase: ManageTagsUseCase,
    private val sessionUseCase: SessionUseCase
) : ViewModel() {

    private val logger = Logger.withTag("BookmarksViewModel")

    private val _uiState = MutableStateFlow(BookmarksUiState())
    val uiState: StateFlow<BookmarksUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    
    init {
        loadCurrentAccount()
    }
    
    private fun loadCurrentAccount() {
        viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let {
                loadBookmarks()
                loadFolders()
                loadTags()
            } ?: run {
                _uiState.update { it.copy(error = "No active session found") }
            }
        }
    }
    
    fun loadBookmarks() {
        val account = currentAccount ?: return
        
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            
            val searchQuery = if (_uiState.value.searchQuery.isNotEmpty()) 
                _uiState.value.searchQuery else null
            
            getBookmarksUseCase(
                account = account,
                folder = _uiState.value.selectedFolder?.id ?: -1,
                tags = _uiState.value.selectedTags.toList(),
                search = searchQuery,
                limit = 100,
                sortBy = when (_uiState.value.sortBy) {
                    BookmarkSortBy.LAST_MODIFIED -> "lastmodified"
                    BookmarkSortBy.TITLE -> "title"
                    BookmarkSortBy.URL -> "url"
                    BookmarkSortBy.CLICK_COUNT -> "clickcount"
                    BookmarkSortBy.ADDED -> "added"
                }
            ).fold(
                onSuccess = { bookmarks ->
                    // If we need to filter archived or unavailable, do it here
                    val filteredBookmarks = bookmarks.filter { bookmark ->
                        val archiveFilter = if (_uiState.value.showArchived) 
                            bookmark.archivedFile != null else true
                        val availableFilter = if (_uiState.value.showUnavailable) 
                            !bookmark.available else true
                        archiveFilter && availableFilter
                    }
                    
                    _uiState.update { 
                        it.copy(
                            bookmarks = filteredBookmarks,
                            isLoading = false
                        )
                    }
                },
                onFailure = { exception ->
                    _uiState.update { 
                        it.copy(
                            error = exception.message,
                            isLoading = false
                        )
                    }
                }
            )
        }
    }
    
    fun refreshBookmarks() {
        loadBookmarks()
    }
    
    fun loadFolders() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageFoldersUseCase.getFolderHierarchy(account).fold(
                onSuccess = { folders ->
                    _uiState.update { it.copy(folders = folders) }
                },
                onFailure = { error ->
                    logger.w(error) { "Failed to load folders" }
                    // Don't update error state as folders are secondary data
                }
            )
        }
    }

    fun loadTags() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageTagsUseCase.getTags(account).fold(
                onSuccess = { tags ->
                    _uiState.update { it.copy(tags = tags) }
                },
                onFailure = { error ->
                    logger.w(error) { "Failed to load tags" }
                    // Don't update error state as tags are secondary data
                }
            )
        }
    }
    
    fun createBookmark(url: String, title: String, description: String = "", tags: List<String> = emptyList()) {
        val account = currentAccount ?: return
        
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            manageBookmarksUseCase.createBookmark(
                account = account,
                url = url,
                title = title,
                description = description,
                tags = tags,
                folders = _uiState.value.selectedFolder?.let { listOf(it.id) } ?: emptyList()
            ).fold(
                onSuccess = {
                    loadBookmarks()
                },
                onFailure = { exception ->
                    _uiState.update { 
                        it.copy(
                            error = "Failed to create bookmark: ${exception.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }
    
    fun updateBookmark(bookmark: Bookmark, title: String? = null, description: String? = null, tags: List<String>? = null) {
        val account = currentAccount ?: return
        
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            manageBookmarksUseCase.updateBookmark(
                account = account,
                bookmarkId = bookmark.id,
                url = bookmark.url,
                title = title ?: bookmark.title,
                description = description ?: bookmark.description,
                tags = tags ?: bookmark.tags
            ).fold(
                onSuccess = {
                    loadBookmarks()
                },
                onFailure = { exception ->
                    _uiState.update { 
                        it.copy(
                            error = "Failed to update bookmark: ${exception.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }
    
    fun deleteBookmark(bookmarkId: Int) {
        val account = currentAccount ?: return
        
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            manageBookmarksUseCase.deleteBookmark(
                account = account,
                bookmarkId = bookmarkId
            ).fold(
                onSuccess = {
                    loadBookmarks()
                },
                onFailure = { exception ->
                    _uiState.update { 
                        it.copy(
                            error = "Failed to delete bookmark: ${exception.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }
    
    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        if (query.isEmpty() || query.length >= 2) {
            loadBookmarks()
        }
    }
    
    fun toggleTag(tag: String) {
        _uiState.update { state ->
            val newTags = if (state.selectedTags.contains(tag)) {
                state.selectedTags - tag
            } else {
                state.selectedTags + tag
            }
            state.copy(selectedTags = newTags)
        }
        loadBookmarks()
    }
    
    fun selectFolder(folder: com.desarrollodroide.nextcloudapps.model.bookmarks.Folder?) {
        _uiState.update { it.copy(selectedFolder = folder) }
        loadBookmarks()
    }
    
    fun toggleShowArchived() {
        _uiState.update { it.copy(showArchived = !it.showArchived) }
        loadBookmarks()
    }
    
    fun toggleShowUnavailable() {
        _uiState.update { it.copy(showUnavailable = !it.showUnavailable) }
        loadBookmarks()
    }
    
    fun changeSortBy(sortBy: BookmarkSortBy) {
        _uiState.update { it.copy(sortBy = sortBy) }
        loadBookmarks()
    }
    
    fun changeViewMode(viewMode: BookmarkViewMode) {
        _uiState.update { it.copy(viewMode = viewMode) }
    }
    
    fun clickBookmark(bookmark: Bookmark) {
        val account = currentAccount ?: return
        
        viewModelScope.launch {
            manageBookmarksUseCase.clickBookmark(
                account = account,
                url = bookmark.url
            )
            // Update local click count
            _uiState.update { state ->
                state.copy(
                    bookmarks = state.bookmarks.map { 
                        if (it.id == bookmark.id) {
                            it.copy(clickcount = it.clickcount + 1)
                        } else it
                    }
                )
            }
        }
    }
}
