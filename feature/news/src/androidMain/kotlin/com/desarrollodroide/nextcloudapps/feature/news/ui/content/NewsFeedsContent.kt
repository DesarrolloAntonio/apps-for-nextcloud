package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive.NewsFeedsActions
import com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive.NewsFeedsDialog
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.CountPill
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsErrorBanner
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsFeedItem
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsFolderItem
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.positionOf
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.SectionLabel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The search, the quick filters, the folders and the loose feeds.
 *
 * @param room what the bar above and the button below take from the list.
 */
@Composable
internal fun NewsFeedsContent(
    state: NewsUiState,
    actions: NewsFeedsActions,
    expandedFolders: Set<Long>,
    isExpanded: Boolean,
    onOpenDialog: (NewsFeedsDialog, Long?) -> Unit,
    room: PaddingValues,
    listState: LazyListState
) {
    // The wheel only accompanies the gesture: a Retry or the first sync already say "Syncing feeds…" here.
    PullToRefresh(
        isRefreshing = state.isRefreshing && !isExpanded,
        onRefresh = actions.onRefresh,
        room = PaddingValues(top = room.calculateTopPadding())
    ) {
        if (state.isLoading && state.feeds.isEmpty() && state.visibleFolders.isEmpty()) {
            LoadingFeeds(state.initialSyncProgress)
        } else {
            FeedsList(state, actions, expandedFolders, isExpanded, onOpenDialog, room, listState)
        }
    }
}

@Composable
private fun LoadingFeeds(syncedArticles: Int?) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (syncedArticles != null) {
                stringResource(R.string.news_syncing_articles, syncedArticles)
            } else {
                stringResource(R.string.news_loading_feeds)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** How many rows there are above the folders, without the banner of what has failed. [rowOf] counts them. */
private const val ROWS_ABOVE_FOLDERS = 4

/**
 * In which row of the list [feed] is. The one inside a folder does not have its own: it is the one of the folder.
 *
 * The order is the one of [FeedsList].
 */
internal fun NewsUiState.rowOf(feed: NewsFeed): Int? {
    val above = ROWS_ABOVE_FOLDERS + if (notice != null) 1 else 0
    // The 1 of each group is its title.
    val folder = visibleFolders.indexOfFirst { it.id == feed.folderId }
    if (folder != -1) return above + 1 + folder
    val loose = looseFeeds.indexOfFirst { it.id == feed.id }
    if (loose == -1) return null
    val folderRows = if (visibleFolders.isEmpty()) 0 else 1 + visibleFolders.size
    return above + folderRows + 1 + loose
}

@Composable
private fun FeedsList(
    state: NewsUiState,
    actions: NewsFeedsActions,
    expandedFolders: Set<Long>,
    isExpanded: Boolean,
    onOpenDialog: (NewsFeedsDialog, Long?) -> Unit,
    room: PaddingValues,
    listState: LazyListState
) {
    val feedsByFolder = remember(state.feeds) { state.feeds.groupBy { it.folderId } }
    val looseFeeds = remember(state.feeds) { state.looseFeeds }
    val notice = state.notice
    val feedRow = @Composable { feed: NewsFeed, position: ListGroupPosition, isSearching: Boolean ->
        NewsFeedItem(
            feed = feed,
            isSelected = isExpanded && state.selectedFeed?.id == feed.id,
            onClick = { actions.onFeedClick(feed) },
            onRename = { onOpenDialog(NewsFeedsDialog.RENAME_FEED, feed.id) },
            onMove = { onOpenDialog(NewsFeedsDialog.MOVE_FEED, feed.id) },
            onDelete = { onOpenDialog(NewsFeedsDialog.DELETE_FEED, feed.id) },
            searchResultCount = if (isSearching) state.searchResultCountByFeed[feed.id] ?: 0 else null,
            position = position
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = room.calculateTopPadding() + 16.dp,
            bottom = room.calculateBottomPadding() + 16.dp
        ),
        // Tight, so that the cards of the folders touch and read as one block. The titles bring their own margin.
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Without feeds there is a whole screen for it, below.
        if (notice != null && state.feeds.isNotEmpty()) {
            item {
                NewsErrorBanner(
                    error = notice,
                    onRetry = actions.onRefresh,
                    onDismiss = actions.onDismissError,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
        }
        item { ArticleSearchField(state.searchQuery, actions.onQueryChange) }
        quickAccess(state, actions.onFilterClick)
        if (state.visibleFolders.isNotEmpty()) {
            folders(state, actions, feedsByFolder, expandedFolders, isExpanded, onOpenDialog, feedRow)
        }
        if (looseFeeds.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(16.dp))
                SectionLabel(stringResource(R.string.news_feeds))
            }
            items(looseFeeds, key = { "feed_${it.id}" }) { feed ->
                feedRow(feed, ListGroupPosition.Single, state.searchQuery.isNotBlank())
            }
        }
        if (state.feeds.isEmpty() && !state.isLoading) {
            // A failure is not "you have no feeds": it would invite to create one that may already be on the server.
            item { if (notice != null) FeedsNotLoaded(notice, actions.onRefresh) else NoFeeds() }
        }
    }
}

@Composable
private fun ArticleSearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        placeholder = {
            Text(
                text = stringResource(R.string.news_search_all_articles),
                color = colors.onSurfaceVariant.copy(alpha = 0.6f)
            )
        },
        leadingIcon = {
            Icon(
                Icons.Outlined.Search,
                contentDescription = stringResource(UiR.string.common_search),
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = {
                    onQueryChange("")
                    focusManager.clearFocus()
                }) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = stringResource(UiR.string.common_clear_search),
                        tint = colors.onSurfaceVariant
                    )
                }
            }
        },
        colors = TextFieldDefaults.colors(
            // `surfaceContainer` and not `surface`: it has to stand out from the background without an elevation.
            focusedContainerColor = colors.surfaceContainer,
            unfocusedContainerColor = colors.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = colors.primary
        ),
        shape = RoundedCornerShape(28.dp),
        singleLine = true
    )
}

