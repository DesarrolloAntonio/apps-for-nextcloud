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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BookmarksViewModel(
    private val getBookmarksUseCase: GetBookmarksUseCase,
    private val manageBookmarksUseCase: ManageBookmarksUseCase,
    private val manageFoldersUseCase: ManageFoldersUseCase,
    private val manageTagsUseCase: ManageTagsUseCase,
    private val manageSharesUseCase: ManageSharesUseCase,
    private val syncPendingBookmarksUseCase: SyncPendingBookmarksUseCase,
    private val sessionUseCase: SessionUseCase
) : ViewModel() {

    private val logger = Logger.withTag("BookmarksViewModel")

    private val _uiState = MutableStateFlow(BookmarksUiState())
    val uiState: StateFlow<BookmarksUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    private var loadBookmarksJob: Job? = null
    private var loadFolderChildrenJob: Job? = null

    /**
     * Debounces the post-trash refresh burst. Each trash action (restore,
     * permanently-delete) used to fire 2–3 independent `loadX()` calls in a
     * row; rapid-tapping Restore on several items turned into a network
     * storm. Cancelling and rescheduling a single Job coalesces consecutive
     * actions into one refresh ~[TRASH_REFRESH_DEBOUNCE_MS] after the last tap.
     */
    private var trashRefreshJob: Job? = null

    init {
        loadCurrentAccount()
    }

    private fun loadCurrentAccount() {
        viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let { account ->
                // Show cached data immediately (Room as source of truth)
                loadCachedData(account)
                // Keep the offline-sync badge live (consistent with Notes/News).
                observePendingSync(account)
                // Drain mutations queued while offline, then refresh from the network.
                syncPendingBookmarksUseCase.push(account)
                loadBookmarks()
                loadFolders()
                loadTags()
                loadBookmarkCounts()
            } ?: run {
                _uiState.update { it.copy(error = "No active session found") }
            }
        }
    }

    /** Mirrors the offline-sync pending count into the UI for the sync badge. */
    private fun observePendingSync(account: NextcloudAccount) {
        viewModelScope.launch {
            syncPendingBookmarksUseCase.observePendingSyncCount(account).collect { count ->
                _uiState.update { it.copy(pendingSyncCount = count) }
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
                    // Shared with you shows the shared folders as cards (handled by
                    // loadSharedFolders()); bookmarks list stays empty — a user opens
                    // one of those folders to see the bookmarks inside.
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
                BookmarkFilter.TRASH -> getBookmarksUseCase.getDeletedBookmarks(account)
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
                    // Offline-first: fall back to the Room cache (which includes optimistic offline
                    // edits) for cache-backed filters so create/update/delete stay visible without a
                    // network round-trip. `pendingSyncCount > 0` lets an empty cache win over a stale
                    // in-memory list (e.g. deleting the last bookmark offline).
                    val cached = loadCachedBookmarksForCurrentView(account)
                    val hasPending = _uiState.value.pendingSyncCount > 0
                    when {
                        cached != null && (cached.isNotEmpty() || hasPending) -> {
                            _uiState.update { it.copy(bookmarks = cached, error = null, isLoading = false) }
                            logger.d { "Network failed, showing ${cached.size} cached bookmarks" }
                        }
                        _uiState.value.bookmarks.isNotEmpty() -> {
                            _uiState.update { it.copy(error = null, isLoading = false) }
                            logger.d { "Network failed, keeping current bookmarks" }
                        }
                        else -> {
                            _uiState.update { it.copy(error = exception.message, isLoading = false) }
                        }
                    }
                }
            )
        }
    }

    fun refreshBookmarks() {
        val account = currentAccount
        if (account == null) {
            loadBookmarks()
            loadFolders()
            loadTags()
            loadBookmarkCounts()
            return
        }
        // Drain offline mutations first so the subsequent pull sees them on the server, then refresh.
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                syncPendingBookmarksUseCase.push(account)
                loadBookmarks()
                loadFolders()
                loadTags()
                loadBookmarkCounts()
                // Keep the pull spinner up until the main list load actually finishes.
                loadBookmarksJob?.join()
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    private fun loadBookmarkCounts() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            // Page through ALL bookmarks to compute accurate sidebar counts. A single
            // capped request (limit=500) silently undercounted accounts with >500
            // bookmarks. The hard page cap guards against a server that ignores pagination.
            val pageSize = 200
            val maxPages = 50 // ~10k bookmarks ceiling
            val allBookmarks = mutableListOf<Bookmark>()
            var page = 0
            var errored = false
            while (page < maxPages) {
                val pageItems = getBookmarksUseCase(
                    account = account,
                    page = page,
                    limit = pageSize
                ).getOrNull()
                if (pageItems == null) {
                    errored = true
                    break
                }
                allBookmarks += pageItems
                if (pageItems.size < pageSize) break
                page++
            }
            if (errored) {
                // Offline: recompute from the Room cache so counts reflect optimistic offline edits
                // (create/delete). If the cache is empty too, keep the previous counts rather than
                // clobbering them with zeros.
                val cached = getBookmarksUseCase.observeBookmarks(account).firstOrNull()
                if (!cached.isNullOrEmpty()) applyBookmarkCounts(cached)
                return@launch
            }
            applyBookmarkCounts(allBookmarks)
        }
    }

    /** Recomputes the sidebar tag/folder/total counts from a bookmark list. */
    private fun applyBookmarkCounts(bookmarks: List<Bookmark>) {
        val tagCountsMap = mutableMapOf<String, Int>()
        val folderCountsMap = mutableMapOf<Int, Int>()
        bookmarks.forEach { bookmark ->
            bookmark.tags.forEach { tag ->
                tagCountsMap[tag] = (tagCountsMap[tag] ?: 0) + 1
            }
            bookmark.folders.forEach { folderId ->
                folderCountsMap[folderId] = (folderCountsMap[folderId] ?: 0) + 1
            }
        }
        _uiState.update {
            it.copy(
                totalBookmarkCount = bookmarks.size,
                tagCounts = tagCountsMap,
                folderCounts = folderCountsMap
            )
        }
    }

    /**
     * Reads the Room bookmark cache for the current view when the network is unavailable, so
     * offline edits stay visible. Only for filters representable from the local cache
     * ([CACHE_BACKED_FILTERS]); returns null for server-only filters (TRASH, DUPLICATED,
     * BROKEN_LINKS, SHARED_WITH_YOU) whose data can't be served offline.
     */
    private suspend fun loadCachedBookmarksForCurrentView(account: NextcloudAccount): List<Bookmark>? {
        val state = _uiState.value
        if (state.activeFilter !in CACHE_BACKED_FILTERS) return null
        val all = try {
            getBookmarksUseCase.observeBookmarks(account).firstOrNull() ?: emptyList()
        } catch (e: Exception) {
            logger.w(e) { "Failed to read bookmark cache for offline fallback" }
            return null
        }
        var list = all
        state.selectedFolder?.let { folder -> list = list.filter { folder.id in it.folders } }
        if (state.selectedTags.isNotEmpty()) {
            list = list.filter { bm -> state.selectedTags.all { it in bm.tags } }
        }
        val query = state.searchQuery
        if (query.isNotBlank()) {
            list = list.filter {
                it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true)
            }
        }
        return when (state.activeFilter) {
            BookmarkFilter.RECENT -> list.sortedByDescending { it.added }
            BookmarkFilter.FREQUENTLY_CLICKED -> list.sortedByDescending { it.clickcount }
            else -> sortedForCache(list, state.sortBy)
        }
    }

    private fun sortedForCache(list: List<Bookmark>, sortBy: BookmarkSortBy): List<Bookmark> = when (sortBy) {
        BookmarkSortBy.LAST_MODIFIED -> list.sortedByDescending { it.lastmodified ?: it.added }
        BookmarkSortBy.TITLE -> list.sortedBy { it.title.lowercase() }
        BookmarkSortBy.URL -> list.sortedBy { it.url.lowercase() }
        BookmarkSortBy.CLICK_COUNT -> list.sortedByDescending { it.clickcount }
        BookmarkSortBy.ADDED -> list.sortedByDescending { it.added }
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
            // When we enter the first folder of a navigation session, remember the filter
            // we came from so that backing out can restore it (e.g. "Shared with you").
            val entryFilter = state.folderEntryFilter ?: state.activeFilter
            state.copy(
                selectedFolder = folder,
                folderStack = newStack,
                activeFilter = BookmarkFilter.ALL,
                folderEntryFilter = entryFilter,
                selectedTags = emptySet(),
                searchQuery = "",
                // Clear previous folder's contents so the user isn't shown
                // the wrong bookmarks/subfolders while the new fetch is in flight.
                bookmarks = emptyList(),
                currentFolderChildren = emptyList()
            )
        }
        loadBookmarks()
        loadFolderChildren(folder.id)
    }

    fun navigateUp(): Boolean {
        val state = _uiState.value
        if (state.selectedFolder == null) return false

        val stack = state.folderStack
        // If there is no parent on the stack, we're at the top of the folder stack
        // (the user came from the sidebar/home).
        if (stack.isEmpty()) {
            // If we entered from a non-ALL filter (e.g. "Shared with you"), restore it
            // so the user sees the filter they came from instead of exiting to home.
            val entryFilter = state.folderEntryFilter
            if (entryFilter != null && entryFilter != BookmarkFilter.ALL) {
                _uiState.update {
                    it.copy(
                        selectedFolder = null,
                        folderStack = emptyList(),
                        folderEntryFilter = null,
                        activeFilter = entryFilter,
                        bookmarks = emptyList(),
                        currentFolderChildren = emptyList()
                    )
                }
                loadBookmarks()
                if (entryFilter == BookmarkFilter.SHARED_WITH_YOU) {
                    loadSharedFolders()
                }
                return true
            }
            // Entry was ALL (or no entry filter tracked) → pop out to the sidebar.
            return false
        }

        val parentFolder = stack.last()
        _uiState.update {
            it.copy(
                selectedFolder = parentFolder,
                folderStack = stack.dropLast(1),
                // Clear contents while the parent's data loads.
                bookmarks = emptyList(),
                currentFolderChildren = emptyList()
            )
        }
        loadBookmarks()
        loadFolderChildren(parentFolder.id)
        return true
    }

    fun navigateToRoot() {
        _uiState.update {
            it.copy(
                selectedFolder = null,
                folderStack = emptyList(),
                folderEntryFilter = null,
                activeFilter = BookmarkFilter.ALL
            )
        }
        loadBookmarks()
        loadFolderChildren(-1)
    }

    /** Loads the folders shared with the current user into `currentFolderChildren`. */
    private fun loadSharedFolders() {
        val account = currentAccount ?: return
        loadFolderChildrenJob?.cancel()
        loadFolderChildrenJob = viewModelScope.launch {
            getBookmarksUseCase.getSharedWithMeFolders(account).fold(
                onSuccess = { folders ->
                    _uiState.update { it.copy(currentFolderChildren = folders.distinctById()) }
                },
                onFailure = { error ->
                    logger.w(error) { "Failed to load shared folders" }
                    _uiState.update { it.copy(currentFolderChildren = emptyList()) }
                }
            )
        }
    }

    /** Loads folders currently in trash into `currentFolderChildren`. */
    private fun loadDeletedFolders() {
        val account = currentAccount ?: return
        loadFolderChildrenJob?.cancel()
        loadFolderChildrenJob = viewModelScope.launch {
            getBookmarksUseCase.getDeletedFolders(account).fold(
                onSuccess = { folders ->
                    _uiState.update { it.copy(currentFolderChildren = folders.distinctById()) }
                },
                onFailure = { error ->
                    logger.w(error) { "Failed to load deleted folders" }
                    _uiState.update { it.copy(currentFolderChildren = emptyList()) }
                }
            )
        }
    }

    /**
     * Deduplicates a folder list by `id`, keeping first occurrence order.
     *
     * Defensive: Nextcloud's `/folder/deleted` endpoint sometimes returns the
     * same folder twice when a deleted folder also appears as a child of
     * another deleted folder (the server flattens the tree). If we hand those
     * duplicates to `LazyColumn` it throws `IllegalArgumentException: Key
     * "folder_N" was already used`. Apply this filter at the state-write edge
     * so every consumer (grid, list, tablet sidebar) sees a clean list.
     */
    private fun List<Folder>.distinctById(): List<Folder> =
        distinctBy { it.id }

    private fun loadFolderChildren(folderId: Int) {
        val account = currentAccount ?: return
        // Cancel any in-flight folder-children fetch so a slower previous response
        // cannot overwrite newer state (fixes race where entering a folder and
        // pressing back quickly leaves currentFolderChildren = []).
        loadFolderChildrenJob?.cancel()
        loadFolderChildrenJob = viewModelScope.launch {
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
                    loadBookmarkCounts()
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
                    loadBookmarkCounts()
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
                    // Reload the list first and *wait* for the new bookmarks to land in
                    // state; otherwise the scroll-to-top event fires against the stale
                    // list and has no visible effect once the new items arrive.
                    loadBookmarks()
                    loadBookmarksJob?.join()
                    showSnackbar("Bookmark created")
                    _uiState.update { it.copy(scrollToTopEvent = it.scrollToTopEvent + 1) }
                },
                onFailure = { exception ->
                    _uiState.update { it.copy(isLoading = false) }
                    // Prefer a snackbar over the full-screen error banner here — the
                    // list stays visible and the user can retry without losing context.
                    showSnackbar("Failed to create bookmark: ${exception.message ?: "unknown error"}")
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
                    showSnackbar("Moved to trash")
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

    // Trash operations ---------------------------------------------------

    /**
     * Coalesces the post-trash refresh.
     *
     * Cancels any previously-scheduled refresh, waits [TRASH_REFRESH_DEBOUNCE_MS],
     * then reloads the affected lists. If the user taps Restore / Delete-Permanently
     * several times in rapid succession, only the last call's refresh actually runs,
     * collapsing what used to be 2–3 network calls per tap into a single burst.
     *
     * @param refreshFolders true when the action mutates the folder tree (restore or
     *        permanent-delete of a folder). Root bookmark ops can skip it.
     */
    private fun scheduleTrashRefresh(refreshFolders: Boolean = false) {
        trashRefreshJob?.cancel()
        trashRefreshJob = viewModelScope.launch {
            delay(TRASH_REFRESH_DEBOUNCE_MS)
            loadBookmarks()
            loadDeletedFolders()
            loadBookmarkCounts()
            if (refreshFolders) loadFolders()
        }
    }

    /** Restore a bookmark from trash back to the folder it was in. */
    fun restoreBookmark(bookmark: Bookmark) {
        val account = currentAccount ?: return
        // Nextcloud's /folder/{folderId}/bookmarks/{bookmarkId}/undelete needs the parent
        // folder id the bookmark belonged to. Bookmarks payloads expose `folders` with
        // that info. T1.2: validate that parent against the live (non-trashed) folder tree
        // so a bookmark whose original parent was also trashed restores to root (-1) instead
        // of to a folder that no longer exists. Falls back to the raw first parent when the
        // folder tree isn't loaded yet (preserves prior behavior in that case).
        val liveFolderIds = flattenFolderIds(_uiState.value.folders)
        val folderId = if (liveFolderIds.isEmpty()) {
            bookmark.folders.firstOrNull() ?: -1
        } else {
            bookmark.folders.firstOrNull { it in liveFolderIds } ?: -1
        }
        viewModelScope.launch {
            manageBookmarksUseCase.restoreBookmark(account, folderId, bookmark.id).fold(
                onSuccess = {
                    scheduleTrashRefresh()
                    showSnackbar("Bookmark restored")
                },
                onFailure = { e -> showSnackbar("Failed to restore bookmark: ${e.message}") }
            )
        }
    }

    /** Collect every folder id in the (possibly nested) live folder tree. */
    private fun flattenFolderIds(folders: List<Folder>): Set<Int> {
        val ids = mutableSetOf<Int>()
        fun visit(list: List<Folder>) {
            for (folder in list) {
                ids.add(folder.id)
                folder.children?.let { visit(it) }
            }
        }
        visit(folders)
        return ids
    }

    /** Restore a folder from trash back to its original parent. */
    fun restoreTrashedFolder(folder: Folder) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.restoreFolder(account, folder.id).fold(
                onSuccess = {
                    scheduleTrashRefresh(refreshFolders = true)
                    showSnackbar("Folder restored")
                },
                onFailure = { e -> showSnackbar("Failed to restore folder: ${e.message}") }
            )
        }
    }

    /**
     * Permanently delete a bookmark already in trash — cannot be undone.
     *
     * Nextcloud's `DELETE /folder/{folderId}/bookmarks/{bookmarkId}?hardDelete=true`
     * requires a parent-folder context. For bookmarks that belonged to multiple
     * folders before soft-delete, picking the first one (`folders.firstOrNull()`)
     * was non-deterministic: depending on which folder we guessed the server could
     * return 404. Iterate every known parent plus root (-1) as a fallback and
     * succeed as soon as any one call does.
     */
    fun permanentlyDeleteBookmark(bookmark: Bookmark) {
        val account = currentAccount ?: return
        val folderIds = (bookmark.folders + listOf(-1)).distinct()
        viewModelScope.launch {
            val lastError = tryHardDeleteBookmark(account, bookmark.id, folderIds)
            if (lastError == null) {
                scheduleTrashRefresh()
                showSnackbar("Bookmark permanently deleted")
            } else {
                showSnackbar("Failed to delete bookmark: ${lastError.message}")
            }
        }
    }

    /**
     * Attempts [manageBookmarksUseCase.permanentlyDeleteBookmark] against each
     * candidate `folderId` in order. Returns `null` on the first success, or the
     * last failure's exception if every attempt fails.
     *
     * Only one parent needs to accept the delete for the bookmark to be purged.
     */
    private suspend fun tryHardDeleteBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        folderIds: List<Int>
    ): Throwable? {
        var lastError: Throwable? = null
        for (folderId in folderIds) {
            manageBookmarksUseCase.permanentlyDeleteBookmark(account, folderId, bookmarkId)
                .onSuccess { return null }
                .onFailure { lastError = it }
        }
        return lastError ?: IllegalStateException("No folder candidates to delete from")
    }

    /** Permanently delete a folder already in trash — cannot be undone. */
    fun permanentlyDeleteFolder(folder: Folder) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.permanentlyDeleteFolder(account, folder.id).fold(
                onSuccess = {
                    scheduleTrashRefresh(refreshFolders = true)
                    showSnackbar("Folder permanently deleted")
                },
                onFailure = { e -> showSnackbar("Failed to delete folder: ${e.message}") }
            )
        }
    }

    /**
     * Empty the trash: permanently deletes every bookmark and folder currently in trash.
     * Destructive and irreversible.
     *
     * This one doesn't go through [scheduleTrashRefresh] — we already waited for every
     * per-item delete to complete, so the refresh should happen immediately, not after
     * a debounce delay.
     */
    fun emptyTrash() {
        val account = currentAccount ?: return
        // Cancel any pending debounced refresh — the explicit refresh below supersedes it.
        trashRefreshJob?.cancel()
        viewModelScope.launch {
            val bookmarksToDelete = _uiState.value.bookmarks.toList()
            val foldersToDelete = _uiState.value.currentFolderChildren.toList()
            var failed = 0
            for (bm in bookmarksToDelete) {
                // Same multi-parent handling as [permanentlyDeleteBookmark]: try every
                // known folder plus root until one accepts the delete.
                val folderIds = (bm.folders + listOf(-1)).distinct()
                if (tryHardDeleteBookmark(account, bm.id, folderIds) != null) failed++
            }
            for (fd in foldersToDelete) {
                manageFoldersUseCase.permanentlyDeleteFolder(account, fd.id)
                    .onFailure { failed++ }
            }
            loadBookmarks()
            loadDeletedFolders()
            loadBookmarkCounts()
            if (foldersToDelete.isNotEmpty()) loadFolders()
            if (failed == 0) {
                showSnackbar("Trash emptied")
            } else {
                showSnackbar("Trash emptied with $failed error(s)")
            }
        }
    }

    // endregion

    // region Bookmark detail

    fun selectBookmark(bookmark: Bookmark?) {
        _uiState.update { it.copy(selectedBookmark = bookmark) }
    }

    // endregion

    // region Filters & sorting

    private var searchDebounceJob: Job? = null

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        when {
            // Clearing should feel instant — no debounce.
            query.isEmpty() -> {
                searchDebounceJob?.cancel()
                loadBookmarks()
            }
            // B10: typing fired one request per keystroke (each cancelling the
            // previous one mid-flight). Wait for a short pause instead.
            query.length >= 2 -> {
                searchDebounceJob?.cancel()
                searchDebounceJob = viewModelScope.launch {
                    delay(300)
                    loadBookmarks()
                }
            }
        }
    }

    fun toggleTag(tag: String) {
        _uiState.update { state ->
            val newTags = if (state.selectedTags.contains(tag)) {
                state.selectedTags - tag
            } else {
                state.selectedTags + tag
            }
            // Clear current list so the user sees a loading state instead of the
            // previous tag/filter's stale bookmarks until the new query returns.
            state.copy(selectedTags = newTags, bookmarks = emptyList())
        }
        loadBookmarks()
    }

    fun selectFilter(filter: BookmarkFilter) {
        _uiState.update {
            it.copy(
                activeFilter = filter,
                selectedFolder = if (filter != BookmarkFilter.ALL) null else it.selectedFolder,
                folderStack = if (filter != BookmarkFilter.ALL) emptyList() else it.folderStack,
                folderEntryFilter = null,
                selectedTags = emptySet(),
                searchQuery = "",
                // Clear lists to avoid showing the previous filter's items mid-transition.
                bookmarks = emptyList(),
                currentFolderChildren = emptyList()
            )
        }
        loadBookmarks()
        // For filters other than ALL the sidebar/quick-access entries don't show folders,
        // except SHARED_WITH_YOU (folders shared with me) and TRASH (deleted folders) which
        // show folders as part of the primary content.
        when (filter) {
            BookmarkFilter.SHARED_WITH_YOU -> loadSharedFolders()
            BookmarkFilter.TRASH -> loadDeletedFolders()
            else -> Unit
        }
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
            // N9: only reflect the click locally if the server actually recorded it,
            // otherwise the local clickcount drifts from the server on network failure.
            val result = manageBookmarksUseCase.clickBookmark(
                account = account,
                url = bookmark.url
            )
            if (result.isSuccess) {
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

    companion object {
        /**
         * How long [scheduleTrashRefresh] waits before reloading after a trash
         * action. Short enough that the UI feels responsive (user sees the item
         * disappear from the list almost immediately because the underlying API
         * call already succeeded), long enough that rapid-tapping Restore /
         * Delete-Permanently on multiple items collapses into a single refresh.
         */
        private const val TRASH_REFRESH_DEBOUNCE_MS = 300L

        /** Filters whose bookmark list can be served from the local Room cache when offline. */
        private val CACHE_BACKED_FILTERS = setOf(
            BookmarkFilter.ALL,
            BookmarkFilter.RECENT,
            BookmarkFilter.FREQUENTLY_CLICKED
        )
    }
}

private val BookmarkSortBy.apiValue: String
    get() = when (this) {
        BookmarkSortBy.LAST_MODIFIED -> "lastmodified"
        BookmarkSortBy.TITLE -> "title"
        BookmarkSortBy.URL -> "url"
        BookmarkSortBy.CLICK_COUNT -> "clickcount"
        BookmarkSortBy.ADDED -> "added"
    }
