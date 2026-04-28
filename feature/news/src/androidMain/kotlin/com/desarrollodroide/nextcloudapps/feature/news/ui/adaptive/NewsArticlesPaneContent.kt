package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsListContent
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import kotlinx.coroutines.launch
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurBottomBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopFadeOverlay
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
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
    folders: List<NewsFolder>,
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
    onSyncPendingChanges: () -> Unit = {},
    onFeedChange: ((NewsFeed) -> Unit)? = null
) {
    var showSortMenu by remember { mutableStateOf(false) }
    val scrollScope = rememberCoroutineScope()

    // --- Local filter state for within-feed/folder filtering ---
    // Keyed on feed/folder so it auto-resets when switching context.
    val hasFeedOrFolder = selectedFeed != null || selectedFolder != null
    var localFilter by remember(selectedFeed?.id, selectedFolder?.id) {
        mutableStateOf(NewsFilter.ALL)
    }

    // Active filter: local when viewing a feed/folder, global otherwise
    val activeFilter = if (hasFeedOrFolder) localFilter else currentFilter

    // NOTE: Scroll-to-top on feed/folder/global-filter change is handled in the stable
    // parent NewsAdaptiveScreen via snapshotFlow on uiState. Here we only scroll on
    // explicit user actions (filter pill clicks, sort change) since those change
    // LOCAL state that the parent can't observe.

    // Calculate previous/next feeds for arrow navigation
    // Only feeds with unread articles, sorted matching sidebar visual order:
    // root feeds first by title, then folder feeds grouped by folder NAME (alphabetical)
    val folderNameMap = remember(folders) {
        folders.associate { it.id to it.name.lowercase() }
    }
    val currentFeedId = selectedFeed?.id
    val sortedFeeds = remember(feeds, folders, currentFeedId) {
        feeds.filter { it.unreadCount > 0 || it.id == currentFeedId }
            .sortedWith(
                compareBy<NewsFeed> { if (it.folderId == null || it.folderId == 0L) 0 else 1 }
                    .thenBy { folderNameMap[it.folderId] ?: "" }
                    .thenBy { it.title.lowercase() }
            )
    }
    val currentFeedIndex = remember(sortedFeeds, selectedFeed?.id) {
        if (selectedFeed != null) sortedFeeds.indexOfFirst { it.id == selectedFeed.id } else -1
    }
    val previousFeed = if (currentFeedIndex > 0) sortedFeeds[currentFeedIndex - 1] else null
    val nextFeed = if (currentFeedIndex in 0 until sortedFeeds.lastIndex) sortedFeeds[currentFeedIndex + 1] else null

    // Apply local in-memory filter when viewing a specific feed/folder
    val displayedItems = remember(items, activeFilter) {
        when (activeFilter) {
            NewsFilter.ALL -> items
            NewsFilter.UNREAD -> items.filter { it.unread }
            NewsFilter.STARRED -> items.filter { it.starred }
        }
    }

    // Compute counts for filter badges
    val unreadCount = if (hasFeedOrFolder) items.count { it.unread } else totalUnreadCount
    val starredCount = if (hasFeedOrFolder) items.count { it.starred } else totalStarredCount

    val title = when {
        selectedFeed != null -> selectedFeed.title
        selectedFolder != null -> selectedFolder.name
        currentFilter == NewsFilter.STARRED -> "Starred"
        currentFilter == NewsFilter.UNREAD -> "Unread"
        else -> "Articles"
    }

    val backdropBlur = rememberBackdropBlurState()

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
                BackdropBlurTopBar(state = backdropBlur) {
                    TopAppBar(
                        title = {
                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (unreadCount > 0) {
                                Text(
                                    text = "$unreadCount unread",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                )
                            }
                        }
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
                        // Feed navigation arrows
                        if (selectedFeed != null && onFeedChange != null) {
                            FilledIconButton(
                                onClick = { previousFeed?.let { onFeedChange(it) } },
                                enabled = previousFeed != null,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                    contentDescription = "Previous feed"
                                )
                            }
                            FilledIconButton(
                                onClick = { nextFeed?.let { onFeedChange(it) } },
                                enabled = nextFeed != null,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = "Next feed"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (backdropBlur.isSupported) {
                            Color.Transparent
                        } else {
                            MaterialTheme.colorScheme.background.copy(alpha = 0.01f)
                        },
                        scrolledContainerColor = if (backdropBlur.isSupported) {
                            Color.Transparent
                        } else {
                            MaterialTheme.colorScheme.background.copy(alpha = 0.01f)
                        }
                    )
                )
                }
            },
            bottomBar = {
                BackdropBlurBottomBar(state = backdropBlur) {
                // Polished filter bar with custom pill buttons
                Column {
                    if (!backdropBlur.isSupported) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Filter pills — scroll to top on local filter change
                        // (global filter changes are handled by the parent's snapshotFlow)
                        FilterPill(
                            label = "All",
                            icon = Icons.Outlined.Inbox,
                            selected = activeFilter == NewsFilter.ALL,
                            onClick = {
                                if (hasFeedOrFolder) {
                                    localFilter = NewsFilter.ALL
                                    scrollScope.launch { articlesListState.scrollToItem(0) }
                                } else {
                                    onFilterChange(NewsFilter.ALL)
                                }
                            }
                        )
                        FilterPill(
                            label = "Unread",
                            icon = Icons.Outlined.MarkEmailUnread,
                            selected = activeFilter == NewsFilter.UNREAD,
                            count = unreadCount,
                            onClick = {
                                if (hasFeedOrFolder) {
                                    localFilter = NewsFilter.UNREAD
                                    scrollScope.launch { articlesListState.scrollToItem(0) }
                                } else {
                                    onFilterChange(NewsFilter.UNREAD)
                                }
                            }
                        )
                        FilterPill(
                            label = "Starred",
                            icon = Icons.Outlined.StarOutline,
                            selected = activeFilter == NewsFilter.STARRED,
                            count = starredCount,
                            onClick = {
                                if (hasFeedOrFolder) {
                                    localFilter = NewsFilter.STARRED
                                    scrollScope.launch { articlesListState.scrollToItem(0) }
                                } else {
                                    onFilterChange(NewsFilter.STARRED)
                                }
                            }
                        )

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
                                            scrollScope.launch { articlesListState.scrollToItem(0) }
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
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            val bottomInset = paddingValues.calculateBottomPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        // When blur is on, content scrolls under both bars (no padding here)
                        // and the LazyColumn's contentPadding handles the offset for items.
                        top = if (backdropBlur.isSupported) 0.dp else topInset,
                        bottom = if (backdropBlur.isSupported) 0.dp else bottomInset
                    )
                    .backdropBlurSource(backdropBlur)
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
                    modifier = Modifier.fillMaxSize(),
                    topPadding = if (backdropBlur.isSupported) {
                        PaddingValues(top = topInset)
                    } else {
                        PaddingValues(0.dp)
                    },
                    bottomPadding = if (backdropBlur.isSupported) {
                        PaddingValues(bottom = bottomInset)
                    } else {
                        PaddingValues(0.dp)
                    }
                )
                // Fade overlay only when no backdrop blur (blur already provides separation)
                if (!backdropBlur.isSupported) {
                    TopFadeOverlay(modifier = Modifier.align(Alignment.TopCenter))
                }
            }
        }
    }
}

// ── Custom pill-shaped filter button ─────────────────────────────────────────

/**
 * A pill-shaped filter toggle inspired by Twine's PostTypePill.
 * Uses animated color transitions for a polished feel.
 */
@Composable
private fun FilterPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (selected)
            MaterialTheme.colorScheme.primaryContainer
        else
            MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pillBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected)
            MaterialTheme.colorScheme.onPrimaryContainer
        else
            MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pillContent"
    )

    Surface(
        onClick = onClick,
        modifier = modifier.height(34.dp),
        shape = RoundedCornerShape(50),
        color = backgroundColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
            // Show badge count for Unread/Starred
            if (count != null && count > 0) {
                Text(
                    text = formatCount(count),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = contentColor.copy(alpha = 0.65f)
                )
            }
        }
    }
}

// ── Utilities ────────────────────────────────────────────────────────────────

private fun formatCount(count: Int): String = when {
    count > 999 -> "${count / 1000}k"
    count > 99 -> "99+"
    else -> count.toString()
}
