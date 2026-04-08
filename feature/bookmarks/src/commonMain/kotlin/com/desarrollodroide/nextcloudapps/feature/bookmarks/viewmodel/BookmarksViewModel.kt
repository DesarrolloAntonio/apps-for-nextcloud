package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.*
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BookmarksViewModel(
    private val getBookmarksUseCase: GetBookmarksUseCase,
    private val manageBookmarksUseCase: ManageBookmarksUseCase,
    private val manageFoldersUseCase: ManageFoldersUseCase,
    private val manageTagsUseCase: ManageTagsUseCase,
    private val manageSharesUseCase: ManageSharesUseCase,
    private val sessionUseCase: SessionUseCase
) : ViewModel() {

    private val logger = Logger.withTag("BookmarksViewModel")

    private val _uiState = MutableStateFlow(BookmarksUiState())
    val uiState: StateFlow<BookmarksUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    private var loadBookmarksJob: Job? = null

    init {
        loadCurrentAccount()
    }

    private fun loadCurrentAccount() {
        viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let { account ->
                // Show cached data immediately (Room as source of truth)
                loadCachedData(account)
                // Then sync from network in background
                loadBookmarks()
                loadFolders()
                loadTags()
                loadBookmarkCounts()
            } ?: run {
                _uiState.update { it.copy(error = "No active session found") }
            }
        }
    }

    private suspend fun loadCachedData(account: NextcloudAccount) {
        try {
            val cachedBookmarks = getBookmarksUseCase.observeBookmarks(account)
                .firstOrNull() ?: emptyList()
            val cachedFolders = manageFoldersUseCase.observeFolders(account)
                .firstOrNull() ?: emptyList()
            val cachedTags = manageTagsUseCase.observeTags(account)
                .firstOrNull() ?: emptyList()

            if (cachedBookmarks.isNotEmpty() || cachedFolders.isNotEmpty()) {
                logger.d { "Loaded cached data: ${cachedBookmarks.size} bookmarks, ${cachedFolders.size} folders, ${cachedTags.size} tags" }
                _uiState.update {
                    it.copy(
                        bookmarks = cachedBookmarks,
                        folders = cachedFolders,
                        currentFolderChildren = cachedFolders,
                        tags = cachedTags
                    )
                }
            }
        } catch (e: Exception) {
            logger.w(e) { "Failed to load cached data" }
        }
    }

    // region Bookmarks loading

    fun loadBookmarks() {
        val account = currentAccount ?: return
        loadBookmarksJob?.cancel()
        loadBookmarksJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val state = _uiState.value
            val searchQuery = state.searchQuery.ifEmpty { null }

            val result = when (state.activeFilter) {
                BookmarkFilter.ALL -> getBookmarksUseCase(
                    account = account,
                    folder = state.selectedFolder?.id ?: -1,
                    tags = state.selectedTags.toList(),
                    search = searchQuery,
                    limit = 100,
                    sortBy = state.sortBy.apiValue
                )
                BookmarkFilter.RECENT -> getBookmarksUseCase(
                    account = account,
                    sortBy = "added",
                    limit = 50,
                    search = searchQuery
                )
                BookmarkFilter.FREQUENTLY_CLICKED -> getBookmarksUseCase(
                    account = account,
                    sortBy = "clickcount",
                    limit = 50,
                    search = searchQuery
                )
                BookmarkFilter.SHARED_WITH_YOU -> {
                    // TODO: Implement shared bookmarks query via folder shares API
                    Result.success(emptyList())
                }
                BookmarkFilter.DUPLICATED -> getBookmarksUseCase.getDuplicatedBookmarks(
                    account = account,
                    limit = 100
                )
                BookmarkFilter.BROKEN_LINKS -> getBookmarksUseCase.getUnavailableBookmarks(
                    account = account,
                    limit = 100
                )
            }

            result.fold(
                onSuccess = { bookmarks ->
                    _uiState.update {
                        it.copy(
                            bookmarks = bookmarks,
                            isLoading = false
                        )
                    }
                },
                onFailure = { exception ->
                    // If we have cached data, show it silently instead of error
                    val hasCachedData = _uiState.value.bookmarks.isNotEmpty()
                    _uiState.update {
                        it.copy(
                            error = if (hasCachedData) null else exception.message,
                            isLoading = false
                        )
                    }
                    if (hasCachedData) {
                        logger.d { "Network failed, showing cached bookmarks" }
                    }
                }
            )
        }
    }

    fun refreshBookmarks() {
        loadBookmarks()
        loadFolders()
        loadTags()
        loadBookmarkCounts()
    }

    private fun loadBookmarkCounts() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            // Fetch all bookmarks to compute total count and tag counts
            getBookmarksUseCase(
                account = account,
                limit = 500
            ).onSuccess { allBookmarks ->
                val tagCountsMap = mutableMapOf<String, Int>()
                val folderCountsMap = mutableMapOf<Int, Int>()
                allBookmarks.forEach { bookmark ->
                    bookmark.tags.forEach { tag ->
                        tagCountsMap[tag] = (tagCountsMap[tag] ?: 0) + 1
                    }
                    bookmark.folders.forEach { folderId ->
                        folderCountsMap[folderId] = (folderCountsMap[folderId] ?: 0) + 1
                    }
                }
                _uiState.update {
                    it.copy(
                        totalBookmarkCount = allBookmarks.size,
                        tagCounts = tagCountsMap,
                        folderCounts = folderCountsMap
                    )
                }
            }
        }
    }

    // endregion

    // region Folders

    fun loadFolders() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            val rootId = _uiState.value.selectedFolder?.id ?: -1
            manageFoldersUseCase.getFolderHierarchy(account, root = rootId).fold(
                onSuccess = { folders ->
                    if (rootId == -1) {
                        _uiState.update { it.copy(folders = folders) }
                    }
                    _uiState.update { it.copy(currentFolderChildren = folders) }
                },
                onFailure = { error ->
                    logger.d { "Network failed for folders, using cached data" }
                }
            )
        }
    }

    fun navigateToFolder(folder: Folder) {
        val currentFolder = _uiState.value.selectedFolder
        _uiState.update { state ->
            val newStack = if (currentFolder != null) {
                state.folderStack + currentFolder
            } else {
                emptyList()
            }
            state.copy(
                selectedFolder = folder,
                folderStack = newStack,
                activeFilter = BookmarkFilter.ALL,
                selectedTags = emptySet(),
                searchQuery = ""
            )
        }
        loadBookmarks()
        loadFolderChildren(folder.id)
    }

    fun navigateUp(): Boolean {
        val state = _uiState.value
        if (state.selectedFolder == null) return false

        val stack = state.folderStack
        val parentFolder = stack.lastOrNull()
        _uiState.update {
            it.copy(
                selectedFolder = parentFolder,
                folderStack = if (stack.isNotEmpty()) stack.dropLast(1) else emptyList()
            )
        }
        loadBookmarks()
        loadFolderChildren(parentFolder?.id ?: -1)
        return true
    }

    fun navigateToRoot() {
        _uiState.update {
            it.copy(
                selectedFolder = null,
                folderStack = emptyList(),
                activeFilter = BookmarkFilter.ALL
            )
        }
        loadBookmarks()
        loadFolderChildren(-1)
    }

    private fun loadFolderChildren(folderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.getFolderHierarchy(account, root = folderId, layers = 1).fold(
                onSuccess = { children ->
                    _uiState.update { it.copy(currentFolderChildren = children) }
                },
                onFailure = { error ->
                    logger.w(error) { "Failed to load folder children" }
                    _uiState.update { it.copy(currentFolderChildren = emptyList()) }
                }
            )
        }
    }

    fun createFolder(title: String, parentFolder: Int? = null) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            val parent = parentFolder ?: _uiState.value.selectedFolder?.id ?: -1
            manageFoldersUseCase.createFolder(account, title, parent).fold(
                onSuccess = {
                    _uiState.update { it.copy(showCreateFolderDialog = false) }
                    loadFolders()
                    loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
                    showSnackbar("Folder created")
                },
                onFailure = { e ->
                    showSnackbar("Failed to create folder: ${e.message}")
                }
            )
        }
    }

    fun renameFolder(folder: Folder, newTitle: String) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.updateFolder(account, folder.id, title = newTitle).fold(
                onSuccess = {
                    _uiState.update { it.copy(editingFolder = null) }
                    loadFolders()
                    loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
                    showSnackbar("Folder renamed")
                },
                onFailure = { e ->
                    showSnackbar("Failed to rename folder: ${e.message}")
                }
            )
        }
    }

    fun deleteFolder(folder: Folder) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.deleteFolder(account, folder.id).fold(
                onSuccess = {
                    _uiState.update { it.copy(folderToDelete = null) }
                    // If we're inside the deleted folder, navigate up
                    if (_uiState.value.selectedFolder?.id == folder.id) {
                        navigateUp()
                    }
                    loadFolders()
                    loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
                    showSnackbar("Folder deleted")
                },
                onFailure = { e ->
                    showSnackbar("Failed to delete folder: ${e.message}")
                }
            )
        }
    }

    fun moveFolder(folder: Folder, targetFolderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.moveFolder(account, folder.id, targetFolderId).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(showMoveFolderPicker = false, movingFolder = null)
                    }
                    loadFolders()
                    loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
                    showSnackbar("Folder moved")
                },
                onFailure = { e ->
                    showSnackbar("Failed to move folder: ${e.message}")
                }
            )
        }
    }

    fun showCreateFolderDialog() {
        _uiState.update { it.copy(showCreateFolderDialog = true) }
    }

    fun dismissCreateFolderDialog() {
        _uiState.update { it.copy(showCreateFolderDialog = false) }
    }

    fun showEditFolder(folder: Folder) {
        _uiState.update { it.copy(editingFolder = folder) }
    }

    fun dismissEditFolder() {
        _uiState.update { it.copy(editingFolder = null) }
    }

    fun showDeleteFolder(folder: Folder) {
        _uiState.update { it.copy(folderToDelete = folder) }
    }

    fun dismissDeleteFolder() {
        _uiState.update { it.copy(folderToDelete = null) }
    }

    fun showMoveFolderPicker(folder: Folder) {
        _uiState.update { it.copy(showMoveFolderPicker = true, movingFolder = folder) }
    }

    fun dismissMoveFolderPicker() {
        _uiState.update { it.copy(showMoveFolderPicker = false, movingFolder = null) }
    }

    // Folder details
    fun showFolderDetails(folder: Folder) {
        _uiState.update { it.copy(folderToShowDetails = folder) }
    }

    fun dismissFolderDetails() {
        _uiState.update { it.copy(folderToShowDetails = null) }
    }

    // Folder selection (bulk)
    fun toggleFolderSelection(folderId: Int) {
        _uiState.update { state ->
            val newSelection = if (state.selectedFolders.contains(folderId)) {
                state.selectedFolders - folderId
            } else {
                state.selectedFolders + folderId
            }
            state.copy(
                selectedFolders = newSelection,
                isFolderSelectionMode = newSelection.isNotEmpty()
            )
        }
    }

    fun clearFolderSelection() {
        _uiState.update { it.copy(selectedFolders = emptySet(), isFolderSelectionMode = false) }
    }

    fun deleteSelectedFolders() {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedFolders.toList()
        viewModelScope.launch {
            var successCount = 0
            selected.forEach { folderId ->
                manageFoldersUseCase.deleteFolder(account, folderId)
                    .onSuccess { successCount++ }
            }
            clearFolderSelection()
            loadFolders()
            loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
            showSnackbar("$successCount folders deleted")
        }
    }

    fun moveSelectedFolders(targetFolderId: Int) {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedFolders.toList()
        viewModelScope.launch {
            var successCount = 0
            selected.forEach { folderId ->
                manageFoldersUseCase.moveFolder(account, folderId, targetFolderId)
                    .onSuccess { successCount++ }
            }
            clearFolderSelection()
            loadFolders()
            loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
            showSnackbar("$successCount folders moved")
        }
    }

    // Folder sharing
    fun showShareFolder(folder: Folder) {
        _uiState.update { it.copy(sharingFolder = folder, isLoadingShares = true) }
        loadFolderShares(folder.id)
        loadPublicLink(folder.id)
    }

    fun dismissShareFolder() {
        _uiState.update {
            it.copy(
                sharingFolder = null,
                folderShares = emptyList(),
                folderPublicLink = null,
                isLoadingShares = false
            )
        }
    }

    private fun loadFolderShares(folderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageSharesUseCase.getFolderShares(account, folderId)
                .onSuccess { shares ->
                    _uiState.update { it.copy(folderShares = shares, isLoadingShares = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingShares = false) }
                }
        }
    }

    private fun loadPublicLink(folderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageSharesUseCase.getPublicLink(account, folderId)
                .onSuccess { url -> _uiState.update { it.copy(folderPublicLink = url) } }
                .onFailure { _uiState.update { it.copy(folderPublicLink = null) } }
        }
    }

    fun shareWithUser(username: String, canWrite: Boolean = false, canShare: Boolean = false) {
        val account = currentAccount ?: return
        val folderId = _uiState.value.sharingFolder?.id ?: return
        viewModelScope.launch {
            manageSharesUseCase.shareWithUser(account, folderId, username, canWrite, canShare)
                .onSuccess { loadFolderShares(folderId); showSnackbar("Shared with $username") }
                .onFailure { e -> showSnackbar(e.message ?: "Failed to share") }
        }
    }

    fun updateSharePermissions(shareId: Int, canWrite: Boolean, canShare: Boolean) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageSharesUseCase.updateSharePermissions(account, shareId, canWrite, canShare)
                .onSuccess { share ->
                    _uiState.update { state ->
                        state.copy(folderShares = state.folderShares.map {
                            if (it.id == shareId) share else it
                        })
                    }
                }
                .onFailure { e -> showSnackbar(e.message ?: "Failed to update permissions") }
        }
    }

    fun deleteShare(shareId: Int) {
        val account = currentAccount ?: return
        val folderId = _uiState.value.sharingFolder?.id ?: return
        viewModelScope.launch {
            manageSharesUseCase.deleteShare(account, shareId)
                .onSuccess { loadFolderShares(folderId); showSnackbar("Share removed") }
                .onFailure { e -> showSnackbar(e.message ?: "Failed to remove share") }
        }
    }

    fun togglePublicLink() {
        val account = currentAccount ?: return
        val folderId = _uiState.value.sharingFolder?.id ?: return
        viewModelScope.launch {
            if (_uiState.value.folderPublicLink != null) {
                manageSharesUseCase.deletePublicLink(account, folderId)
                    .onSuccess {
                        _uiState.update { it.copy(folderPublicLink = null) }
                        showSnackbar("Public link removed")
                    }
                    .onFailure { e -> showSnackbar(e.message ?: "Failed") }
            } else {
                manageSharesUseCase.createPublicLink(account, folderId)
                    .onSuccess { url ->
                        _uiState.update { it.copy(folderPublicLink = url) }
                        showSnackbar("Public link created")
                    }
                    .onFailure { e -> showSnackbar(e.message ?: "Failed") }
            }
        }
    }

    // endregion

    // region Tags

    fun loadTags() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageTagsUseCase.getTags(account).fold(
                onSuccess = { tags ->
                    _uiState.update { it.copy(tags = tags) }
                },
                onFailure = { error ->
                    logger.d { "Network failed for tags, using cached data" }
                }
            )
        }
    }

    fun createTag(tagName: String) {
        // Tags are created by assigning them to bookmarks, not standalone
        _uiState.update { it.copy(showCreateTagDialog = false) }
        showSnackbar("Tags are created by assigning them to bookmarks")
    }

    fun renameTag(oldTag: String, newTag: String) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageTagsUseCase.renameTag(account, oldTag, newTag).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            editingTag = null,
                            selectedTags = state.selectedTags.map {
                                if (it == oldTag) newTag else it
                            }.toSet()
                        )
                    }
                    loadTags()
                    loadBookmarks()
                    showSnackbar("Tag renamed")
                },
                onFailure = { e ->
                    showSnackbar("Failed to rename tag: ${e.message}")
                }
            )
        }
    }

    fun deleteTag(tag: String) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageTagsUseCase.deleteTag(account, tag).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            selectedTags = state.selectedTags - tag
                        )
                    }
                    loadTags()
                    loadBookmarks()
                    showSnackbar("Tag deleted")
                },
                onFailure = { e ->
                    showSnackbar("Failed to delete tag: ${e.message}")
                }
            )
        }
    }

    fun showEditTag(tag: String) {
        _uiState.update { it.copy(editingTag = tag) }
    }

    fun dismissEditTag() {
        _uiState.update { it.copy(editingTag = null) }
    }

    fun showCreateTagDialog() {
        _uiState.update { it.copy(showCreateTagDialog = true) }
    }

    fun dismissCreateTagDialog() {
        _uiState.update { it.copy(showCreateTagDialog = false) }
    }

    // endregion

    // region Bookmark CRUD

    fun createBookmark(
        url: String,
        title: String,
        description: String = "",
        tags: List<String> = emptyList()
    ) {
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
                    showSnackbar("Bookmark created")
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

    fun updateBookmark(
        bookmark: Bookmark,
        title: String? = null,
        description: String? = null,
        tags: List<String>? = null,
        url: String? = null,
        folders: List<Int>? = null
    ) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageBookmarksUseCase.updateBookmark(
                account = account,
                bookmarkId = bookmark.id,
                url = url ?: bookmark.url,
                title = title ?: bookmark.title,
                description = description ?: bookmark.description,
                tags = tags ?: bookmark.tags,
                folders = folders
            ).fold(
                onSuccess = { updatedBookmark ->
                    // Update selected bookmark if it's the same one
                    _uiState.update { state ->
                        state.copy(
                            selectedBookmark = if (state.selectedBookmark?.id == bookmark.id)
                                updatedBookmark else state.selectedBookmark
                        )
                    }
                    loadBookmarks()
                    showSnackbar("Bookmark updated")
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
                    _uiState.update { state ->
                        state.copy(
                            selectedBookmark = if (state.selectedBookmark?.id == bookmarkId)
                                null else state.selectedBookmark
                        )
                    }
                    loadBookmarks()
                    showSnackbar("Bookmark deleted")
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

    fun moveBookmarkToFolder(bookmark: Bookmark, targetFolderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageBookmarksUseCase.addBookmarkToFolder(account, bookmark.id, targetFolderId).fold(
                onSuccess = {
                    loadBookmarks()
                    showSnackbar("Bookmark moved")
                },
                onFailure = { e ->
                    showSnackbar("Failed to move bookmark: ${e.message}")
                }
            )
        }
    }

    // endregion

    // region Bookmark detail

    fun selectBookmark(bookmark: Bookmark?) {
        _uiState.update { it.copy(selectedBookmark = bookmark) }
    }

    // endregion

    // region Filters & sorting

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

    fun selectFilter(filter: BookmarkFilter) {
        _uiState.update {
            it.copy(
                activeFilter = filter,
                selectedFolder = if (filter != BookmarkFilter.ALL) null else it.selectedFolder,
                folderStack = if (filter != BookmarkFilter.ALL) emptyList() else it.folderStack,
                selectedTags = emptySet(),
                searchQuery = ""
            )
        }
        loadBookmarks()
    }

    fun changeSortBy(sortBy: BookmarkSortBy) {
        _uiState.update { it.copy(sortBy = sortBy) }
        loadBookmarks()
    }

    fun changeViewMode(viewMode: BookmarkViewMode) {
        _uiState.update { it.copy(viewMode = viewMode) }
    }

    // endregion

    // region Bookmark actions

    fun clickBookmark(bookmark: Bookmark) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageBookmarksUseCase.clickBookmark(
                account = account,
                url = bookmark.url
            )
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

    // endregion

    // region Bulk operations

    fun toggleBulkMode() {
        _uiState.update {
            it.copy(
                isBulkMode = !it.isBulkMode,
                selectedBookmarks = emptySet()
            )
        }
    }

    fun toggleBookmarkSelection(bookmarkId: Int) {
        _uiState.update { state ->
            val newSelection = if (state.selectedBookmarks.contains(bookmarkId)) {
                state.selectedBookmarks - bookmarkId
            } else {
                state.selectedBookmarks + bookmarkId
            }
            state.copy(
                selectedBookmarks = newSelection,
                isBulkMode = newSelection.isNotEmpty()
            )
        }
    }

    fun selectAllBookmarks() {
        _uiState.update { state ->
            state.copy(selectedBookmarks = state.bookmarks.map { it.id }.toSet())
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedBookmarks = emptySet(), isBulkMode = false) }
    }

    fun deleteSelectedBookmarks() {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedBookmarks.toList()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            var successCount = 0
            selected.forEach { bookmarkId ->
                manageBookmarksUseCase.deleteBookmark(account, bookmarkId).fold(
                    onSuccess = { successCount++ },
                    onFailure = { }
                )
            }
            clearSelection()
            loadBookmarks()
            showSnackbar("$successCount bookmarks deleted")
        }
    }

    fun moveSelectedToFolder(targetFolderId: Int) {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedBookmarks.toList()
        viewModelScope.launch {
            var successCount = 0
            selected.forEach { bookmarkId ->
                manageBookmarksUseCase.addBookmarkToFolder(account, bookmarkId, targetFolderId).fold(
                    onSuccess = { successCount++ },
                    onFailure = { }
                )
            }
            clearSelection()
            loadBookmarks()
            showSnackbar("$successCount bookmarks moved")
        }
    }

    fun addTagsToSelected(tags: List<String>) {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedBookmarks.toList()
        viewModelScope.launch {
            var successCount = 0
            selected.forEach { bookmarkId ->
                manageTagsUseCase.addTagsToBookmark(account, bookmarkId, tags).fold(
                    onSuccess = { successCount++ },
                    onFailure = { }
                )
            }
            clearSelection()
            loadBookmarks()
            loadTags()
            showSnackbar("Tags added to $successCount bookmarks")
        }
    }

    // endregion

    // region Snackbar

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    // endregion
}

private val BookmarkSortBy.apiValue: String
    get() = when (this) {
        BookmarkSortBy.LAST_MODIFIED -> "lastmodified"
        BookmarkSortBy.TITLE -> "title"
        BookmarkSortBy.URL -> "url"
        BookmarkSortBy.CLICK_COUNT -> "clickcount"
        BookmarkSortBy.ADDED -> "added"
    }
