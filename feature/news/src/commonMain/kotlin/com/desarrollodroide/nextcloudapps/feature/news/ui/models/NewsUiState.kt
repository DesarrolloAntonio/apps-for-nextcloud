package com.desarrollodroide.nextcloudapps.feature.news.ui.models

import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text

data class NewsUiState(
    val folders: List<NewsFolder> = emptyList(),
    val feeds: List<NewsFeed> = emptyList(),
    val items: List<NewsItem> = emptyList(),
    val selectedFeed: NewsFeed? = null,
    val selectedFolder: NewsFolder? = null,
    val selectedItem: NewsItem? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: UiText? = null,
    /** The last sync could not reach the server, so what is on screen is what was stored before. */
    val showingSavedArticles: Boolean = false,
    val searchQuery: String = "",
    val currentFilter: NewsFilter = NewsFilter.ALL,
    /**
     * The article list, or an article opened from it, is on screen.
     *
     * It tells apart the **All** filter the user picks inside the list (which has to show the whole
     * account) from the default `ALL` of the entry screen, where only the feeds are visible and
     * loading every article with its body would waste memory.
     */
    val articlesPaneVisible: Boolean = false,
    val totalUnreadCount: Int = 0,
    val totalStarredCount: Int = 0,
    val settings: NewsSettings = NewsSettings(),
    val stickyStarredIds: Set<Long> = emptySet(),
    /**
     * Search result counts by feed ID.
     * Only populated when searchQuery is not blank.
     * Used to update feed badges during search.
     */
    val searchResultCountByFeed: Map<Long, Int> = emptyMap(),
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
    /** What the screen has to tell: an [error], or that the articles may be old. */
    val notice: UiText?
        get() = error ?: UiMessage.SHOWING_SAVED_ARTICLES.text().takeIf { showingSavedArticles }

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
     * "Mark all as read" with a FOLDER selected. [MarkAllRead] cuts by id over the **whole account**, and the
     * unread state cannot be recovered.
     */
    data class MarkFolderRead(val folderId: Long, val newestItemId: Long) : NewsUiAction()

    /**
     * "Mark all as read" in a view with **no feed or folder** but filtered: *Starred* or a search. The scope is the
     * list on screen, as the dialog says, and not the whole account of [MarkAllRead].
     */
    data class MarkItemsRead(val itemIds: List<Long>) : NewsUiAction()

    /** The article list, or an article opened from it, is on screen. */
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
    data class UpdateSettings(val settings: NewsSettings) : NewsUiAction()
    data class MarkItemsAsReadOnScroll(val itemIds: List<Long>) : NewsUiAction()
    data object SyncPendingChanges : NewsUiAction()
    /** Called when the News screen becomes visible again (e.g., navigating back from Home). */
    data object OnScreenResumed : NewsUiAction()
    /** Where the user was before the system killed the app. */
    data class RestorePlace(
        val feedId: Long?,
        val folderId: Long?,
        val filter: NewsFilter,
        val itemId: Long?
    ) : NewsUiAction()
}

/** A sync that failed: trying again makes sense. */
fun UiText.isSyncFailure(): Boolean = this is UiText.Of && (
    message == UiMessage.SHOWING_SAVED_ARTICLES || message == UiMessage.NEWS_NOT_SYNCED ||
        args.firstOrNull() == UiMessage.NEWS_NOT_SYNCED.text()
    )
