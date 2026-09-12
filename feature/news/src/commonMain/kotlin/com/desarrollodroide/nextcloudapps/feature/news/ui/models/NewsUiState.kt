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
     * La lista de artículos está a la vista (QA-A4-05).
     *
     * Hace falta para distinguir el filtro **All** elegido por el usuario dentro de la lista —que
     * tiene que enseñar la cuenta entera— del `ALL` por defecto de la pantalla de entrada, donde
     * sólo se ven los feeds y cargar todos los artículos con su cuerpo sería tirar memoria.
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
     * «Marcar todo como leído» con una CARPETA seleccionada.
     *
     * Existía el hueco: sin esta acción, las dos plataformas caían en [MarkAllRead], que corta por
     * id sobre **toda la cuenta**. Marcar una carpeta de 20 artículos dejaba leída la cuenta entera,
     * y el estado de no-leído no se puede recuperar.
     */
    data class MarkFolderRead(val folderId: Long, val newestItemId: Long) : NewsUiAction()

    /**
     * «Marcar todo como leído» en una vista **sin feed ni carpeta** pero filtrada: *Starred* o una
     * búsqueda.
     *
     * QA-A4-01: ahí se caía en [MarkAllRead], que corta por id sobre toda la cuenta, mientras el
     * diálogo prometía «every article in "Starred"». El alcance ahora es la lista que se ve.
     */
    data class MarkItemsRead(val itemIds: List<Long>) : NewsUiAction()

    /** La lista de artículos se ha abierto o cerrado (QA-A4-05). */
    data class SetArticlesPaneVisible(val visible: Boolean) : NewsUiAction()
    data class UpdateSearchQuery(val query: String) : NewsUiAction()
    data class UpdateFilter(val filter: NewsFilter) : NewsUiAction()
    data class CreateFeed(val url: String, val folderId: Long?) : NewsUiAction()
    data class DeleteFeed(val feedId: Long) : NewsUiAction()
    data class RenameFeed(val feedId: Long, val newTitle: String) : NewsUiAction()
    /** Mover un feed a una carpeta; `folderId = null` lo saca a la raíz. */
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
