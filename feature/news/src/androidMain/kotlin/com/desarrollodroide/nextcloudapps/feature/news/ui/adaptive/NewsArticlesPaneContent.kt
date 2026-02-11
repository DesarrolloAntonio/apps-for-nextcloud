package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsListContent
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopFadeOverlay
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

/**
 * Content for the articles list pane in the adaptive layout.
 * Contains the TopAppBar, filters, and NewsListContent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsArticlesPaneContent(
    items: List<NewsItem>,
    feeds: List<NewsFeed>,
    selectedFeed: NewsFeed?,
    selectedFolder: NewsFolder?,
    selectedItem: NewsItem?,
    currentFilter: NewsFilter,
    currentSortOption: NewsSortOption,
    totalUnreadCount: Int,
    totalStarredCount: Int,
    isLoading: Boolean,
    isRefreshing: Boolean,
    settings: NewsSettings,
    isExpanded: Boolean,
    searchQuery: String = "",
    onItemClick: (NewsItem) -> Unit,
    onToggleItemRead: (Long, Boolean) -> Unit,
    onToggleItemStarred: (Long, Boolean) -> Unit,
    onShareItem: (NewsItem) -> Unit,
    onMarkAllRead: () -> Unit,
    onRefresh: () -> Unit,
    onFilterChange: (NewsFilter) -> Unit,
    onSortChange: (NewsSortOption) -> Unit,
    onScrollMarkAsRead: (List<Long>) -> Unit,
    onBackClick: (() -> Unit)?,
    pendingSyncCount: Int = 0,
    isSyncing: Boolean = false,
    onSyncPendingChanges: () -> Unit = {}
) {
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSortSubmenu by remember { mutableStateOf(false) }

    val title = when {
        selectedFeed != null -> selectedFeed.title
        selectedFolder != null -> selectedFolder.name
        currentFilter == NewsFilter.STARRED -> "Starred"
        currentFilter == NewsFilter.UNREAD -> "Unread"
        else -> "All Articles"
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        // Background gradient
        GradientBackground()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        if (onBackClick != null) {
                            FilledIconButton(
                                onClick = onBackClick,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        // Sync pending changes button (standalone — only visible when needed)
                        if (pendingSyncCount > 0) {
                            FilledIconButton(
                                onClick = onSyncPendingChanges,
                                enabled = !isSyncing,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudSync,
                                        contentDescription = "Sync pending changes"
                                    )
                                }
                            }
                        }

                        // Overflow menu: Filter + Sort + Mark all read
                        Box {
                            FilledIconButton(
                                onClick = { showOverflowMenu = true },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "More options"
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = {
                                    showOverflowMenu = false
                                    showSortSubmenu = false
                                }
                            ) {
                                // — Filter section —
                                DropdownMenuItem(
                                    text = { Text("All Articles") },
                                    onClick = {
                                        onFilterChange(NewsFilter.ALL)
                                        showOverflowMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Article, contentDescription = null)
                                    },
                                    trailingIcon = {
                                        if (currentFilter == NewsFilter.ALL) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Unread ($totalUnreadCount)") },
                                    onClick = {
                                        onFilterChange(NewsFilter.UNREAD)
                                        showOverflowMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.MarkEmailUnread, contentDescription = null)
                                    },
                                    trailingIcon = {
                                        if (currentFilter == NewsFilter.UNREAD) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Starred ($totalStarredCount)") },
                                    onClick = {
                                        onFilterChange(NewsFilter.STARRED)
                                        showOverflowMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Star, contentDescription = null)
                                    },
                                    trailingIcon = {
                                        if (currentFilter == NewsFilter.STARRED) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    }
                                )

                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                                // — Sort section —
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Sort: ${currentSortOption.displayName}",
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    onClick = { showSortSubmenu = !showSortSubmenu },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.SwapVert, contentDescription = null)
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = if (showSortSubmenu) Icons.Default.ExpandLess
                                                else Icons.Default.ExpandMore,
                                            contentDescription = null
                                        )
                                    }
                                )
                                if (showSortSubmenu) {
                                    NewsSortOption.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = option.displayName,
                                                    modifier = Modifier.padding(start = 16.dp)
                                                )
                                            },
                                            onClick = {
                                                onSortChange(option)
                                                showSortSubmenu = false
                                                showOverflowMenu = false
                                            },
                                            trailingIcon = {
                                                if (currentSortOption == option) {
                                                    Icon(Icons.Default.Check, contentDescription = null)
                                                }
                                            }
                                        )
                                    }
                                }

                                // — Mark all read —
                                if (items.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    DropdownMenuItem(
                                        text = { Text("Mark all as read") },
                                        onClick = {
                                            onMarkAllRead()
                                            showOverflowMenu = false
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.DoneAll, contentDescription = null)
                                        }
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.01f),
                        scrolledContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.01f)
                    )
                )
            }
        ) { paddingValues ->
            Box(modifier = Modifier.padding(top = paddingValues.calculateTopPadding())) {
                NewsListContent(
                    items = items,
                    feeds = feeds,
                    currentFilter = currentFilter,
                    selectedItem = selectedItem,
                    isLoading = isLoading,
                    isRefreshing = isRefreshing,
                    settings = settings,
                    onItemClick = onItemClick,
                    onToggleItemRead = onToggleItemRead,
                    onToggleItemStarred = onToggleItemStarred,
                    onShareItem = onShareItem,
                    onRefresh = onRefresh,
                    onScrollMarkAsRead = onScrollMarkAsRead,
                    markReadOnScroll = settings.markReadOnScroll,
                    modifier = Modifier.fillMaxSize()
                )
                // Fade overlay at top for visual separation from TopAppBar
                TopFadeOverlay(modifier = Modifier.align(Alignment.TopCenter))
            }
        }
    }
}
