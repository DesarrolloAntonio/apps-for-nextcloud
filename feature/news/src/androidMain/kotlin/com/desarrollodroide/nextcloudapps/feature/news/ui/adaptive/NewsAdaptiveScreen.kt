package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.shareArticle
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.rowOf
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.MissingAppContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberAppMissing
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch

/**
 * News: the feeds, and beside them on a tablet, or over them on a phone, the articles, the open one or the settings.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun NewsAdaptiveScreen(
    viewModel: NewsViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val checkAgain = { viewModel.onAction(NewsUiAction.Refresh) }
    val isChecking = state.isLoading || state.isRefreshing
    if (rememberAppMissing(state.isAppMissing, isChecking, checkAgain)) {
        MissingAppContent(
            appName = stringResource(UiR.string.common_news),
            storeId = "news",
            icon = Icons.Filled.RssFeed,
            accent = ExpressiveAccent.Gold,
            isChecking = isChecking,
            onCheckAgain = checkAgain,
            onBackClick = onBackClick
        )
        return
    }
    val scope = rememberCoroutineScope()
    val windowInfo = currentWindowAdaptiveInfo()
    val panes = rememberNewsPanes(windowInfo)

    // Expanded mode (tablet), where both panes are visible. The 840dp breakpoint is the two-pane threshold of the
    // default calculatePaneScaffoldDirective: tablet portrait (~800dp) stays single-pane, so it doesn't jump straight
    // to the detail. WindowSizeClass and not scaffoldValue, to avoid state inconsistencies.
    val isExpanded = windowInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

    var expandedFolders by rememberSaveable { mutableStateOf(setOf<Long>()) }
    val feedsListState = rememberLazyListState()
    // Here and not in the pane, so that it survives going to an article and back.
    val articlesListState = rememberLazyListState()

    val localFilter = rememberLocalFilter(state)
    // The list that is drawn, which is also the one that the arrows of the article go through.
    val articles = remember(
        state.items, state.isWholeAccount, state.settings.sortOption, localFilter.filter, localFilter.keptIds
    ) { state.listedItems(localFilter.filter, localFilter.keptIds) }

    ScrollToTopOfNewPlace(articlesListState) { state }
    LoadArticlesWhileShown(viewModel, panes)
    RestorePlace(viewModel, state, panes)
    OpenFirstUnreadFeed(viewModel, state, panes, isExpanded) { feed ->
        feed.folderId?.let { expandedFolders = expandedFolders + it }
    }

    val onRefresh = {
        localFilter.forgetRead(state)
        viewModel.onAction(NewsUiAction.Refresh)
    }
    val feedsActions = newsFeedsActions(
        viewModel = viewModel,
        panes = panes,
        onRefresh = onRefresh,
        onToggleFolder = {
            expandedFolders = if (it in expandedFolders) expandedFolders - it else expandedFolders + it
        }
    )
    val articlesActions = newsArticlesActions(
        viewModel = viewModel,
        panes = panes,
        onRefresh = onRefresh,
        onFilterChange = {
            if (state.isWholeAccount) viewModel.onAction(NewsUiAction.UpdateFilter(it)) else localFilter.filter = it
        },
        onFeedChange = { feed ->
            viewModel.onAction(NewsUiAction.SelectFeed(feed))
            // The arrows can take it out of sight in the sidebar.
            feed.folderId?.let { expandedFolders = expandedFolders + it }
            if (isExpanded) {
                scope.launch { state.rowOf(feed)?.let { feedsListState.animateScrollToItem(it) } }
            }
        }
    )

    NavigableListDetailPaneScaffold(
        navigator = panes.navigator,
        defaultBackBehavior = BackNavigationBehavior.PopUntilScaffoldValueChange,
        listPane = {
            AnimatedPane {
                NewsFeedsPaneContent(
                    state = state,
                    actions = feedsActions,
                    expandedFolders = expandedFolders,
                    isExpanded = isExpanded,
                    onBackClick = onBackClick,
                    listState = feedsListState
                )
            }
        },
        detailPane = {
            AnimatedPane {
                DetailPane(
                    viewModel = viewModel,
                    state = state,
                    articles = articles,
                    localFilter = localFilter.filter,
                    articlesActions = articlesActions,
                    panes = panes,
                    isExpanded = isExpanded,
                    articlesListState = articlesListState
                )
            }
        }
    )
}

@Composable
private fun DetailPane(
    viewModel: NewsViewModel,
    state: NewsUiState,
    articles: List<NewsItem>,
    localFilter: NewsFilter,
    articlesActions: NewsArticlesActions,
    panes: NewsPanes,
    isExpanded: Boolean,
    articlesListState: LazyListState
) {
    when (val destination = panes.destination) {
        is NewsDestination.Articles -> NewsArticlesPaneContent(
            state = state,
            articles = articles,
            localFilter = localFilter,
            actions = articlesActions,
            isExpanded = isExpanded,
            onBackClick = if (isExpanded) null else panes::backToFeeds,
            listState = articlesListState
        )
        is NewsDestination.Article -> {
            GoBackToPrevious(panes)
            OpenArticle(viewModel, state, articles, destination.itemId, onBackClick = panes::back)
        }
        NewsDestination.Settings -> {
            GoBackToPrevious(panes)
            NewsSettingsPaneContent(
                settings = state.settings,
                onSettingsChange = { viewModel.onAction(NewsUiAction.UpdateSettings(it)) },
                onBackClick = panes::back
            )
        }
        // Something has to be there, or Back does not find the way to the feeds.
        null -> EmptyNewsDetailPane()
    }
}

/**
 * System Back does the same as the arrow. The scaffold's own `PopUntilScaffoldValueChange` would remove both the list
 * and the article, since both are "detail": on a phone it would go back to the feeds, and on a landscape tablet it
 * would leave News. Disabled when there is nothing behind, so it does not swallow Back.
 */
