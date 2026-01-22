package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    onFeedClick: (NewsFeed) -> Unit,
    onFolderClick: (NewsFolder) -> Unit,
    onAllArticlesClick: () -> Unit,
    onUnreadClick: () -> Unit,
    onStarredClick: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFolderExpand: (Long) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    hideEmptyFolders: Boolean = false
) {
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

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        // Loading indicator while fetching folders/feeds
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
                        text = "Loading feeds...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
                    icon = Icons.Default.Article,
                    title = "All Articles",
                    isSelected = currentFilter == NewsFilter.ALL &&
                                selectedFeed == null &&
                                selectedFolder == null,
                    onClick = onAllArticlesClick
                )
            }

            item {
                QuickFilterItem(
                    icon = Icons.Default.MarkEmailUnread,
                    title = "Unread",
                    count = totalUnreadCount,
                    isSelected = currentFilter == NewsFilter.UNREAD,
                    onClick = onUnreadClick
                )
            }

            item {
                QuickFilterItem(
                    icon = Icons.Default.Star,
                    title = "Starred",
                    count = totalStarredCount,
                    isSelected = currentFilter == NewsFilter.STARRED,
                    onClick = onStarredClick
                )
            }

            // Folders section
            if (visibleFolders.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Folders",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }

                items(visibleFolders, key = { "folder_${it.id}" }) { folder ->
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
                        selectedFeed = selectedFeed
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
                        onClick = { onFeedClick(feed) }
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
}

@Composable
internal fun QuickFilterItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    count: Int = 0,
    isSelected: Boolean,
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
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = if (count > 99) "99+" else count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
