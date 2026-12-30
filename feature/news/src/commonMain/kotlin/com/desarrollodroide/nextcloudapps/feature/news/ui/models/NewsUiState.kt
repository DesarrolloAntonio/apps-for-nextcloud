package com.desarrollodroide.nextcloudapps.feature.news.ui.models

import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.says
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

    /** There is nothing to show because the server does not have the app. */
    val isAppMissing: Boolean
        get() = feeds.isEmpty() && items.isEmpty() && error.says(UiMessage.APP_NOT_ON_SERVER)

    /** Folders filtered by hideEmptyFolders setting — use this instead of `folders` for display. */
    val visibleFolders: List<NewsFolder> by lazy {
        if (!settings.hideEmptyFolders) folders
        else {
            val feedsByFolder = feeds.groupBy { it.folderId }
            folders.filter { folder -> (feedsByFolder[folder.id] ?: emptyList()).isNotEmpty() }
        }
    }

    /** The feeds outside any folder, which the sidebar has below the folders. */
    val looseFeeds: List<NewsFeed> get() = feeds.filter { it.isLoose }

    /** The feeds as the sidebar has them from top to bottom. */
    val feedsInSidebarOrder: List<NewsFeed> get() = feeds.inSidebarOrder(visibleFolders)

    /** Where the arrow up of the open feed goes, or null if there is nothing to read above. */
    val previousFeed: NewsFeed? get() = selectedFeed?.let { feedsInSidebarOrder.neighbourOf(it.id, step = -1) }

    /** Where the arrow down of the open feed goes, or null if there is nothing to read below. */
    val nextFeed: NewsFeed? get() = selectedFeed?.let { feedsInSidebarOrder.neighbourOf(it.id, step = 1) }

    /** The list is the one of the whole account, and not the one of a feed or a folder. */
    val isWholeAccount: Boolean get() = selectedFeed == null && selectedFolder == null

    /**
     * The filter that the list has on.
     *
     * The one of the whole account is [currentFilter]. A feed or a folder arrive whole, and it is the screen that keeps
     * their filter, [localFilter].
     */
    fun activeFilter(localFilter: NewsFilter): NewsFilter = if (isWholeAccount) currentFilter else localFilter

    /**
     * The articles as the list draws them, in the order of the settings.
     *
     * The ones of the whole account are already filtered, with what has just been read among them. They are not
     * filtered again, or that would go.
     *
     * @param kept what stays in the list of a feed or a folder without passing [localFilter]: see [idsToKeep].
     */
    fun listedItems(localFilter: NewsFilter, kept: Set<Long>): List<NewsItem> =
        (if (isWholeAccount) items else items.passing(localFilter, kept)).inOrder(settings.sortOption)

    /**
     * What will have to stay in the list of a feed or a folder even if it stops passing [localFilter], or the list
     * would shrink under the finger on reading: whatever passes it now, and what was [kept] already.
     *
     * It has to be asked each time the articles change. On refreshing, on changing the filter and on going somewhere
     * else it starts again, with nothing kept.
     */
    fun idsToKeep(localFilter: NewsFilter, kept: Set<Long>): Set<Long> =
        if (isWholeAccount || localFilter == NewsFilter.ALL) {
            emptySet()
        } else {
            items.passing(localFilter).mapTo(kept.toMutableSet()) { it.id }
        }

    /** How many articles there are to read where the list is, whatever its filter. */
    val unreadInList: Int get() = if (isWholeAccount) totalUnreadCount else items.count { it.unread }

    /** How many starred articles there are where the list is, whatever its filter. */
    val starredInList: Int get() = if (isWholeAccount) totalStarredCount else items.count { it.starred }

    /** How far "Mark all as read" reaches from here. The narrowest first: a search inside a feed is not the feed. */
    val markAllScope: MarkAllScope
        get() = when {
            searchQuery.isNotBlank() -> MarkAllScope.SEARCH
            currentFilter == NewsFilter.STARRED -> MarkAllScope.STARRED
            selectedFeed != null -> MarkAllScope.FEED
            selectedFolder != null -> MarkAllScope.FOLDER
            else -> MarkAllScope.ACCOUNT
        }

    /**
     * What "Mark all as read" asks the ViewModel for, which is what [markAllScope] says. Null if there is no article.
     *
     * A feed, a folder and the account are marked up to the newest article that has arrived: the ones that the server
     * gets in the meantime have not been seen.
     */
    fun markAllRead(): NewsUiAction? {
        val newestId = items.maxOfOrNull { it.id } ?: return null
        return when (markAllScope) {
            MarkAllScope.SEARCH, MarkAllScope.STARRED ->
                NewsUiAction.MarkItemsRead(items.filter { it.unread }.map { it.id })
            MarkAllScope.FEED -> selectedFeed?.let { NewsUiAction.MarkFeedRead(it.id, newestId) }
            MarkAllScope.FOLDER -> selectedFolder?.let { NewsUiAction.MarkFolderRead(it.id, newestId) }
            MarkAllScope.ACCOUNT -> NewsUiAction.MarkAllRead(newestId)
        }
    }

    /** What the row of [item] says apart from its title. Swift reaches [ArticlePreview] through here. */
    fun previewOf(item: NewsItem): ArticlePreview = ArticlePreview(item)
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
