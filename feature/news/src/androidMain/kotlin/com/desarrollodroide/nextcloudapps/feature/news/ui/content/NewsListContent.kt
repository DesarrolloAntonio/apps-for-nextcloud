package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive.NewsArticlesActions
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.ScrollMarkAsReadHandler
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.SwipeableNewsItemCard
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.news.R

/**
 * The cards of the [articles], or why there are none.
 *
 * @param openArticleId the one that is marked as open, on a tablet.
 * @param room what the bars take from the list.
 */
@Composable
internal fun NewsListContent(
    state: NewsUiState,
    articles: List<NewsItem>,
    activeFilter: NewsFilter,
    actions: NewsArticlesActions,
    openArticleId: Long?,
    room: PaddingValues,
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    ScrollMarkAsReadHandler(
        listState = listState,
        items = articles,
        enabled = state.settings.markReadOnScroll,
        onMarkAsRead = actions.onScrolledPast
    )
    PullToRefresh(
        isRefreshing = state.isRefreshing,
        onRefresh = actions.onRefresh,
        room = PaddingValues(top = room.calculateTopPadding()),
        modifier = modifier
    ) {
        when {
            articles.isNotEmpty() -> ArticleCards(state, articles, actions, openArticleId, room, listState)
            state.isLoading -> Centered { CircularProgressIndicator() }
            else -> NoArticles(state.searchQuery, activeFilter, hasFeeds = state.feeds.isNotEmpty())
        }
    }
}

@Composable
private fun ArticleCards(
    state: NewsUiState,
    articles: List<NewsItem>,
    actions: NewsArticlesActions,
    openArticleId: Long?,
    room: PaddingValues,
    listState: LazyListState
) {
    val feedTitles = remember(state.feeds) { state.feeds.associate { it.id to it.title } }
    // In a single feed every card would repeat the title of the screen. A search brings articles from any of them.
    val showsFeed = state.selectedFeed == null || state.searchQuery.isNotBlank()
    val settings = state.settings

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = room.calculateTopPadding() + 16.dp,
            bottom = room.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(articles, key = { it.id }) { item ->
            SwipeableNewsItemCard(
                item = item,
                feedTitle = if (showsFeed) feedTitles[item.feedId] else null,
                isSelected = item.id == openArticleId,
                showThumbnails = settings.showThumbnails,
                dimReadArticles = settings.dimReadArticles,
                imagePosition = settings.imagePosition,
                imageSize = settings.imageSize,
                swipeLeftAction = settings.swipeLeftAction,
                swipeRightAction = settings.swipeRightAction,
                onClick = { actions.onArticleClick(item) },
                onStarClick = { actions.onToggleStarred(item) },
                onToggleRead = { actions.onToggleRead(item) },
                onShare = { actions.onShare(item) }
            )
        }
    }
}

/** On a phone the search field is in the other pane: what was searched has to be said here. */
@Composable
private fun NoArticles(query: String, activeFilter: NewsFilter, hasFeeds: Boolean) {
    val isSearching = query.isNotEmpty()
    Centered {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = if (isSearching) Icons.Outlined.Search else Icons.Default.RssFeed,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = when {
                    isSearching -> stringResource(R.string.news_no_results_for, query)
                    activeFilter == NewsFilter.UNREAD -> stringResource(R.string.news_no_unread_articles)
                    activeFilter == NewsFilter.STARRED -> stringResource(R.string.news_no_starred_articles)
                    else -> stringResource(R.string.news_no_articles_yet)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hasFeeds && !isSearching) {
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

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
