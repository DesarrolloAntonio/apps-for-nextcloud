package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.ScrollMarkAsReadHandler
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.SwipeableNewsItemCard
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.news.R

/**
 * Reusable content for the articles list.
 * Can be used in both full-screen mode and as a pane in adaptive layouts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsListContent(
    items: List<NewsItem>,
    feeds: List<NewsFeed>,
    currentFilter: NewsFilter,
    selectedItem: NewsItem?,
    isLoading: Boolean,
    isRefreshing: Boolean,
    settings: NewsSettings,
    searchQuery: String = "",
    onItemClick: (NewsItem) -> Unit,
    onToggleItemRead: (Long, Boolean) -> Unit,
    onToggleItemStarred: (Long, Boolean) -> Unit,
    onShareItem: (NewsItem) -> Unit,
    onRefresh: () -> Unit,
    onScrollMarkAsRead: (List<Long>) -> Unit = {},
    markReadOnScroll: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    // Whether to render the feed title on each item card. Hide it when the
    // user has already drilled into a single feed (the title is repeated and
    // adds noise); show it on global views and search where items can come
    // from any feed.
    showFeedTitle: Boolean = true,
    modifier: Modifier = Modifier,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    topPadding: PaddingValues = PaddingValues(0.dp)
) {

    // Scroll-based mark as read handler
    ScrollMarkAsReadHandler(
        listState = listState,
        items = items,
        enabled = markReadOnScroll,
        onMarkAsRead = onScrollMarkAsRead
    )
    val feedsMap = remember(feeds) {
        feeds.associateBy { it.id }
    }

    // As in `NewsFeedsContent`, the spinner only follows a gesture made here. Otherwise a sync started from the feed
    // list (Retry) would spin here too.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) { if (!isRefreshing) pulled = false }
    val showSpinner = isRefreshing && pulled
    val pullToRefreshState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = showSpinner,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        state = pullToRefreshState,
        modifier = modifier.fillMaxSize(),
        // Push the spinner below the (blurred) top bar so it isn't
        // hidden/blurred behind it while pulling.
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullToRefreshState,
                isRefreshing = showSpinner,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topPadding.calculateTopPadding())
            )
        }
    ) {
        when {
            isLoading && items.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            items.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (searchQuery.isNotEmpty()) {
                                Icons.Outlined.Search
                            } else {
                                Icons.Default.RssFeed
                            },
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = when {
                                searchQuery.isNotEmpty() -> stringResource(R.string.news_no_results_for, searchQuery)
                                currentFilter == NewsFilter.UNREAD -> stringResource(R.string.news_no_unread_articles)
                                currentFilter == NewsFilter.STARRED -> stringResource(R.string.news_no_starred_articles)
                                else -> stringResource(R.string.news_no_articles_yet)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (feeds.isEmpty() && searchQuery.isEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.news_add_a_feed_to_get_started),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = topPadding.calculateTopPadding() + 16.dp,
                        bottom = bottomPadding.calculateBottomPadding() + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = items,
                        key = { it.id }
                    ) { item ->
                        SwipeableNewsItemCard(
                            item = item,
                            feedTitle = if (showFeedTitle) feedsMap[item.feedId]?.title else null,
                            isSelected = selectedItem?.id == item.id,
                            showThumbnails = settings.showThumbnails,
                            dimReadArticles = settings.dimReadArticles,
                            imagePosition = settings.imagePosition,
                            imageSize = settings.imageSize,
                            swipeLeftAction = settings.swipeLeftAction,
                            swipeRightAction = settings.swipeRightAction,
                            onClick = { onItemClick(item) },
                            onStarClick = {
                                onToggleItemStarred(item.id, item.starred)
                            },
                            onToggleRead = {
                                onToggleItemRead(item.id, !item.unread)
                            },
                            onShare = {
                                onShareItem(item)
                            }
                        )
                    }
                }
            }
        }
    }
}
