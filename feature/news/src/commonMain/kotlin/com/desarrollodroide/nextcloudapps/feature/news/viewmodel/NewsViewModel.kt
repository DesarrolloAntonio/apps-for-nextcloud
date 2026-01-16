package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.news.*
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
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
    private val sessionUseCase: SessionUseCase
) : ViewModel() {

    private val logger = Logger.withTag("NewsViewModel")

    private val _uiState = MutableStateFlow(NewsUiState())
    val uiState: StateFlow<NewsUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null

    init {
        loadCurrentAccount()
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
            _uiState.update { it.copy(isRefreshing = true, error = null) }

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

            val result = when (_uiState.value.currentFilter) {
                NewsFilter.ALL -> {
                    val selectedFeed = _uiState.value.selectedFeed
                    val selectedFolder = _uiState.value.selectedFolder
                    when {
                        selectedFeed != null -> getNewsItemsUseCase.getFeedItems(account, selectedFeed.id)
                        selectedFolder != null -> getNewsItemsUseCase.getFolderItems(account, selectedFolder.id)
                        else -> getNewsItemsUseCase(account)
                    }
                }
                NewsFilter.UNREAD -> getNewsItemsUseCase.getUnreadItems(account)
                NewsFilter.STARRED -> getNewsItemsUseCase.getStarredItems(account)
            }

            result.fold(
                onSuccess = { items ->
                    val filteredItems = filterItems(items)
                    val starredCount = items.count { it.starred }
                    _uiState.update {
                        it.copy(
                            items = filteredItems,
                            isLoading = false,
                            totalStarredCount = starredCount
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
                currentFilter = NewsFilter.ALL
            )
        }
        loadItems()
    }

    private fun selectFolder(folder: NewsFolder) {
        _uiState.update {
            it.copy(
                selectedFolder = folder,
                selectedFeed = null,
                currentFilter = NewsFilter.ALL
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
        if (query.isEmpty() || query.length >= 2) {
            loadItems()
        }
    }

    private fun updateFilter(filter: NewsFilter) {
        _uiState.update {
            it.copy(
                currentFilter = filter,
                selectedFeed = null,
                selectedFolder = null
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
}
