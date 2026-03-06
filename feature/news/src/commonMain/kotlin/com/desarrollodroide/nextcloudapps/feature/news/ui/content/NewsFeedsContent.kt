package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsFeedItem
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsFolderItem
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder

/**
 * Reusable content for the feeds list.
 * Can be used in both full-screen mode and as a pane in adaptive layouts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsFeedsContent(
    folders: List<NewsFolder>,
    feeds: List<NewsFeed>,
    selectedFeed: NewsFeed?,
    selectedFolder: NewsFolder?,
    currentFilter: NewsFilter,
    totalUnreadCount: Int,
    totalStarredCount: Int,
    isLoading: Boolean,
    isRefreshing: Boolean,
    expandedFolders: Set<Long>,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    searchResultCountByFeed: Map<Long, Int> = emptyMap(),
    searchResultTotalCount: Int = 0,
    searchResultUnreadCount: Int = 0,
    searchResultStarredCount: Int = 0,
    onFeedClick: (NewsFeed) -> Unit,
    onFolderClick: (NewsFolder) -> Unit,
    onUnreadClick: () -> Unit,
    onStarredClick: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFolderExpand: (Long) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    hideEmptyFolders: Boolean = false,
    initialSyncProgress: Int? = null,
    showRefreshIndicator: Boolean = true
) {
    val isSearching = searchQuery.isNotBlank()
    val focusManager = LocalFocusManager.current
    // Group feeds by folder
    val feedsByFolder = remember(feeds) {
        feeds.groupBy { it.folderId }
    }

    // Filter folders based on hideEmptyFolders setting
    val visibleFolders = remember(folders, feedsByFolder, hideEmptyFolders) {
        if (hideEmptyFolders) {
            folders.filter { folder ->
                val feedsInFolder = feedsByFolder[folder.id] ?: emptyList()
                feedsInFolder.isNotEmpty()
            }
        } else {
            folders
        }
    }

    // Pull gesture always works; on tablet the spinning indicator is suppressed
    // (only the articles pane shows it) to avoid double indicators.
    PullToRefreshBox(
        isRefreshing = isRefreshing && showRefreshIndicator,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        NewsFeedsInnerContent(
            isLoading = isLoading,
            feeds = feeds,
            folders = visibleFolders,
            feedsByFolder = feedsByFolder,
            selectedFeed = selectedFeed,
            selectedFolder = selectedFolder,
            currentFilter = currentFilter,
            totalUnreadCount = totalUnreadCount,
            totalStarredCount = totalStarredCount,
            isSearching = isSearching,
            searchQuery = searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            searchResultCountByFeed = searchResultCountByFeed,
            searchResultTotalCount = searchResultTotalCount,
            searchResultUnreadCount = searchResultUnreadCount,
            searchResultStarredCount = searchResultStarredCount,
            expandedFolders = expandedFolders,
            onFeedClick = onFeedClick,
            onFolderClick = onFolderClick,
            onUnreadClick = onUnreadClick,
            onStarredClick = onStarredClick,
            onToggleFolderExpand = onToggleFolderExpand,
            bottomPadding = bottomPadding,
            isRefreshing = isRefreshing,
            hideEmptyFolders = hideEmptyFolders,
            initialSyncProgress = initialSyncProgress,
            focusManager = focusManager
        )
    }
}

@Composable
private fun NewsFeedsInnerContent(
    isLoading: Boolean,
    feeds: List<NewsFeed>,
    folders: List<NewsFolder>,
    feedsByFolder: Map<Long?, List<NewsFeed>>,
    selectedFeed: NewsFeed?,
    selectedFolder: NewsFolder?,
    currentFilter: NewsFilter,
    totalUnreadCount: Int,
    totalStarredCount: Int,
    isSearching: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchResultCountByFeed: Map<Long, Int>,
    searchResultTotalCount: Int,
    searchResultUnreadCount: Int,
    searchResultStarredCount: Int,
    expandedFolders: Set<Long>,
    onFeedClick: (NewsFeed) -> Unit,
    onFolderClick: (NewsFolder) -> Unit,
    onUnreadClick: () -> Unit,
    onStarredClick: () -> Unit,
    isRefreshing: Boolean = false,
    onToggleFolderExpand: (Long) -> Unit,
    bottomPadding: PaddingValues,
    hideEmptyFolders: Boolean,
    initialSyncProgress: Int?,
    focusManager: androidx.compose.ui.focus.FocusManager
) {
    if (isLoading && feeds.isEmpty() && folders.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (initialSyncProgress != null) {
                        "Syncing articles… $initialSyncProgress"
                    } else {
                        "Loading feeds..."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = bottomPadding.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
            // Search bar
            item {
                TextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    placeholder = {
                        Text(
                            text = "Search all articles...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                onSearchQueryChange("")
                                focusManager.clearFocus()
                            }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(28.dp),
                    singleLine = true
                )
            }

            // Quick filters
            item {
                Text(
                    text = "Quick Access",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            item {
                QuickFilterItem(
                    icon = Icons.Default.MarkEmailUnread,
                    title = "Unread",
                    count = if (isSearching) searchResultUnreadCount else totalUnreadCount,
                    isSelected = currentFilter == NewsFilter.UNREAD,
                    isSearching = isSearching,
                    onClick = onUnreadClick
                )
            }

            item {
                QuickFilterItem(
                    icon = Icons.Default.Star,
                    title = "Starred",
                    count = if (isSearching) searchResultStarredCount else totalStarredCount,
                    isSelected = currentFilter == NewsFilter.STARRED,
                    isSearching = isSearching,
                    onClick = onStarredClick
                )
            }

            // Folders section
            if (folders.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = if (isLoading || isRefreshing) "Syncing feeds…" else "Folders",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (isLoading || isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                items(folders, key = { "folder_${it.id}" }) { folder ->
                    val feedsInFolder = feedsByFolder[folder.id] ?: emptyList()
                    val isExpanded = expandedFolders.contains(folder.id)

                    NewsFolderItem(
                        folder = folder,
                        feedsInFolder = feedsInFolder,
                        isSelected = selectedFolder?.id == folder.id,
                        isExpanded = isExpanded,
                        onFolderClick = {
                            // Only toggle expand/collapse, don't navigate to folder articles
                            onToggleFolderExpand(folder.id)
                        },
                        onFeedClick = onFeedClick,
                        selectedFeed = selectedFeed,
                        searchResultCountByFeed = searchResultCountByFeed
                    )
                }
            }

            // Feeds without folder
            val feedsWithoutFolder = feedsByFolder[null] ?: emptyList()
            if (feedsWithoutFolder.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Feeds",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }

                items(feedsWithoutFolder, key = { "feed_${it.id}" }) { feed ->
                    NewsFeedItem(
                        feed = feed,
                        isSelected = selectedFeed?.id == feed.id,
                        onClick = { onFeedClick(feed) },
                        searchResultCount = if (isSearching) searchResultCountByFeed[feed.id] ?: 0 else null
                    )
                }
            }

        // Empty state
        if (feeds.isEmpty() && !isLoading) {
            item {
                Spacer(modifier = Modifier.height(32.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.RssFeed,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No feeds yet",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Add your first RSS feed to get started",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun QuickFilterItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    count: Int = 0,
    isSelected: Boolean,
    isSearching: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )

            if (count > 0) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isSearching) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                ) {
                    Text(
                        text = if (count > 999) "999+" else count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSearching) {
                            MaterialTheme.colorScheme.onTertiary
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
