package com.desarrollodroide.nextcloudapps.feature.news.ui.models

import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

data class NewsUiState(
    val folders: List<NewsFolder> = emptyList(),
    val feeds: List<NewsFeed> = emptyList(),
    val items: List<NewsItem> = emptyList(),
    val selectedFeed: NewsFeed? = null,
    val selectedFolder: NewsFolder? = null,
    val selectedItem: NewsItem? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val currentFilter: NewsFilter = NewsFilter.ALL,
    /**
     * The article list is on screen.
     *
     * It tells apart the **All** filter the user picks inside the list (which has to show the whole
     * account) from the default `ALL` of the entry screen, where only the feeds are visible and
     * loading every article with its body would waste memory.
     */
    val articlesPaneVisible: Boolean = false,
    val totalUnreadCount: Int = 0,
    val totalStarredCount: Int = 0,
    val settings: NewsSettings = NewsSettings(),
    /**
     * Sticky IDs: Items that were unread/starred when filter was applied.
     * These items remain visible even after state changes, until next refresh.
     * This prevents items from disappearing during scroll-mark-as-read.
     */
    val stickyUnreadIds: Set<Long> = emptySet(),
    val stickyStarredIds: Set<Long> = emptySet(),
    /**
     * Search result counts by feed ID.
     * Only populated when searchQuery is not blank.
     * Used to update feed badges during search.
     */
    val searchResultCountByFeed: Map<Long, Int> = emptyMap(),
    /**
     * Total search results count (all matching articles).
     * Only populated when searchQuery is not blank.
     */
    val searchResultTotalCount: Int = 0,
    /**
     * Search results count for unread articles only.
     * Only populated when searchQuery is not blank.
     */
    val searchResultUnreadCount: Int = 0,
    /**
     * Search results count for starred articles only.
     * Only populated when searchQuery is not blank.
     */
    val searchResultStarredCount: Int = 0,
    /**
     * Number of items with pending sync status (PENDING_READ, PENDING_UNREAD, etc.).
     * When > 0, a sync button is shown in the TopAppBar.
     */
    val pendingSyncCount: Int = 0,
    /**
     * Whether a push sync is currently in progress.
     */
    val isSyncing: Boolean = false,
    /**
     * Progress of initial sync (first load / after logout).
     * null = not in initial sync, 0+ = number of articles synced so far.
     */
    val initialSyncProgress: Int? = null
) {
    /** Folders filtered by hideEmptyFolders setting — use this instead of `folders` for display. */
    val visibleFolders: List<NewsFolder> by lazy {
        if (!settings.hideEmptyFolders) folders
        else {
            val feedsByFolder = feeds.groupBy { it.folderId }
            folders.filter { folder -> (feedsByFolder[folder.id] ?: emptyList()).isNotEmpty() }
        }
    }
}

enum class NewsFilter {
    ALL,
    UNREAD,
    STARRED
}

sealed class NewsUiAction {
    data object Refresh : NewsUiAction()
    data object ClearError : NewsUiAction()
    data class SelectFeed(val feed: NewsFeed) : NewsUiAction()
    data class SelectFolder(val folder: NewsFolder) : NewsUiAction()
    data class SelectItem(val item: NewsItem) : NewsUiAction()
    data class ToggleItemRead(val itemId: Long, val isCurrentlyRead: Boolean) : NewsUiAction()
    data class ToggleItemStarred(val itemId: Long, val isCurrentlyStarred: Boolean) : NewsUiAction()
    data class MarkAllRead(val newestItemId: Long) : NewsUiAction()
    data class MarkFeedRead(val feedId: Long, val newestItemId: Long) : NewsUiAction()

    /**
     * "Mark all as read" with a FOLDER selected.
     *
     * Without this action both platforms fell back to [MarkAllRead], which cuts by id over the
     * **whole account**. Marking a folder of 20 articles would have marked everything as read, and
     * the unread state cannot be recovered.
     */
    data class MarkFolderRead(val folderId: Long, val newestItemId: Long) : NewsUiAction()

    /**
     * "Mark all as read" in a view with **no feed or folder** but filtered: *Starred* or a search.
     *
     * It used to fall back to [MarkAllRead], which cuts by id over the whole account, while the dialog
     * promised "every article in "Starred"". The scope is now the list that is on screen.
     */
    data class MarkItemsRead(val itemIds: List<Long>) : NewsUiAction()

    /** The article list was opened or closed. */
    data class SetArticlesPaneVisible(val visible: Boolean) : NewsUiAction()
    data class UpdateSearchQuery(val query: String) : NewsUiAction()
    data class UpdateFilter(val filter: NewsFilter) : NewsUiAction()
    data class CreateFeed(val url: String, val folderId: Long?) : NewsUiAction()
    data class DeleteFeed(val feedId: Long) : NewsUiAction()
    data class RenameFeed(val feedId: Long, val newTitle: String) : NewsUiAction()
    /** Move a feed to a folder; `folderId = null` moves it to the root. */
    data class MoveFeed(val feedId: Long, val folderId: Long?) : NewsUiAction()
    data class CreateFolder(val name: String) : NewsUiAction()
    data class DeleteFolder(val folderId: Long) : NewsUiAction()
    data class RenameFolder(val folderId: Long, val newName: String) : NewsUiAction()
    data object ClearSelection : NewsUiAction()
    data class UpdateSettings(val settings: NewsSettings) : NewsUiAction()
    data class MarkItemsAsReadOnScroll(val itemIds: List<Long>) : NewsUiAction()
    data object SyncPendingChanges : NewsUiAction()
    /** Called when the News screen becomes visible again (e.g., navigating back from Home). */
    data object OnScreenResumed : NewsUiAction()
}
