package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsErrorBanner
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.previewNews
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsListContent
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.MarkAllScope
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.SyncIconButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done in the list of articles. */
data class NewsArticlesActions(
    val onArticleClick: (NewsItem) -> Unit,
    val onToggleRead: (NewsItem) -> Unit,
    val onToggleStarred: (NewsItem) -> Unit,
    val onShare: (NewsItem) -> Unit,
    /** The ones that have just gone past the top, when they are marked as read that way. */
    val onScrolledPast: (List<Long>) -> Unit,
    val onMarkAllRead: () -> Unit,
    val onFilterChange: (NewsFilter) -> Unit,
    val onSortChange: (NewsSortOption) -> Unit,
    /** The arrows, to the feed above or below. */
    val onFeedChange: (NewsFeed) -> Unit,
    val onRefresh: () -> Unit,
    val onSync: () -> Unit,
    val onDismissError: () -> Unit
)

/**
 * The articles of a feed, of a folder or of the whole account.
 *
 * @param articles the ones to draw: see [NewsUiState.listedItems].
 * @param localFilter the filter inside a feed or a folder: see [NewsUiState.activeFilter].
 * @param isExpanded the feeds are beside it. Then it says which article was the last one open.
 * @param onBackClick null when there is nothing to go back to.
 */
