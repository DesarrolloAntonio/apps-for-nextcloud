package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import android.os.Parcel
import android.os.Parcelable
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.*
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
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
        val filter: NewsFilter = NewsFilter.ALL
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
                        val filter = NewsFilter.valueOf(parcel.readString() ?: "ALL")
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

    // Get current window adaptive info for proper scaffold directive calculation
    val windowAdaptiveInfo = currentWindowAdaptiveInfo()

    // Navigator for the list-detail scaffold with explicit scaffold directive
    // This ensures the scaffold correctly calculates single vs dual pane mode
    val navigator = rememberListDetailPaneScaffoldNavigator<NewsDetailPaneContent>(
        scaffoldDirective = calculatePaneScaffoldDirective(windowAdaptiveInfo)
    )
    val scope = rememberCoroutineScope()

    // Check if we're in expanded mode (tablet) where both panes are visible
    val isListPaneVisible = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded
    val isExpanded = isListPaneVisible

    // State for expanded folders
    var expandedFolders by remember { mutableStateOf(setOf<Long>()) }

    // Settings state (in real app, would come from DataStore/preferences)
    var settings by remember { mutableStateOf(NewsSettings()) }

    // Auto-select first filter in expanded mode
    LaunchedEffect(isExpanded) {
        if (isExpanded && navigator.currentDestination?.contentKey == null) {
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Detail,
                NewsDetailPaneContent.ArticlesList(filter = NewsFilter.ALL)
            )
        }
    }

    // NOTE: NavigableListDetailPaneScaffold has its own internal BackHandler
    // Do NOT add a duplicate BackHandler here as it interferes with the scaffold's navigation
    // FIXED: We are adding it because the internal one seems to be causing issues/glitches.
    
    val canNavigateBack = navigator.canNavigateBack()
    BackHandler(enabled = canNavigateBack) {
        scope.launch { navigator.navigateBack() }
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopUntilScaffoldValueChange,
        listPane = {
            AnimatedPane {
                NewsFeedsPaneContent(
                    folders = uiState.folders,
                    feeds = uiState.feeds,
                    selectedFeed = uiState.selectedFeed,
                    selectedFolder = uiState.selectedFolder,
                    currentFilter = uiState.currentFilter,
                    totalUnreadCount = uiState.totalUnreadCount,
                    totalStarredCount = uiState.totalStarredCount,
                    isLoading = uiState.isLoading,
                    isRefreshing = uiState.isRefreshing,
                    expandedFolders = expandedFolders,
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
                    onAllArticlesClick = {
                        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.ALL))
                        viewModel.onAction(NewsUiAction.ClearSelection)
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                NewsDetailPaneContent.ArticlesList(filter = NewsFilter.ALL)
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
                    }
                )
            }
        },
        detailPane = {
            AnimatedPane {
                when (val content = navigator.currentDestination?.contentKey) {
                    is NewsDetailPaneContent.ArticlesList -> {
                        NewsArticlesPaneContent(
                            items = uiState.items,
                            feeds = uiState.feeds,
                            selectedFeed = uiState.selectedFeed,
                            selectedFolder = uiState.selectedFolder,
                            selectedItem = uiState.selectedItem,
                            currentFilter = uiState.currentFilter,
                            totalUnreadCount = uiState.totalUnreadCount,
                            totalStarredCount = uiState.totalStarredCount,
                            isLoading = uiState.isLoading,
                            isRefreshing = uiState.isRefreshing,
                            settings = settings,
                            isExpanded = isExpanded,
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
                            onShareItem = { item ->
                                // TODO: Implement share functionality
                            },
                            onMarkAllRead = {
                                val newestId = uiState.items.maxOfOrNull { it.id }
                                if (newestId != null) {
                                    viewModel.onAction(NewsUiAction.MarkAllRead(newestId))
                                }
                            },
                            onRefresh = { viewModel.onAction(NewsUiAction.Refresh) },
                            onFilterChange = { filter ->
                                viewModel.onAction(NewsUiAction.UpdateFilter(filter))
                            },
                            onBackClick = if (isExpanded) null else {
                                { scope.launch { navigator.navigateBack() } }
                            },
                            onCreateFeed = { url, folderId ->
                                viewModel.onAction(NewsUiAction.CreateFeed(url, folderId))
                            },
                            folders = uiState.folders
                        )
                    }

                    is NewsDetailPaneContent.ArticleDetail -> {
                        val item = uiState.selectedItem ?: uiState.items.find { it.id == content.itemId }
                        val feed = item?.let { uiState.feeds.find { f -> f.id == it.feedId } }

                        if (item != null) {
                            // Find current item index for navigation
                            val currentIndex = uiState.items.indexOfFirst { it.id == item.id }
                            val hasPrevious = currentIndex > 0
                            val hasNext = currentIndex >= 0 && currentIndex < uiState.items.size - 1

                            ArticleDetailPane(
                                item = item,
                                feedTitle = feed?.title,
                                isExpanded = isExpanded,
                                onToggleRead = {
                                    viewModel.onAction(NewsUiAction.ToggleItemRead(item.id, !item.unread))
                                },
                                onToggleStarred = {
                                    viewModel.onAction(NewsUiAction.ToggleItemStarred(item.id, item.starred))
                                },
                                onBackClick = if (isExpanded) null else {
                                    { scope.launch { navigator.navigateBack() } }
                                },
                                hasPreviousItem = hasPrevious,
                                hasNextItem = hasNext,
                                onPreviousItem = {
                                    if (hasPrevious) {
                                        val prevItem = uiState.items[currentIndex - 1]
                                        viewModel.onAction(NewsUiAction.SelectItem(prevItem))
                                        scope.launch {
                                            navigator.navigateTo(
                                                ListDetailPaneScaffoldRole.Detail,
                                                NewsDetailPaneContent.ArticleDetail(prevItem.id)
                                            )
                                        }
                                    }
                                },
                                onNextItem = {
                                    if (hasNext) {
                                        val nextItem = uiState.items[currentIndex + 1]
                                        viewModel.onAction(NewsUiAction.SelectItem(nextItem))
                                        scope.launch {
                                            navigator.navigateTo(
                                                ListDetailPaneScaffoldRole.Detail,
                                                NewsDetailPaneContent.ArticleDetail(nextItem.id)
                                            )
                                        }
                                    }
                                }
                            )
                        } else {
                            EmptyDetailPane()
                        }
                    }

                    is NewsDetailPaneContent.Settings -> {
                        NewsSettingsPaneContent(
                            settings = settings,
                            onSettingsChange = { newSettings -> settings = newSettings },
                            onMarkAllAsRead = {
                                val newestId = uiState.items.maxOfOrNull { it.id }
                                if (newestId != null) {
                                    viewModel.onAction(NewsUiAction.MarkAllRead(newestId))
                                }
                            },
                            onBackClick = if (isExpanded) null else {
                                { scope.launch { navigator.navigateBack() } }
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
