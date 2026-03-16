package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder

/**
 * @param feed The feed to display
 * @param isSelected Whether the feed is currently selected
 * @param onClick Callback when the feed is clicked
 * @param searchResultCount When searching, shows this count instead of unreadCount. Null means no search active.
 * @param modifier Modifier for the composable
 */
@Composable
fun NewsFeedItem(
    feed: NewsFeed,
    isSelected: Boolean,
    onClick: () -> Unit,
    searchResultCount: Int? = null,
    modifier: Modifier = Modifier
) {
    // When searching, use search result count; otherwise use unread count
    val displayCount = searchResultCount ?: feed.unreadCount
    val isSearching = searchResultCount != null

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FeedFavicon(
                faviconLink = feed.faviconLink,
                isSelected = isSelected,
                size = 20
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = feed.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (displayCount > 0) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (displayCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = if (isSearching) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                ) {
                    Text(
                        text = if (displayCount > 999) "999+" else displayCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSearching) {
                            MaterialTheme.colorScheme.onTertiary
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

/**
 * @param folder The folder to display
 * @param feedsInFolder List of feeds belonging to this folder
 * @param isSelected Whether the folder is currently selected
 * @param isExpanded Whether the folder is expanded to show feeds
 * @param onFolderClick Callback when the folder is clicked
 * @param onFeedClick Callback when a feed inside the folder is clicked
 * @param selectedFeed Currently selected feed (for highlighting)
 * @param searchResultCountByFeed When searching, map of feedId to result count. Empty map means no search active.
 * @param modifier Modifier for the composable
 */
@Composable
fun NewsFolderItem(
    folder: NewsFolder,
    feedsInFolder: List<NewsFeed>,
    isSelected: Boolean,
    isExpanded: Boolean,
    onFolderClick: () -> Unit,
    onFeedClick: (NewsFeed) -> Unit,
    selectedFeed: NewsFeed?,
    searchResultCountByFeed: Map<Long, Int> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val isSearching = searchResultCountByFeed.isNotEmpty()
    // When searching, show total search results for feeds in this folder
    // Otherwise show total unread count
    val totalUnread = if (isSearching) {
        feedsInFolder.sumOf { searchResultCountByFeed[it.id] ?: 0 }
    } else {
        feedsInFolder.sumOf { it.unreadCount }
    }
    val feedCount = feedsInFolder.size

    // Animated rotation for chevron
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "chevronRotation"
    )

    Column(modifier = modifier) {
        // Main folder card - following BoardCard style
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onFolderClick),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isSelected)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surfaceContainerLowest
            ),
            elevation = CardDefaults.cardElevation(
                defaultElevation = 0.dp
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Folder icon with color background - same style as BoardCard
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Box(
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                // Folder info
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = folder.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else
                            MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Feeds count info
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.RssFeed,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "$feedCount ${if (feedCount == 1) "feed" else "feeds"}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Unread/Search results badge
                if (totalUnread > 0) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSearching) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ) {
                        Text(
                            text = if (totalUnread > 999) "999+" else totalUnread.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSearching) {
                                MaterialTheme.colorScheme.onTertiary
                            } else {
                                MaterialTheme.colorScheme.onPrimary
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                // Animated chevron
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(24.dp)
                        .rotate(chevronRotation)
                )
            }
        }

        // Show feeds in folder when expanded with animation
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
            exit = shrinkVertically(animationSpec = tween(300)) + fadeOut(animationSpec = tween(200))
        ) {
            Column(
                modifier = Modifier.padding(top = 8.dp, start = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                feedsInFolder.forEach { feed ->
                    NewsFeedItem(
                        feed = feed,
                        isSelected = selectedFeed?.id == feed.id,
                        onClick = { onFeedClick(feed) },
                        searchResultCount = if (isSearching) searchResultCountByFeed[feed.id] ?: 0 else null
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedFavicon(
    faviconLink: String?,
    isSelected: Boolean,
    size: Int
) {
    val iconTint = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.primary
    }

    if (!faviconLink.isNullOrBlank()) {
        SubcomposeAsyncImage(
            model = faviconLink,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size.dp)
                .clip(RoundedCornerShape(4.dp)),
            loading = {
                RssFeedIcon(tint = iconTint, size = size)
            },
            error = {
                RssFeedIcon(tint = iconTint, size = size)
            },
            success = {
                SubcomposeAsyncImageContent()
            }
        )
    } else {
        RssFeedIcon(tint = iconTint, size = size)
    }
}

@Composable
private fun RssFeedIcon(
    tint: androidx.compose.ui.graphics.Color,
    size: Int
) {
    Icon(
        imageVector = Icons.Default.RssFeed,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(size.dp)
    )
}