@Composable
fun NewsArticlesPaneContent(
    state: NewsUiState,
    articles: List<NewsItem>,
    localFilter: NewsFilter,
    actions: NewsArticlesActions,
    isExpanded: Boolean,
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    var isAskingToMarkAll by remember { mutableStateOf(false) }
    val blur = rememberBackdropBlurState()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackdropBlurTopBar(state = blur) { ArticlesTopBar(state, actions, onBackClick) } },
        bottomBar = {
            ArticlesToolbar(
                state = state,
                activeFilter = state.activeFilter(localFilter),
                actions = actions,
                listState = listState,
                onMarkAll = { isAskingToMarkAll = true }.takeIf { articles.isNotEmpty() }
            )
        }
    ) { insets ->
        val bars = PaddingValues(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding())
        val none = PaddingValues(0.dp)
        Box(
            // Blurred bars have the list passing under them, and it is the list that leaves room for them.
            modifier = Modifier
                .fillMaxSize()
                .padding(if (blur.isSupported) none else bars)
                .backdropBlurSource(blur)
        ) {
            ArticlesWithNotice(
                state = state,
                articles = articles,
                activeFilter = state.activeFilter(localFilter),
                actions = actions,
                openArticleId = state.selectedItem?.id.takeIf { isExpanded },
                room = if (blur.isSupported) bars else none,
                listState = listState
            )
        }
    }

    if (isAskingToMarkAll) {
        MarkAllReadDialog(
            state = state,
            onDismiss = { isAskingToMarkAll = false },
            onConfirm = {
                isAskingToMarkAll = false
                actions.onMarkAllRead()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArticlesTopBar(state: NewsUiState, actions: NewsArticlesActions, onBackClick: (() -> Unit)?) {
    TopAppBar(
        title = { ArticlesTitle(state) },
        navigationIcon = {
            if (onBackClick != null) {
                TopBarButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(UiR.string.common_back),
                    onClick = onBackClick
                )
            }
        },
        actions = {
            // Inside a feed is where things get marked as read, so the sync button is here too, as on iOS.
            //
            // `|| isSyncing`: otherwise it would disappear halfway through the animation when the counter drops to 0.
            if (state.pendingSyncCount > 0 || state.isSyncing) {
                SyncIconButton(
                    isSyncing = state.isSyncing,
                    onClick = actions.onSync,
                    icon = Icons.Outlined.Sync,
                    contentDescription = stringResource(UiR.string.common_sync_pending_changes),
                    count = state.pendingSyncCount
                )
            }
            if (state.selectedFeed != null) FeedArrows(state.previousFeed, state.nextFeed, actions.onFeedChange)
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent
        )
    )
}

@Composable
private fun ArticlesTitle(state: NewsUiState) {
    val unreadCount = state.unreadInList
    Column {
        Text(
            text = state.selectedFeed?.title ?: state.selectedFolder?.name ?: when (state.currentFilter) {
                NewsFilter.STARRED -> stringResource(R.string.news_starred)
                NewsFilter.UNREAD -> stringResource(R.string.news_unread)
                NewsFilter.ALL -> stringResource(R.string.news_articles)
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (unreadCount > 0) {
            Text(
                text = pluralStringResource(R.plurals.news_unread_count, unreadCount, unreadCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun FeedArrows(previous: NewsFeed?, next: NewsFeed?, onFeedChange: (NewsFeed) -> Unit) {
    TopBarButton(
        icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
        contentDescription = stringResource(R.string.news_previous_feed),
        onClick = { previous?.let(onFeedChange) },
        enabled = previous != null
    )
    TopBarButton(
        icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
        contentDescription = stringResource(R.string.news_next_feed),
        onClick = { next?.let(onFeedChange) },
        enabled = next != null
    )
}

/** The list and, above it, what has failed: over it, it would hide the first article. */
@Composable
private fun ArticlesWithNotice(
    state: NewsUiState,
    articles: List<NewsItem>,
    activeFilter: NewsFilter,
    actions: NewsArticlesActions,
    openArticleId: Long?,
    room: PaddingValues,
    listState: LazyListState
) {
    // On a phone the pane of the feeds, which also says it, is not on screen.
    val notice = state.notice
    val top = room.calculateTopPadding()
    Column(modifier = Modifier.fillMaxSize()) {
        if (notice != null) {
            NewsErrorBanner(
                error = notice,
                onRetry = actions.onRefresh,
                onDismiss = actions.onDismissError,
                modifier = Modifier.padding(top = top + 8.dp, start = 12.dp, end = 12.dp)
            )
        }
        NewsListContent(
            state = state,
            articles = articles,
            activeFilter = activeFilter,
            actions = actions,
            openArticleId = openArticleId,
            room = PaddingValues(top = if (notice != null) 0.dp else top, bottom = room.calculateBottomPadding()),
            listState = listState,
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}

/** What it says has to be what [NewsUiState.markAllRead] does: it cannot be undone. */
@Composable
private fun MarkAllReadDialog(state: NewsUiState, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val scope = when (state.markAllScope) {
        MarkAllScope.SEARCH -> stringResource(R.string.news_this_list)
        MarkAllScope.STARRED -> stringResource(R.string.news_starred_quoted)
        MarkAllScope.FEED -> "\"${state.selectedFeed?.title}\""
        MarkAllScope.FOLDER -> "\"${state.selectedFolder?.name}\""
        MarkAllScope.ACCOUNT -> stringResource(R.string.news_all_feeds)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.DoneAll, contentDescription = null) },
        title = { Text(stringResource(R.string.news_mark_all_as_read_question)) },
        text = { Text(stringResource(R.string.news_this_marks_every_article_in_as_read_this, scope)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.news_mark_all_read)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
        }
    )
}

private val previewActions = NewsArticlesActions(
    onArticleClick = {}, onToggleRead = {}, onToggleStarred = {}, onShare = {}, onScrolledPast = {}, onMarkAllRead = {},
    onFilterChange = {}, onSortChange = {}, onFeedChange = {}, onRefresh = {}, onSync = {}, onDismissError = {}
)

@Composable
private fun PanePreview(state: NewsUiState) {
    AppTheme {
        NewsArticlesPaneContent(
            state = state,
            articles = state.items,
            localFilter = NewsFilter.ALL,
            actions = previewActions,
            isExpanded = false,
            onBackClick = {}
        )
    }
}

@ThemePreviews
@Composable
private fun NewsArticlesPreview() =
    PanePreview(previewNews.copy(selectedFeed = previewNews.feeds.first(), pendingSyncCount = 1))

@ThemePreviews
@Composable
private fun NewsArticlesOfflinePreview() =
    PanePreview(previewNews.copy(currentFilter = NewsFilter.UNREAD, showingSavedArticles = true))

@ThemePreviews
@Composable
private fun NewsArticlesEmptyPreview() =
    PanePreview(previewNews.copy(items = emptyList(), currentFilter = NewsFilter.UNREAD, totalUnreadCount = 0))

@ThemePreviews
@Composable
private fun NewsArticlesNotFoundPreview() =
    PanePreview(previewNews.copy(items = emptyList(), searchQuery = "sourdough"))

@ThemePreviews
@Composable
private fun NewsArticlesLoadingPreview() = PanePreview(previewNews.copy(items = emptyList(), isLoading = true))
