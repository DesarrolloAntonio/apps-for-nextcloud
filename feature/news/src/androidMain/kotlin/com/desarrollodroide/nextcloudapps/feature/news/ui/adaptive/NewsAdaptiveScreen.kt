package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import android.content.Intent
import android.os.Parcel
import android.os.Parcelable
import androidx.activity.compose.BackHandler
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Represents the content shown in the detail pane.
 * Must be Parcelable to work with NavigableListDetailPaneScaffold's state saving.
 */
sealed class NewsDetailPaneContent : Parcelable {

    /**
     * Shows articles list (from a feed, folder, or filter)
     */
    data class ArticlesList(
        val feedId: Long? = null,
        val folderId: Long? = null,
        val filter: NewsFilter = NewsFilter.UNREAD
    ) : NewsDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(0) // Type indicator
            parcel.writeLong(feedId ?: -1)
            parcel.writeLong(folderId ?: -1)
            parcel.writeString(filter.name)
        }

        override fun describeContents(): Int = 0
    }

    /**
     * Shows article detail
     */
    data class ArticleDetail(val itemId: Long) : NewsDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(1) // Type indicator
            parcel.writeLong(itemId)
        }

        override fun describeContents(): Int = 0
    }

    /**
     * Shows settings screen
     */
    data object Settings : NewsDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(2) // Type indicator
        }

        override fun describeContents(): Int = 0
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<NewsDetailPaneContent> = object : Parcelable.Creator<NewsDetailPaneContent> {
            override fun createFromParcel(parcel: Parcel): NewsDetailPaneContent {
                return when (parcel.readInt()) {
                    0 -> {
                        val feedId = parcel.readLong().takeIf { it != -1L }
                        val folderId = parcel.readLong().takeIf { it != -1L }
                        val filter = NewsFilter.valueOf(parcel.readString() ?: "UNREAD")
                        ArticlesList(feedId, folderId, filter)
                    }
                    1 -> ArticleDetail(parcel.readLong())
                    2 -> Settings
                    else -> throw IllegalArgumentException("Unknown NewsDetailPaneContent type")
                }
            }

            override fun newArray(size: Int): Array<NewsDetailPaneContent?> = arrayOfNulls(size)
        }
    }
}

