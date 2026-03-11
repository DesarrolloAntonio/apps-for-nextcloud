package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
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
 * Contains the TopAppBar, inline filter bar, and NewsListContent.
 *
 * Filter behavior:
 * - When viewing a specific feed/folder: filters are LOCAL (applied in-memory).
 *   This prevents clearing the feed selection when toggling Unread/Starred.
 * - When viewing a global quick filter (Unread/Starred from sidebar): uses ViewModel filter.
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
    articlesListState: LazyListState = rememberLazyListState(),
    pendingSyncCount: Int = 0,
    isSyncing: Boolean = false,
    onSyncPendingChanges: () -> Unit = {}
) {
    var showSortMenu by remember { mutableStateOf(false) }

    // --- Local filter state for within-feed/folder filtering ---
    var localFilter by remember { mutableStateOf(NewsFilter.ALL) }
    val hasFeedOrFolder = selectedFeed != null || selectedFolder != null

    // Reset local filter when feed/folder context changes
    LaunchedEffect(selectedFeed?.id, selectedFolder?.id) {
        localFilter = NewsFilter.ALL
    }

    // Active filter: local when viewing a feed/folder, global otherwise
    val activeFilter = if (hasFeedOrFolder) localFilter else currentFilter

    // Apply local in-memory filter when viewing a specific feed/folder
    val displayedItems = remember(items, activeFilter) {
        when (activeFilter) {
            NewsFilter.ALL -> items
            NewsFilter.UNREAD -> items.filter { it.unread }
            NewsFilter.STARRED -> items.filter { it.starred }
        }
    }

    val title = when {
        selectedFeed != null -> selectedFeed.title
        selectedFolder != null -> selectedFolder.name
        currentFilter == NewsFilter.STARRED -> "Starred"
        currentFilter == NewsFilter.UNREAD -> "Unread"
        else -> "Articles"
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
                        // Sync pending changes button (only visible when needed)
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
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.01f),
                        scrolledContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.01f)
                    )
                )
            },
            bottomBar = {
                // Inline filter bar: FilterChips + Sort + Mark all read
                Surface(
                    tonalElevation = 2.dp,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Filter chips (All | Unread | Starred)
                        NewsFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = {
                                    if (hasFeedOrFolder) {
                                        localFilter = filter
                                    } else {
                                        onFilterChange(filter)
                                    }
                                },
                                label = {
                                    Text(
                                        text = when (filter) {
                                            NewsFilter.ALL -> "All"
                                            NewsFilter.UNREAD -> "Unread"
                                            NewsFilter.STARRED -> "Starred"
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (filter) {
                                            NewsFilter.ALL -> Icons.Outlined.AllInbox
                                            NewsFilter.UNREAD -> Icons.Outlined.MarkEmailUnread
                                            NewsFilter.STARRED -> Icons.Outlined.StarOutline
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier.height(36.dp)
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Sort button with dropdown
                        Box {
                            FilledTonalIconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SwapVert,
                                    contentDescription = "Sort",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                NewsSortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.displayName) },
                                        onClick = {
                                            onSortChange(option)
                                            showSortMenu = false
                                        },
                                        leadingIcon = {
                                            if (currentSortOption == option) {
                                                Icon(
                                                    Icons.Outlined.Check,
                                                    contentDescription = null
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Mark all as read button
                        FilledTonalIconButton(
                            onClick = onMarkAllRead,
                            enabled = displayedItems.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DoneAll,
                                contentDescription = "Mark all as read",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier.padding(
                    top = paddingValues.calculateTopPadding(),
                    bottom = paddingValues.calculateBottomPadding()
                )
            ) {
                NewsListContent(
                    items = displayedItems,
                    feeds = feeds,
                    currentFilter = activeFilter,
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
                    listState = articlesListState,
                    modifier = Modifier.fillMaxSize()
                )
                // Fade overlay at top for visual separation from TopAppBar
                TopFadeOverlay(modifier = Modifier.align(Alignment.TopCenter))
            }
        }
    }
}