private fun LazyListScope.quickAccess(state: NewsUiState, onFilterClick: (NewsFilter) -> Unit) {
    val isSearching = state.searchQuery.isNotBlank()
    item { SectionLabel(stringResource(UiR.string.common_quick_access)) }
    item {
        QuickFilterItem(
            icon = Icons.Default.MarkEmailUnread,
            title = stringResource(R.string.news_unread),
            count = if (isSearching) state.searchResultUnreadCount else state.totalUnreadCount,
            isSearching = isSearching,
            isSelected = state.currentFilter == NewsFilter.UNREAD,
            onClick = { onFilterClick(NewsFilter.UNREAD) }
        )
    }
    item {
        QuickFilterItem(
            icon = Icons.Default.Star,
            title = stringResource(R.string.news_starred),
            count = if (isSearching) state.searchResultStarredCount else state.totalStarredCount,
            isSearching = isSearching,
            isSelected = state.currentFilter == NewsFilter.STARRED,
            onClick = { onFilterClick(NewsFilter.STARRED) }
        )
    }
}

@Composable
private fun QuickFilterItem(
    icon: ImageVector,
    title: String,
    count: Int,
    isSearching: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        color = if (isSelected) colors.primaryContainer else colors.surfaceContainer,
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) colors.onPrimaryContainer else colors.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                modifier = Modifier.weight(1f)
            )
            CountPill(count, isResult = isSearching)
        }
    }
}

private fun LazyListScope.folders(
    state: NewsUiState,
    actions: NewsFeedsActions,
    feedsByFolder: Map<Long?, List<NewsFeed>>,
    expandedFolders: Set<Long>,
    isExpanded: Boolean,
    onOpenDialog: (NewsFeedsDialog, Long?) -> Unit,
    feedRow: @Composable (NewsFeed, ListGroupPosition, isSearching: Boolean) -> Unit
) {
    val folders = state.visibleFolders
    // A search that finds nothing leaves the folders with what there is to read.
    val isSearching = state.searchResultCountByFeed.isNotEmpty()

    item { FoldersTitle(isSyncing = state.isLoading || state.isRefreshing) }
    itemsIndexed(folders, key = { _, folder -> "folder_${folder.id}" }) { index, folder ->
        val feeds = feedsByFolder[folder.id].orEmpty()
        NewsFolderItem(
            name = folder.name,
            feedCount = feeds.size.takeUnless { it == 0 && state.isSyncing },
            count = feeds.sumOf { if (isSearching) state.searchResultCountByFeed[it.id] ?: 0 else it.unreadCount },
            isResultCount = isSearching,
            isSelected = isExpanded && state.selectedFolder?.id == folder.id,
            isExpanded = folder.id in expandedFolders,
            tapBehavior = state.settings.folderTapBehavior,
            position = positionOf(index, folders.size),
            onToggle = { actions.onToggleFolder(folder.id) },
            onOpen = { actions.onFolderClick(folder) },
            onRename = { onOpenDialog(NewsFeedsDialog.RENAME_FOLDER, folder.id) },
            onDelete = { onOpenDialog(NewsFeedsDialog.DELETE_FOLDER, folder.id) }
        ) {
            feeds.forEachIndexed { feedIndex, feed -> feedRow(feed, positionOf(feedIndex, feeds.size), isSearching) }
        }
    }
}

@Composable
private fun FoldersTitle(isSyncing: Boolean) {
    Spacer(modifier = Modifier.height(20.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
    ) {
        Text(
            text = stringResource(if (isSyncing) R.string.news_syncing_feeds else UiR.string.common_folders),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (isSyncing) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** Without feeds because they could not be loaded. */
@Composable
private fun FeedsNotLoaded(error: UiText, onRetry: () -> Unit) {
    InsteadOfFeeds(Icons.Default.CloudOff, iconColor = MaterialTheme.colorScheme.error) {
        Text(
            text = stringResource(R.string.news_couldnt_load_your_feeds),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = error.asString(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onRetry) { Text(stringResource(UiR.string.common_retry)) }
    }
}

/** Without feeds because there are none yet. */
@Composable
private fun NoFeeds() {
    InsteadOfFeeds(Icons.Default.RssFeed, iconColor = MaterialTheme.colorScheme.onSurfaceVariant) {
        Text(
            text = stringResource(R.string.news_no_feeds_yet),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.news_add_your_first_rss_feed_to_get_started),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InsteadOfFeeds(icon: ImageVector, iconColor: Color, texts: @Composable () -> Unit) {
    Spacer(modifier = Modifier.height(32.dp))
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = iconColor)
        Spacer(modifier = Modifier.height(8.dp))
        texts()
    }
}