/**
 * Adaptive screen for News that provides a list-detail layout on tablets.
 * - Left pane: Feeds/folders list
 * - Right pane: Articles list or Article detail
 *
 * On phones/compact screens, Material 3 Adaptive automatically handles
 * full-screen navigation between list and detail.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun NewsAdaptiveScreen(
    viewModel: NewsViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val paneContext = LocalContext.current

    // Get current window adaptive info for proper scaffold directive calculation
    val windowAdaptiveInfo = currentWindowAdaptiveInfo()

    // Navigator for the list-detail scaffold with explicit scaffold directive
    // This ensures the scaffold correctly calculates single vs dual pane mode
    val navigator = rememberListDetailPaneScaffoldNavigator<NewsDetailPaneContent>(
        scaffoldDirective = calculatePaneScaffoldDirective(windowAdaptiveInfo)
    )
    val scope = rememberCoroutineScope()

    // Keyboard guard: panes pre-compose on phones, so a pane-level clear fires
    // while still hidden and the search field grabs focus when the user
    // navigates into the pane. Re-clear on every pane change instead.
    // Check if we're in expanded mode (tablet) where both panes are visible
    // Use WindowSizeClass directly instead of scaffoldValue to avoid state inconsistencies
    // EXPANDED breakpoint is 840dp — only truly wide windows (tablet landscape,
    // desktop) use dual pane. Tablet portrait (~800dp) stays single-pane so we
    // don't auto-jump straight to the detail. Matches the two-pane threshold of
    // the default calculatePaneScaffoldDirective.
    val isExpanded = windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

    // State for expanded folders
    var expandedFolders by rememberSaveable { mutableStateOf(setOf<Long>()) }

    // Settings from ViewModel (persisted with DataStore/preferences)
    val settings = uiState.settings

    // Sort state - derive from settings
    var currentSortOption by rememberSaveable(settings.sortOption) { mutableStateOf(settings.sortOption) }

    // Articles list scroll state — hoisted here so it survives detail pane content changes
    val articlesListState = rememberLazyListState()

    // Scroll articles list to top when the feed/folder/global filter actually changes.
    // Placed in this stable parent (which never exits composition) so snapshotFlow correctly
    // observes uiState State<T> changes. Inside NewsArticlesPaneContent this wouldn't work:
    // that composable is destroyed and recreated when navigating to/from article detail,
    // and parameters (not State<T>) aren't observed by snapshotFlow.
    LaunchedEffect(Unit) {
        snapshotFlow {
            Triple(uiState.selectedFeed?.id, uiState.selectedFolder?.id, uiState.currentFilter)
        }
            .drop(1) // Skip the initial emission
            .collect {
                articlesListState.scrollToItem(0)
            }
    }

    // Feeds list scroll state — for auto-scrolling sidebar on feed change
    val feedsListState = rememberLazyListState()

    // Track feed ID to scroll to — only set by arrow navigation, not initial selection
    var scrollToFeedId by remember { mutableStateOf<Long?>(null) }

    // Auto-scroll feeds sidebar when navigating with arrows (tablet only)
    // Uses the same keys as LazyColumn items: "folder_{id}" and "feed_{id}"
    LaunchedEffect(scrollToFeedId) {
        val feedId = scrollToFeedId ?: return@LaunchedEffect
        if (!isExpanded) return@LaunchedEffect

        val feed = uiState.feeds.find { it.id == feedId } ?: return@LaunchedEffect
        val folderId = feed.folderId
        val targetKey = if (folderId != null && folderId != 0L) "folder_$folderId" else "feed_$feedId"

        // Find item index matching the target key among currently laid-out items
        val targetItem = feedsListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == targetKey }
        if (targetItem != null) {
            feedsListState.animateScrollToItem(targetItem.index)
        } else {
            // Item is off-screen — compute index from data structure
            // LazyColumn layout: search(1) + header(1) + unread(1) + starred(1) = 4 fixed items
            var index = 4
            if (uiState.visibleFolders.isNotEmpty()) {
                index++ // "Folders" header
                if (folderId != null && folderId != 0L) {
                    val fi = uiState.visibleFolders.indexOfFirst { it.id == folderId }
                    if (fi >= 0) { feedsListState.animateScrollToItem(index + fi); return@LaunchedEffect }
                }
                index += uiState.visibleFolders.size
            }
            val rootFeeds = uiState.feeds.filter { it.folderId == null || it.folderId == 0L }
            if (rootFeeds.isNotEmpty()) {
                index++ // "Feeds" header
                val fi = rootFeeds.indexOfFirst { it.id == feedId }
                if (fi >= 0) { feedsListState.animateScrollToItem(index + fi) }
            }
        }
    }

    // Sorted items based on current sort option
    val sortedItems = remember(uiState.items, currentSortOption) {
        when (currentSortOption) {
            NewsSortOption.NEWEST_FIRST -> uiState.items.sortedByDescending { it.pubDate ?: 0L }
            NewsSortOption.OLDEST_FIRST -> uiState.items.sortedBy { it.pubDate ?: 0L }
        }
    }

    // Within-feed/folder filter, hoisted from NewsArticlesPaneContent (same reset
    // keys) so the ArticleDetail prev/next below can navigate over exactly the
    // list the articles pane displays.
    var feedLocalFilter by rememberSaveable(uiState.selectedFeed?.id, uiState.selectedFolder?.id) {
        mutableStateOf(NewsFilter.ALL)
    }
    val activeArticlesFilter =
        if (uiState.selectedFeed != null || uiState.selectedFolder != null) feedLocalFilter
        else uiState.currentFilter
    // In the GLOBAL view the ViewModel has already filtered (and it also re-adds what was just
    // read so the list does not shrink under the finger), so filtering again here undid exactly
    // that. The local filter only rules inside a feed or a folder, where the ViewModel brings
    // everything.
    val hasFeedOrFolder = uiState.selectedFeed != null || uiState.selectedFolder != null
    val displayedItems = remember(sortedItems, activeArticlesFilter, hasFeedOrFolder) {
        if (!hasFeedOrFolder) {
            sortedItems
        } else {
            when (activeArticlesFilter) {
                NewsFilter.ALL -> sortedItems
                NewsFilter.UNREAD -> sortedItems.filter { it.unread }
                NewsFilter.STARRED -> sortedItems.filter { it.starred }
            }
        }
    }

    // With "All", the ViewModel only loads the articles of the whole account while they are needed: the entry screen
    // only shows the feeds. An open article needs them too, for its arrows and for the list behind it.
    val showsArticles = navigator.currentDestination?.contentKey.let {
        it is NewsDetailPaneContent.ArticlesList || it is NewsDetailPaneContent.ArticleDetail
    }
    DisposableEffect(showsArticles) {
        viewModel.onAction(NewsUiAction.SetArticlesPaneVisible(showsArticles))
        onDispose { viewModel.onAction(NewsUiAction.SetArticlesPaneVisible(false)) }
    }

    // The scaffold remembers its destination when the system kills the app, and the ViewModel starts from scratch: the
    // pane would come back empty. What was selected is saved here and asked for again as soon as there are feeds.
    var place by rememberSaveable { mutableStateOf<NewsDetailPaneContent.ArticlesList?>(null) }
    var placeRestored by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.feeds, uiState.selectedFeed?.id, uiState.selectedFolder?.id, uiState.currentFilter) {
        if (!placeRestored) {
            if (uiState.feeds.isEmpty()) return@LaunchedEffect
            placeRestored = true
            val destination = navigator.currentDestination?.contentKey
            val saved = place
            if (destination != null && saved != null) {
                viewModel.onAction(
                    NewsUiAction.RestorePlace(
                        feedId = saved.feedId,
                        folderId = saved.folderId,
                        filter = saved.filter,
                        itemId = (destination as? NewsDetailPaneContent.ArticleDetail)?.itemId
                    )
                )
                return@LaunchedEffect
            }
        }
        place = NewsDetailPaneContent.ArticlesList(
            feedId = uiState.selectedFeed?.id,
            folderId = uiState.selectedFolder?.id,
            filter = uiState.currentFilter
        )
    }

    // Auto-select first feed with unread articles when data finishes loading (expanded mode)
    //
    // `rememberSaveable`, not `remember`. Rotating recreates the Activity (the manifest does not
    // declare `configChanges`), so with `remember` this went back to false and the auto-selection
    // repeated: it took away the open article (on returning to landscape the right pane was no
    // longer the article but a list) and, with a global filter set, it picked a feed and reset
    // the filter.
    var hasAutoSelected by rememberSaveable { mutableStateOf(false) }
    // Nor when the user is already looking at something. In portrait the phone has one pane and
    // in landscape two, so rotating crosses to expanded FOR THE FIRST TIME with `hasAutoSelected`
    // still false: the auto-selection took away the open article and the active filter (seen on
    // tablet and phone). The case of a chosen feed or folder was already stopped by the ViewModel.
    LaunchedEffect(isExpanded, uiState.isLoading, uiState.feeds) {
        if (isExpanded && !hasAutoSelected && !uiState.isLoading && uiState.feeds.isNotEmpty()) {
            hasAutoSelected = true
            // Look at the pane's own destination, not the ViewModel state: the ViewModel is a Koin
            // `single` and keeps the last selection even if you leave to Home, so with it
            // auto-selection stopped happening on re-entry. The destination survives rotation and
            // starts empty on a new entry, which is exactly the difference we need.
            if (navigator.currentDestination?.contentKey != null) return@LaunchedEffect
            val feed = viewModel.autoSelectFirstUnreadFeed()
            if (feed != null) {
                // Expand the parent folder so the selected feed is visible
                feed.folderId?.let { folderId ->
                    expandedFolders = expandedFolders + folderId
                }
                navigator.navigateTo(
                    ListDetailPaneScaffoldRole.Detail,
                    NewsDetailPaneContent.ArticlesList(feedId = feed.id)
                )
            } else {
                // No unread feeds — show Unread filter (empty state)
                navigator.navigateTo(
                    ListDetailPaneScaffoldRole.Detail,
                    NewsDetailPaneContent.ArticlesList(filter = NewsFilter.UNREAD)
                )
            }
        }
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopUntilScaffoldValueChange,
        listPane = {
            AnimatedPane {
                NewsFeedsPaneContent(
                    error = uiState.error,
                    onDismissError = { viewModel.onAction(NewsUiAction.ClearError) },
                    folders = uiState.visibleFolders,
                    // The destination pickers use all of them, not just the visible ones.
                    allFolders = uiState.folders,
                    feeds = uiState.feeds,
                    selectedFeed = if (isExpanded) uiState.selectedFeed else null,
                    selectedFolder = if (isExpanded) uiState.selectedFolder else null,
                    currentFilter = uiState.currentFilter,
                    totalUnreadCount = uiState.totalUnreadCount,
                    totalStarredCount = uiState.totalStarredCount,
                    isLoading = uiState.isLoading,
                    isRefreshing = uiState.isRefreshing,
                    expandedFolders = expandedFolders,
                    isExpanded = isExpanded,
                    searchQuery = uiState.searchQuery,
                    onSearchQueryChange = { query ->
                        viewModel.onAction(NewsUiAction.UpdateSearchQuery(query))
                    },
                    searchResultCountByFeed = uiState.searchResultCountByFeed,
                    searchResultUnreadCount = uiState.searchResultUnreadCount,
                    searchResultStarredCount = uiState.searchResultStarredCount,
                    onFeedClick = { feed ->
                        viewModel.onAction(NewsUiAction.SelectFeed(feed))
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                NewsDetailPaneContent.ArticlesList(feedId = feed.id)
                            )
                        }
                    },
                    onFolderClick = { folder ->
                        viewModel.onAction(NewsUiAction.SelectFolder(folder))
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                NewsDetailPaneContent.ArticlesList(folderId = folder.id)
                            )
                        }
                    },
                    onUnreadClick = {
                        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                NewsDetailPaneContent.ArticlesList(filter = NewsFilter.UNREAD)
                            )
                        }
                    },
                    onStarredClick = {
                        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.STARRED))
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                NewsDetailPaneContent.ArticlesList(filter = NewsFilter.STARRED)
                            )
                        }
                    },
                    onRefresh = { viewModel.onAction(NewsUiAction.Refresh) },
                    onToggleFolderExpand = { folderId ->
                        expandedFolders = if (expandedFolders.contains(folderId)) {
                            expandedFolders - folderId
                        } else {
                            expandedFolders + folderId
                        }
                    },
                    onBackClick = onBackClick,
                    onSettingsClick = {
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                NewsDetailPaneContent.Settings
                            )
                        }
                    },
                    onCreateFeed = { url, folderId ->
                        viewModel.onAction(NewsUiAction.CreateFeed(url, folderId))
                    },
                    onCreateFolder = { name ->
                        viewModel.onAction(NewsUiAction.CreateFolder(name))
                    },
                    pendingSyncCount = uiState.pendingSyncCount,
                    isSyncing = uiState.isSyncing,
                    onSyncClick = {
                        viewModel.onAction(NewsUiAction.SyncPendingChanges)
                    },
                    onRenameFolder = { folderId, newName ->
                        viewModel.onAction(NewsUiAction.RenameFolder(folderId, newName))
                    },
                    onDeleteFolder = { folderId ->
                        viewModel.onAction(NewsUiAction.DeleteFolder(folderId))
                    },
                    onRenameFeed = { feedId, newTitle ->
                        viewModel.onAction(NewsUiAction.RenameFeed(feedId, newTitle))
                    },
                    onMoveFeed = { feedId, folderId ->
                        viewModel.onAction(NewsUiAction.MoveFeed(feedId, folderId))
                    },
                    onDeleteFeed = { feedId ->
                        viewModel.onAction(NewsUiAction.DeleteFeed(feedId))
                    },
                    folderTapBehavior = settings.folderTapBehavior,
                    initialSyncProgress = uiState.initialSyncProgress,
                    showRefreshIndicator = !isExpanded,
                    feedsListState = feedsListState
                )
            }
        },
        detailPane = {
            AnimatedPane {
                when (val content = navigator.currentDestination?.contentKey) {
                    is NewsDetailPaneContent.ArticlesList -> {
                        NewsArticlesPaneContent(
                            items = sortedItems,
                            feeds = uiState.feeds,
                            folders = uiState.folders,
                            selectedFeed = uiState.selectedFeed,
                            selectedFolder = uiState.selectedFolder,
                            selectedItem = if (isExpanded) uiState.selectedItem else null,
                            currentFilter = uiState.currentFilter,
                            localFilter = feedLocalFilter,
                            onLocalFilterChange = { feedLocalFilter = it },
                            currentSortOption = currentSortOption,
                            totalUnreadCount = uiState.totalUnreadCount,
                            totalStarredCount = uiState.totalStarredCount,
                            isLoading = uiState.isLoading,
                            isRefreshing = uiState.isRefreshing,
                            settings = settings,
                            searchQuery = uiState.searchQuery,
                            articlesListState = articlesListState,
                            // The sync button is also inside the feed, as on iOS.
                            pendingSyncCount = uiState.pendingSyncCount,
                            isSyncing = uiState.isSyncing,
                            onSyncPendingChanges = {
                                viewModel.onAction(NewsUiAction.SyncPendingChanges)
                            },
                            onItemClick = { item ->
                                viewModel.onAction(NewsUiAction.SelectItem(item))
                                scope.launch {
                                    navigator.navigateTo(
                                        ListDetailPaneScaffoldRole.Detail,
                                        NewsDetailPaneContent.ArticleDetail(item.id)
                                    )
                                }
                            },
                            onToggleItemRead = { itemId, isRead ->
                                viewModel.onAction(NewsUiAction.ToggleItemRead(itemId, isRead))
                            },
                            onToggleItemStarred = { itemId, isStarred ->
                                viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId, isStarred))
                            },
                            // The gesture was set (and is offered in the swipe settings), the card drew its blue
                            // background… and the callback was empty: nothing happened. Same share as Bookmarks.
                            onShareItem = { item ->
                                val shareUrl = item.url
                                if (!shareUrl.isNullOrBlank()) {
                                    val envio = Intent(Intent.ACTION_SEND).apply {
                                        putExtra(Intent.EXTRA_TEXT, shareUrl)
                                        putExtra(Intent.EXTRA_SUBJECT, item.title)
                                        type = "text/plain"
                                    }
                                    paneContext.startActivity(Intent.createChooser(envio, null))
                                }
                            },
                            onMarkAllRead = {
                                val newestId = sortedItems.maxOfOrNull { it.id }
                                if (newestId != null) {
                                    // Mark only the current feed as read, not all feeds
                                    // The folder branch used to fall into MarkAllRead, which cuts by id over the WHOLE
                                    // account: marking a folder of 20 articles marked the entire account as read,
                                    // with no undo.
                                    val selectedFeed = uiState.selectedFeed
                                    val selectedFolder = uiState.selectedFolder
                                    // In *Starred* with a search active there is no feed or folder either, so this also
                                    // fell into MarkAllRead (the whole account) while the dialog promised
                                    // «every article in "Starred"». The scope there is the list being viewed.
                                    val filteredViewWithoutFeed =
                                        uiState.currentFilter == NewsFilter.STARRED ||
                                            uiState.searchQuery.isNotBlank()
                                    when {
                                        selectedFeed != null ->
                                            viewModel.onAction(
                                                NewsUiAction.MarkFeedRead(selectedFeed.id, newestId)
                                            )
                                        selectedFolder != null ->
                                            viewModel.onAction(
                                                NewsUiAction.MarkFolderRead(selectedFolder.id, newestId)
                                            )
                                        filteredViewWithoutFeed ->
                                            viewModel.onAction(
                                                NewsUiAction.MarkItemsRead(
                                                    sortedItems.filter { it.unread }.map { it.id }
                                                )
                                            )
                                        else ->
                                            viewModel.onAction(NewsUiAction.MarkAllRead(newestId))
                                    }
                                }
                            },
                            onRefresh = { viewModel.onAction(NewsUiAction.Refresh) },
                            error = uiState.error,
                            onDismissError = { viewModel.onAction(NewsUiAction.ClearError) },
                            onFilterChange = { filter ->
                                viewModel.onAction(NewsUiAction.UpdateFilter(filter))
                            },
                            onSortChange = { sortOption ->
                                currentSortOption = sortOption
                            },
                            onScrollMarkAsRead = { itemIds ->
                                viewModel.onAction(NewsUiAction.MarkItemsAsReadOnScroll(itemIds))
                            },
                            onBackClick = if (isExpanded) null else {
                                { scope.launch { navigator.navigateBack(BackNavigationBehavior.PopUntilScaffoldValueChange) } }
                            },
                            onFeedChange = { feed ->
                                viewModel.onAction(NewsUiAction.SelectFeed(feed))
                                // Auto-expand parent folder in sidebar
                                feed.folderId?.let { folderId ->
                                    expandedFolders = expandedFolders + folderId
                                }
                                // Trigger sidebar scroll (only for arrow navigation)
                                scrollToFeedId = feed.id
                            }
                        )
                    }

                    is NewsDetailPaneContent.ArticleDetail -> {
                        // System Back does the same as the arrow. Without this the scaffold's
                        // `PopUntilScaffoldValueChange` handled it, and since the list and the article are both
                        // «detail» it removed both: on phone it went back to the feeds bar and on a landscape
                        // tablet it left News. Disabled when there is nothing behind, so it does not swallow Back.
                        BackHandler(enabled = navigator.canNavigateBack(BackNavigationBehavior.PopLatest)) {
                            scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) }
                        }
                        val item = uiState.selectedItem ?: uiState.items.find { it.id == content.itemId }
                        val feed = item?.let { uiState.feeds.find { f -> f.id == it.feedId } }

                        if (item != null) {
                            // Navigate over the exact list the articles pane shows
                            // (sorted + filtered). If this article just dropped out
                            // of it (e.g. marked read under the UNREAD filter), fall
                            // back to the sorted list so the arrows keep working.
                            val navItems =
                                if (displayedItems.any { it.id == item.id }) displayedItems
                                else sortedItems
                            val currentIndex = navItems.indexOfFirst { it.id == item.id }
                            val hasPrevious = currentIndex > 0
                            val hasNext = currentIndex >= 0 && currentIndex < navItems.size - 1

                            // Another article starts from the top.
                            key(item.id) { ArticleDetailPane(
                                item = item,
                                feedTitle = feed?.title,
                                onToggleRead = {
                                    viewModel.onAction(NewsUiAction.ToggleItemRead(item.id, !item.unread))
                                },
                                onToggleStarred = {
                                    viewModel.onAction(NewsUiAction.ToggleItemStarred(item.id, item.starred))
                                },
                                // Always show back button for article detail
                                onBackClick = {
                                    scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) }
                                },
                                hasPreviousItem = hasPrevious,
                                hasNextItem = hasNext,
                                onPreviousItem = {
                                    if (hasPrevious) {
                                        val prevItem = navItems[currentIndex - 1]
                                        viewModel.onAction(NewsUiAction.SelectItem(prevItem))
                                    }
                                },
                                onNextItem = {
                                    if (hasNext) {
                                        val nextItem = navItems[currentIndex + 1]
                                        viewModel.onAction(NewsUiAction.SelectItem(nextItem))
                                    }
                                }
                            ) }
                        } else {
                            EmptyDetailPane()
                        }
                    }

                    is NewsDetailPaneContent.Settings -> {
                        // Same for settings, which also have their arrow with PopLatest.
                        BackHandler(enabled = navigator.canNavigateBack(BackNavigationBehavior.PopLatest)) {
                            scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) }
                        }
                        NewsSettingsPaneContent(
                            settings = settings,
                            onSettingsChange = { newSettings ->
                                viewModel.onAction(NewsUiAction.UpdateSettings(newSettings))
                            },
                            // Always show back button for Settings screen
                            // Use PopLatest to go back to previous content in the backstack
                            onBackClick = {
                                scope.launch {
                                    navigator.navigateBack(BackNavigationBehavior.PopLatest)
                                }
                            }
                        )
                    }

                    null -> {
                        // Empty state when no content is selected
                        // Always show something so BackHandler can properly navigate back to list pane
                        EmptyDetailPane()
                    }
                }
            }
        }
    )
}