@Composable
private fun GoBackToPrevious(panes: NewsPanes) = BackHandler(enabled = panes.canGoBack, onBack = panes::back)

@Composable
private fun OpenArticle(
    viewModel: NewsViewModel,
    state: NewsUiState,
    articles: List<NewsItem>,
    itemId: Long,
    onBackClick: () -> Unit
) {
    val item = state.selectedItem ?: state.items.find { it.id == itemId }
    if (item == null) {
        EmptyNewsDetailPane()
        return
    }
    val (previous, next) = remember(articles, state.items, item.id) {
        // A refresh can take the open article out of the list: the arrows go on through everything there is.
        articles.around(item.id)
            ?: state.listedItems(NewsFilter.ALL, kept = emptySet()).around(item.id)
            ?: (null to null)
    }
    // Another article starts from the top.
    key(item.id) {
        NewsDetailPaneContent(
            item = item,
            feedTitle = state.feeds.find { it.id == item.feedId }?.title,
            previous = previous,
            next = next,
            actions = NewsDetailActions(
                onToggleRead = viewModel::toggleRead,
                onToggleStarred = viewModel::toggleStarred,
                onArticleChange = { viewModel.onAction(NewsUiAction.SelectItem(it)) }
            ),
            onBackClick = onBackClick
        )
    }
}

/** The articles before and after [itemId], or null if it is not in the list. */
private fun List<NewsItem>.around(itemId: Long): Pair<NewsItem?, NewsItem?>? {
    val index = indexOfFirst { it.id == itemId }
    return if (index == -1) null else getOrNull(index - 1) to getOrNull(index + 1)
}

private fun NewsViewModel.toggleRead(item: NewsItem) =
    onAction(NewsUiAction.ToggleItemRead(item.id, isCurrentlyRead = !item.unread))

private fun NewsViewModel.toggleStarred(item: NewsItem) =
    onAction(NewsUiAction.ToggleItemStarred(item.id, isCurrentlyStarred = item.starred))

@Composable
private fun newsFeedsActions(
    viewModel: NewsViewModel,
    panes: NewsPanes,
    onRefresh: () -> Unit,
    onToggleFolder: (Long) -> Unit
) = NewsFeedsActions(
    onFeedClick = {
        viewModel.onAction(NewsUiAction.SelectFeed(it))
        panes.open(NewsDestination.Articles(feedId = it.id))
    },
    onFolderClick = {
        viewModel.onAction(NewsUiAction.SelectFolder(it))
        panes.open(NewsDestination.Articles(folderId = it.id))
    },
    onToggleFolder = onToggleFolder,
    onFilterClick = {
        viewModel.onAction(NewsUiAction.UpdateFilter(it))
        panes.open(NewsDestination.Articles(filter = it))
    },
    onQueryChange = { viewModel.onAction(NewsUiAction.UpdateSearchQuery(it)) },
    onRefresh = onRefresh,
    onSync = { viewModel.onAction(NewsUiAction.SyncPendingChanges) },
    onDismissError = { viewModel.onAction(NewsUiAction.ClearError) },
    onSettingsClick = { panes.open(NewsDestination.Settings) },
    subscriptions = NewsSubscriptionActions(
        onCreateFeed = { url, folderId -> viewModel.onAction(NewsUiAction.CreateFeed(url, folderId)) },
        onRenameFeed = { feedId, name -> viewModel.onAction(NewsUiAction.RenameFeed(feedId, name)) },
        onMoveFeed = { feedId, folderId -> viewModel.onAction(NewsUiAction.MoveFeed(feedId, folderId)) },
        onDeleteFeed = { viewModel.onAction(NewsUiAction.DeleteFeed(it)) },
        onCreateFolder = { viewModel.onAction(NewsUiAction.CreateFolder(it)) },
        onRenameFolder = { folderId, name -> viewModel.onAction(NewsUiAction.RenameFolder(folderId, name)) },
        onDeleteFolder = { viewModel.onAction(NewsUiAction.DeleteFolder(it)) }
    )
)

@Composable
private fun newsArticlesActions(
    viewModel: NewsViewModel,
    panes: NewsPanes,
    onRefresh: () -> Unit,
    onFilterChange: (NewsFilter) -> Unit,
    onFeedChange: (NewsFeed) -> Unit
): NewsArticlesActions {
    val context = LocalContext.current
    return NewsArticlesActions(
        onArticleClick = {
            viewModel.onAction(NewsUiAction.SelectItem(it))
            panes.open(NewsDestination.Article(it.id))
        },
        onToggleRead = viewModel::toggleRead,
        onToggleStarred = viewModel::toggleStarred,
        onShare = { context.shareArticle(it) },
        onScrolledPast = { viewModel.onAction(NewsUiAction.MarkItemsAsReadOnScroll(it)) },
        onMarkAllRead = { viewModel.uiState.value.markAllRead()?.let(viewModel::onAction) },
        onFilterChange = onFilterChange,
        onSortChange = {
            viewModel.onAction(NewsUiAction.UpdateSettings(viewModel.uiState.value.settings.copy(sortOption = it)))
        },
        onFeedChange = onFeedChange,
        onRefresh = onRefresh,
        onSync = { viewModel.onAction(NewsUiAction.SyncPendingChanges) },
        onDismissError = { viewModel.onAction(NewsUiAction.ClearError) }
    )
}
