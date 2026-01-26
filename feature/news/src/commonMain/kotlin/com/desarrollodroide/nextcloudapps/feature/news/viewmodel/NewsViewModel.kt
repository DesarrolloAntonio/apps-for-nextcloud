package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.news.*
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSwipeAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.news.data.CommitResult
import com.desarrollodroide.nextcloudapps.feature.news.data.NewsReadStateDiffHolder
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.Dispatchers
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.news.NewsItemType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NewsViewModel(
    private val getNewsItemsUseCase: GetNewsItemsUseCase,
    private val manageNewsItemsUseCase: ManageNewsItemsUseCase,
    private val manageNewsFeedsUseCase: ManageNewsFeedsUseCase,
    private val manageNewsFoldersUseCase: ManageNewsFoldersUseCase,
    private val syncNewsUseCase: SyncNewsUseCase,
    private val sessionUseCase: SessionUseCase,
    private val newsPreferencesUseCase: NewsPreferencesUseCase
) : ViewModel() {

    private val logger = Logger.withTag("NewsViewModel")

    private val _uiState = MutableStateFlow(NewsUiState())
    val uiState: StateFlow<NewsUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null

    /**
     * DiffHolder for managing read state changes with debounced API persistence.
     * Provides immediate UI updates and batched API calls.
     */
    private val readStateDiffHolder = NewsReadStateDiffHolder(
        applicationScope = viewModelScope,
        ioDispatcher = Dispatchers.Default,
        onCommitToApi = { readIds, unreadIds -> commitReadStateChanges(readIds, unreadIds) },
        onRevertUi = { failedReadIds, failedUnreadIds -> revertUiForFailedChanges(failedReadIds, failedUnreadIds) }
    )

    init {
        loadCurrentAccount()
        loadSettingsFromPreferences()
    }

    private fun loadCurrentAccount() {
        viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let {
                loadData()
            } ?: run {
                _uiState.update { it.copy(error = "No active session found") }
            }
        }
    }

    fun onAction(action: NewsUiAction) {
        when (action) {
            is NewsUiAction.Refresh -> refresh()
            is NewsUiAction.ClearError -> clearError()
            is NewsUiAction.SelectFeed -> selectFeed(action.feed)
            is NewsUiAction.SelectFolder -> selectFolder(action.folder)
            is NewsUiAction.SelectItem -> selectItem(action.item)
            is NewsUiAction.ToggleItemRead -> toggleItemRead(action.itemId, action.isCurrentlyRead)
            is NewsUiAction.ToggleItemStarred -> toggleItemStarred(action.itemId, action.isCurrentlyStarred)
            is NewsUiAction.MarkAllRead -> markAllRead(action.newestItemId)
            is NewsUiAction.MarkFeedRead -> markFeedRead(action.feedId, action.newestItemId)
            is NewsUiAction.UpdateSearchQuery -> updateSearchQuery(action.query)
            is NewsUiAction.UpdateFilter -> updateFilter(action.filter)
            is NewsUiAction.CreateFeed -> createFeed(action.url, action.folderId)
            is NewsUiAction.DeleteFeed -> deleteFeed(action.feedId)
            is NewsUiAction.RenameFeed -> renameFeed(action.feedId, action.newTitle)
            is NewsUiAction.CreateFolder -> createFolder(action.name)
            is NewsUiAction.DeleteFolder -> deleteFolder(action.folderId)
            is NewsUiAction.RenameFolder -> renameFolder(action.folderId, action.newName)
            is NewsUiAction.ClearSelection -> clearSelection()
            is NewsUiAction.UpdateSettings -> updateSettings(action.settings)
            is NewsUiAction.MarkItemsAsReadOnScroll -> markItemsAsReadOnScroll(action.itemIds)
        }
    }

    private fun loadData() {
        loadFolders()
        loadFeeds()
        loadItems()
    }

    private fun refresh() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            // Clear sticky IDs on refresh so marked items disappear
            _uiState.update {
                it.copy(
                    isRefreshing = true,
                    error = null,
                    stickyUnreadIds = emptySet(),
                    stickyStarredIds = emptySet()
                )
            }

            syncNewsUseCase.performInitialSync(account).fold(
                onSuccess = {
                    loadData()
                    _uiState.update { it.copy(isRefreshing = false) }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = "Failed to sync: ${exception.message}",
                            isRefreshing = false
                        )
                    }
                }
            )
        }
    }

    private fun loadFolders() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFoldersUseCase.getFolders(account).fold(
                onSuccess = { folders ->
                    _uiState.update { it.copy(folders = folders) }
                },
                onFailure = { error ->
                    logger.w(error) { "Failed to load folders" }
                }
            )
        }
    }

    private fun loadFeeds() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFeedsUseCase.getFeeds(account).fold(
                onSuccess = { feeds ->
                    val totalUnread = feeds.sumOf { it.unreadCount }
                    _uiState.update {
                        it.copy(
                            feeds = feeds,
                            totalUnreadCount = totalUnread
                        )
                    }
                },
                onFailure = { error ->
                    logger.w(error) { "Failed to load feeds" }
                }
            )
        }
    }

    private fun loadItems() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val selectedFeed = _uiState.value.selectedFeed
            val selectedFolder = _uiState.value.selectedFolder
            val currentFilter = _uiState.value.currentFilter
            val searchQuery = _uiState.value.searchQuery

            // When searching, always get all items for global search
            // Otherwise, get items based on selected feed/folder
            val baseResult = when {
                searchQuery.isNotBlank() -> getNewsItemsUseCase(account)
                selectedFeed != null -> getNewsItemsUseCase.getFeedItems(account, selectedFeed.id)
                selectedFolder != null -> getNewsItemsUseCase.getFolderItems(account, selectedFolder.id)
                else -> getNewsItemsUseCase(account)
            }

            baseResult.fold(
                onSuccess = { items ->
                    val state = _uiState.value
                    // Apply filter using sticky IDs (items stay visible until refresh)
                    val filteredByType = when (currentFilter) {
                        NewsFilter.ALL -> items
                        NewsFilter.UNREAD -> items.filter {
                            it.unread || state.stickyUnreadIds.contains(it.id)
                        }
                        NewsFilter.STARRED -> items.filter {
                            it.starred || state.stickyStarredIds.contains(it.id)
                        }
                    }
                    val filteredItems = filterItems(filteredByType)
                    val starredCount = items.count { it.starred }

                    // Calculate search result counts when searching
                    val isSearching = searchQuery.isNotBlank()
                    val searchResultCountByFeed = if (isSearching) {
                        filteredItems.groupBy { it.feedId }.mapValues { it.value.size }
                    } else {
                        emptyMap()
                    }
                    val searchResultTotalCount = if (isSearching) filteredItems.size else 0
                    val searchResultUnreadCount = if (isSearching) filteredItems.count { it.unread } else 0
                    val searchResultStarredCount = if (isSearching) filteredItems.count { it.starred } else 0

                    _uiState.update {
                        it.copy(
                            items = filteredItems,
                            isLoading = false,
                            totalStarredCount = starredCount,
                            searchResultCountByFeed = searchResultCountByFeed,
                            searchResultTotalCount = searchResultTotalCount,
                            searchResultUnreadCount = searchResultUnreadCount,
                            searchResultStarredCount = searchResultStarredCount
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

    private fun filterItems(items: List<NewsItem>): List<NewsItem> {
        val searchQuery = _uiState.value.searchQuery.lowercase()
        return if (searchQuery.isBlank()) {
            items
        } else {
            items.filter { item ->
                item.title?.lowercase()?.contains(searchQuery) == true ||
                        item.body?.lowercase()?.contains(searchQuery) == true ||
                        item.author?.lowercase()?.contains(searchQuery) == true
            }
        }
    }

    private fun selectFeed(feed: NewsFeed) {
        _uiState.update {
            it.copy(
                selectedFeed = feed,
                selectedFolder = null,
                currentFilter = NewsFilter.ALL,
                stickyUnreadIds = emptySet(),
                stickyStarredIds = emptySet()
            )
        }
        loadItems()
    }

    private fun selectFolder(folder: NewsFolder) {
        _uiState.update {
            it.copy(
                selectedFolder = folder,
                selectedFeed = null,
                currentFilter = NewsFilter.ALL,
                stickyUnreadIds = emptySet(),
                stickyStarredIds = emptySet()
            )
        }
        loadItems()
    }

    private fun selectItem(item: NewsItem) {
        _uiState.update { it.copy(selectedItem = item) }
        // Mark as read when selecting
        if (item.unread) {
            toggleItemRead(item.id, false)
        }
    }

    private fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedFeed = null,
                selectedFolder = null,
                selectedItem = null
            )
        }
        loadItems()
    }

    private fun toggleItemRead(itemId: Long, isCurrentlyRead: Boolean) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsItemsUseCase.toggleItemRead(account, itemId, isCurrentlyRead).fold(
                onSuccess = {
                    // Update local state
                    _uiState.update { state ->
                        state.copy(
                            items = state.items.map { item ->
                                if (item.id == itemId) item.copy(unread = isCurrentlyRead) else item
                            }
                        )
                    }
                    // Refresh feeds to update unread counts
                    loadFeeds()
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = "Failed to update item: ${exception.message}")
                    }
                }
            )
        }
    }

    private fun toggleItemStarred(itemId: Long, isCurrentlyStarred: Boolean) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsItemsUseCase.toggleItemStarred(account, itemId, isCurrentlyStarred).fold(
                onSuccess = {
                    // Update local state
                    _uiState.update { state ->
                        state.copy(
                            items = state.items.map { item ->
                                if (item.id == itemId) item.copy(starred = !isCurrentlyStarred) else item
                            },
                            totalStarredCount = if (isCurrentlyStarred) {
                                state.totalStarredCount - 1
                            } else {
                                state.totalStarredCount + 1
                            }
                        )
                    }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = "Failed to update item: ${exception.message}")
                    }
                }
            )
        }
    }

    private fun markAllRead(newestItemId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsItemsUseCase.markAllItemsRead(account, newestItemId).fold(
                onSuccess = {
                    loadItems()
                    loadFeeds()
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = "Failed to mark all as read: ${exception.message}")
                    }
                }
            )
        }
    }

    private fun markFeedRead(feedId: Long, newestItemId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFeedsUseCase.markFeedRead(account, feedId, newestItemId).fold(
                onSuccess = {
                    loadItems()
                    loadFeeds()
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = "Failed to mark feed as read: ${exception.message}")
                    }
                }
            )
        }
    }

    private fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        // Always reload items when search changes
        // This ensures badges and results are updated correctly
        loadItems()
    }

    private fun updateFilter(filter: NewsFilter) {
        // Capture sticky IDs when applying a filter (items stay visible until refresh)
        val currentItems = _uiState.value.items
        val newStickyUnreadIds = when (filter) {
            NewsFilter.UNREAD -> currentItems.filter { it.unread }.map { it.id }.toSet()
            else -> emptySet()
        }
        val newStickyStarredIds = when (filter) {
            NewsFilter.STARRED -> currentItems.filter { it.starred }.map { it.id }.toSet()
            else -> emptySet()
        }

        _uiState.update {
            it.copy(
                currentFilter = filter,
                stickyUnreadIds = newStickyUnreadIds,
                stickyStarredIds = newStickyStarredIds
            )
        }
        loadItems()
    }

    private fun createFeed(url: String, folderId: Long?) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageNewsFeedsUseCase.createFeed(account, url, folderId).fold(
                onSuccess = {
                    loadFeeds()
                    loadItems()
                    _uiState.update { it.copy(isLoading = false) }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = "Failed to create feed: ${exception.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    private fun deleteFeed(feedId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageNewsFeedsUseCase.deleteFeed(account, feedId).fold(
                onSuccess = {
                    loadFeeds()
                    if (_uiState.value.selectedFeed?.id == feedId) {
                        _uiState.update { it.copy(selectedFeed = null) }
                    }
                    loadItems()
                    _uiState.update { it.copy(isLoading = false) }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = "Failed to delete feed: ${exception.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    private fun renameFeed(feedId: Long, newTitle: String) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFeedsUseCase.renameFeed(account, feedId, newTitle).fold(
                onSuccess = {
                    loadFeeds()
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = "Failed to rename feed: ${exception.message}")
                    }
                }
            )
        }
    }

    private fun createFolder(name: String) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageNewsFoldersUseCase.createFolder(account, name).fold(
                onSuccess = {
                    loadFolders()
                    _uiState.update { it.copy(isLoading = false) }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = "Failed to create folder: ${exception.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    private fun deleteFolder(folderId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageNewsFoldersUseCase.deleteFolder(account, folderId).fold(
                onSuccess = {
                    loadFolders()
                    loadFeeds()
                    if (_uiState.value.selectedFolder?.id == folderId) {
                        _uiState.update { it.copy(selectedFolder = null) }
                    }
                    loadItems()
                    _uiState.update { it.copy(isLoading = false) }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = "Failed to delete folder: ${exception.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    private fun renameFolder(folderId: Long, newName: String) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFoldersUseCase.renameFolder(account, folderId, newName).fold(
                onSuccess = {
                    loadFolders()
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = "Failed to rename folder: ${exception.message}")
                    }
                }
            )
        }
    }

    private fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun loadSettingsFromPreferences() {
        viewModelScope.launch {
            // Collect all settings from preferences and build NewsSettings
            val settings = NewsSettings(
                showThumbnails = newsPreferencesUseCase.getShowThumbnails().value,
                dimReadArticles = newsPreferencesUseCase.getDimReadArticles().value,
                imagePosition = ImagePosition.entries.find {
                    it.name == newsPreferencesUseCase.getImagePosition().value
                } ?: ImagePosition.RIGHT,
                imageSize = ImageSize.entries.find {
                    it.name == newsPreferencesUseCase.getImageSize().value
                } ?: ImageSize.COMPACT,
                folderTapBehavior = FolderTapBehavior.entries.find {
                    it.name == newsPreferencesUseCase.getFolderTapBehavior().value
                } ?: FolderTapBehavior.ENTIRE_ROW,
                markReadOnOpen = newsPreferencesUseCase.getMarkReadOnOpen().value,
                markReadOnScroll = newsPreferencesUseCase.getMarkReadOnScroll().value,
                openInExternalBrowser = newsPreferencesUseCase.getOpenInExternalBrowser().value,
                refreshOnOpen = newsPreferencesUseCase.getRefreshOnOpen().value,
                refreshIntervalMinutes = newsPreferencesUseCase.getRefreshIntervalMinutes().value,
                sortNewestFirst = newsPreferencesUseCase.getSortNewestFirst().value,
                sortOption = NewsSortOption.entries.find {
                    it.name == newsPreferencesUseCase.getSortOption().value
                } ?: NewsSortOption.NEWEST_FIRST,
                swipeLeftAction = NewsSwipeAction.entries.find {
                    it.name == newsPreferencesUseCase.getSwipeLeftAction().value
                } ?: NewsSwipeAction.STAR,
                swipeRightAction = NewsSwipeAction.entries.find {
                    it.name == newsPreferencesUseCase.getSwipeRightAction().value
                } ?: NewsSwipeAction.MARK_READ
            )
            _uiState.update { it.copy(settings = settings) }
        }
    }

    private fun updateSettings(newSettings: NewsSettings) {
        viewModelScope.launch {
            val currentSettings = _uiState.value.settings

            // Only persist changed settings
            if (newSettings.showThumbnails != currentSettings.showThumbnails) {
                newsPreferencesUseCase.setShowThumbnails(newSettings.showThumbnails)
            }
            if (newSettings.dimReadArticles != currentSettings.dimReadArticles) {
                newsPreferencesUseCase.setDimReadArticles(newSettings.dimReadArticles)
            }
            if (newSettings.imagePosition != currentSettings.imagePosition) {
                newsPreferencesUseCase.setImagePosition(newSettings.imagePosition.name)
            }
            if (newSettings.imageSize != currentSettings.imageSize) {
                newsPreferencesUseCase.setImageSize(newSettings.imageSize.name)
            }
            if (newSettings.folderTapBehavior != currentSettings.folderTapBehavior) {
                newsPreferencesUseCase.setFolderTapBehavior(newSettings.folderTapBehavior.name)
            }
            if (newSettings.markReadOnOpen != currentSettings.markReadOnOpen) {
                newsPreferencesUseCase.setMarkReadOnOpen(newSettings.markReadOnOpen)
            }
            if (newSettings.markReadOnScroll != currentSettings.markReadOnScroll) {
                newsPreferencesUseCase.setMarkReadOnScroll(newSettings.markReadOnScroll)
            }
            if (newSettings.openInExternalBrowser != currentSettings.openInExternalBrowser) {
                newsPreferencesUseCase.setOpenInExternalBrowser(newSettings.openInExternalBrowser)
            }
            if (newSettings.refreshOnOpen != currentSettings.refreshOnOpen) {
                newsPreferencesUseCase.setRefreshOnOpen(newSettings.refreshOnOpen)
            }
            if (newSettings.refreshIntervalMinutes != currentSettings.refreshIntervalMinutes) {
                newsPreferencesUseCase.setRefreshIntervalMinutes(newSettings.refreshIntervalMinutes)
            }
            if (newSettings.sortNewestFirst != currentSettings.sortNewestFirst) {
                newsPreferencesUseCase.setSortNewestFirst(newSettings.sortNewestFirst)
            }
            if (newSettings.sortOption != currentSettings.sortOption) {
                newsPreferencesUseCase.setSortOption(newSettings.sortOption.name)
            }
            if (newSettings.swipeLeftAction != currentSettings.swipeLeftAction) {
                newsPreferencesUseCase.setSwipeLeftAction(newSettings.swipeLeftAction.name)
            }
            if (newSettings.swipeRightAction != currentSettings.swipeRightAction) {
                newsPreferencesUseCase.setSwipeRightAction(newSettings.swipeRightAction.name)
            }

            // Update UI state
            _uiState.update { it.copy(settings = newSettings) }
        }
    }

    // ==================== Scroll Mark as Read ====================

    /**
     * Handle scroll-based marking of items as read.
     * Updates UI immediately via DiffHolder, API calls are debounced.
     */
    private fun markItemsAsReadOnScroll(itemIds: List<Long>) {
        if (itemIds.isEmpty()) return

        logger.d { "Marking ${itemIds.size} items as read on scroll" }

        // Update diffMap immediately - UI will react instantly
        readStateDiffHolder.markAsRead(*itemIds.toLongArray())

        // Update local UI state for immediate visual feedback
        _uiState.update { state ->
            val markedCount = itemIds.count { id ->
                state.items.find { it.id == id }?.unread == true
            }
            state.copy(
                items = state.items.map { item ->
                    if (item.id in itemIds && item.unread) {
                        item.copy(unread = false)
                    } else item
                },
                totalUnreadCount = (state.totalUnreadCount - markedCount).coerceAtLeast(0)
            )
        }
    }

    /**
     * Callback invoked by DiffHolder after debounce to commit changes to API.
     * Returns CommitResult indicating which items succeeded/failed.
     */
    private suspend fun commitReadStateChanges(readIds: Set<Long>, unreadIds: Set<Long>): CommitResult {
        val account = currentAccount ?: return CommitResult(
            failedReadIds = readIds,
            failedUnreadIds = unreadIds
        )

        logger.d { "Committing read state changes - Read: ${readIds.size}, Unread: ${unreadIds.size}" }

        val successfulReadIds = mutableSetOf<Long>()
        val failedReadIds = mutableSetOf<Long>()
        val successfulUnreadIds = mutableSetOf<Long>()
        val failedUnreadIds = mutableSetOf<Long>()

        // Mark items as read
        if (readIds.isNotEmpty()) {
            manageNewsItemsUseCase.markMultipleItemsRead(account, readIds.toList()).fold(
                onSuccess = {
                    logger.d { "Successfully marked ${readIds.size} items as read" }
                    successfulReadIds.addAll(readIds)
                },
                onFailure = { error ->
                    logger.e(error) { "Failed to mark items as read" }
                    failedReadIds.addAll(readIds)
                }
            )
        }

        // Mark items as unread
        if (unreadIds.isNotEmpty()) {
            manageNewsItemsUseCase.markMultipleItemsUnread(account, unreadIds.toList()).fold(
                onSuccess = {
                    logger.d { "Successfully marked ${unreadIds.size} items as unread" }
                    successfulUnreadIds.addAll(unreadIds)
                },
                onFailure = { error ->
                    logger.e(error) { "Failed to mark items as unread" }
                    failedUnreadIds.addAll(unreadIds)
                }
            )
        }

        // Refresh feeds to update unread counts after API commit
        if (successfulReadIds.isNotEmpty() || successfulUnreadIds.isNotEmpty()) {
            loadFeeds()
        }

        return CommitResult(
            successfulReadIds = successfulReadIds,
            successfulUnreadIds = successfulUnreadIds,
            failedReadIds = failedReadIds,
            failedUnreadIds = failedUnreadIds
        )
    }

    /**
     * Revert UI state for items that failed to commit to API.
     * This is called by DiffHolder when API calls fail.
     */
    private fun revertUiForFailedChanges(failedReadIds: Set<Long>, failedUnreadIds: Set<Long>) {
        if (failedReadIds.isEmpty() && failedUnreadIds.isEmpty()) return

        logger.w { "Reverting UI for failed changes - Read: ${failedReadIds.size}, Unread: ${failedUnreadIds.size}" }

        _uiState.update { state ->
            val revertedCount = failedReadIds.count { id ->
                state.items.find { it.id == id }?.unread == false
            }
            state.copy(
                items = state.items.map { item ->
                    when {
                        // Failed to mark as read -> revert to unread
                        item.id in failedReadIds -> item.copy(unread = true)
                        // Failed to mark as unread -> revert to read
                        item.id in failedUnreadIds -> item.copy(unread = false)
                        else -> item
                    }
                },
                // Restore unread count for items that failed to mark as read
                totalUnreadCount = state.totalUnreadCount + revertedCount,
                // Show error message to user
                error = "Failed to sync some read states. Will retry automatically."
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Force commit any pending read state changes when ViewModel is cleared
        readStateDiffHolder.dispose()
    }
}
