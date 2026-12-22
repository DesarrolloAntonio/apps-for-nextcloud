package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsErrorBanner
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.label
import com.desarrollodroide.nextcloudapps.feature.ui.components.SyncIconButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsListContent
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.common.utils.compactCount

/**
 * Content for the articles list pane in the adaptive layout.
 * Contains the TopAppBar, inline filter bar, and NewsListContent.
 *
 * Filter behavior:
 * - When viewing a specific feed/folder: filters are LOCAL (applied in-memory).
 *   This prevents clearing the feed selection when toggling Unread/Starred.
 * - When viewing a global quick filter (Unread/Starred from sidebar): uses ViewModel filter.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NewsArticlesPaneContent(
    items: List<NewsItem>,
    feeds: List<NewsFeed>,
    folders: List<NewsFolder>,
    selectedFeed: NewsFeed?,
    selectedFolder: NewsFolder?,
    selectedItem: NewsItem?,
    currentFilter: NewsFilter,
    /** Within-feed/folder filter — hoisted to NewsAdaptiveScreen so the article
     * detail's prev/next navigation can mirror the displayed list. */
    localFilter: NewsFilter,
    onLocalFilterChange: (NewsFilter) -> Unit,
    currentSortOption: NewsSortOption,
    totalUnreadCount: Int,
    totalStarredCount: Int,
    isLoading: Boolean,
    isRefreshing: Boolean,
    settings: NewsSettings,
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
    onFeedChange: ((NewsFeed) -> Unit)? = null,
    /** What failed, or null. On a phone the feeds pane, which also says it, is not on screen. */
    error: UiText? = null,
    onDismissError: () -> Unit = {}
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showMarkAllReadDialog by remember { mutableStateOf(false) }
    val scrollScope = rememberCoroutineScope()

    val hasFeedOrFolder = selectedFeed != null || selectedFolder != null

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

    // Apply the local filter when viewing a feed or a folder. Otherwise what arrives is ALREADY filtered by the
    // ViewModel, which keeps the just-read articles, and filtering again here would drop them.
    val displayedItems = remember(items, activeFilter, hasFeedOrFolder) {
        if (!hasFeedOrFolder) {
            items
        } else {
            when (activeFilter) {
                NewsFilter.ALL -> items
                NewsFilter.UNREAD -> items.filter { it.unread }
                NewsFilter.STARRED -> items.filter { it.starred }
            }
        }
    }

    // Compute counts for filter badges
    val unreadCount = if (hasFeedOrFolder) items.count { it.unread } else totalUnreadCount
    val starredCount = if (hasFeedOrFolder) items.count { it.starred } else totalStarredCount

    val title = when {
        selectedFeed != null -> selectedFeed.title
        selectedFolder != null -> selectedFolder.name
        currentFilter == NewsFilter.STARRED -> stringResource(R.string.news_starred)
        currentFilter == NewsFilter.UNREAD -> stringResource(R.string.news_unread)
        else -> stringResource(R.string.news_articles)
    }

    val backdropBlur = rememberBackdropBlurState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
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
                                    text = pluralStringResource(R.plurals.news_unread_count, unreadCount, unreadCount),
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
                                    contentDescription = stringResource(UiR.string.common_back)
                                )
                            }
                        }
                    },
                    actions = {
                        // Inside a feed is where things get marked as read, so the sync button is here too, as on iOS.
                        //
                        // `|| isSyncing`: otherwise it would disappear halfway through the
                        // animation when the counter drops to 0.
                        if (pendingSyncCount > 0 || isSyncing) {
                            SyncIconButton(
                                isSyncing = isSyncing,
                                onClick = onSyncPendingChanges,
                                icon = Icons.Outlined.Sync,
                                contentDescription = stringResource(UiR.string.common_sync_pending_changes),
                                count = pendingSyncCount
                            )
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
                                    contentDescription = stringResource(R.string.news_previous_feed)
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
                                    contentDescription = stringResource(R.string.news_next_feed)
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
                // No BackdropBlur here on purpose: the
                // `HorizontalFloatingToolbar` ships its own pill container,
                // so adding a frosted bar behind it would double-paint
                // and dim the toolbar's own colour.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                        // Three mutually-exclusive ToggleButtons (filters) followed by two IconButton actions. To fit
                        // them all, only the SELECTED filter shows its label, which `AnimatedVisibility` expands
                        // horizontally, as in the CaffeineHealth app.
                        HorizontalFloatingToolbar(expanded = true) {
                            data class FilterEntry(
                                val filter: NewsFilter,
                                val icon: ImageVector,
                                val label: String
                            )
                            val entries = listOf(
                                FilterEntry(
                                    NewsFilter.ALL,
                                    Icons.Outlined.Inbox,
                                    stringResource(UiR.string.common_all)
                                ),
                                FilterEntry(
                                    NewsFilter.UNREAD,
                                    Icons.Outlined.MarkEmailUnread,
                                    if (unreadCount > 0) {
                                        stringResource(R.string.news_unread_with_count, compactCount(unreadCount))
                                    } else {
                                        stringResource(R.string.news_unread)
                                    }
                                ),
                                FilterEntry(
                                    NewsFilter.STARRED,
                                    Icons.Outlined.StarOutline,
                                    if (starredCount > 0) {
                                        stringResource(R.string.news_starred_with_count, compactCount(starredCount))
                                    } else {
                                        stringResource(R.string.news_starred)
                                    }
                                )
                            )
                            entries.forEach { entry ->
                                val selected = activeFilter == entry.filter
                                ToggleButton(
                                    checked = selected,
                                    onCheckedChange = { isChecked ->
                                        if (!isChecked) return@ToggleButton
                                        if (hasFeedOrFolder) {
                                            onLocalFilterChange(entry.filter)
                                            scrollScope.launch { articlesListState.scrollToItem(0) }
                                        } else {
                                            onFilterChange(entry.filter)
                                        }
                                    },
                                    shapes = ToggleButtonDefaults.shapes(
                                        shape = CircleShape,
                                        pressedShape = CircleShape,
                                        checkedShape = CircleShape
                                    )
                                ) {
                                    Icon(
                                        imageVector = entry.icon,
                                        contentDescription = entry.label
                                    )
                                    AnimatedVisibility(
                                        visible = selected,
                                        enter = expandHorizontally(
                                            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                                        ),
                                        exit = shrinkHorizontally(
                                            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                                        )
                                    ) {
                                        Text(
                                            text = entry.label,
                                            modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Box {
                                IconButton(onClick = { showSortMenu = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.SwapVert,
                                        contentDescription = stringResource(UiR.string.common_sort)
                                    )
                                }
                                AppDropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    NewsSortOption.entries.forEach { option ->
                                        AppDropdownMenuSelectableItem(
                                            text = stringResource(option.label),
                                            selected = currentSortOption == option,
                                            onClick = {
                                                onSortChange(option)
                                                showSortMenu = false
                                                scrollScope.launch { articlesListState.scrollToItem(0) }
                                            }
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { showMarkAllReadDialog = true },
                                enabled = displayedItems.isNotEmpty()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DoneAll,
                                    contentDescription = stringResource(R.string.news_mark_all_as_read)
                                )
                            }
                        }
                    }
                }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            val bottomInset = paddingValues.calculateBottomPadding()
            // What is left for the content to keep clear of the top bar.
            val topPadding = if (backdropBlur.isSupported) topInset else 0.dp
            Column(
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
                if (error != null) {
                    NewsErrorBanner(
                        error = error,
                        onRetry = onRefresh,
                        onDismiss = onDismissError,
                        // Above the list and not over it: it would hide the first article.
                        modifier = Modifier.padding(top = topPadding + 8.dp, start = 12.dp, end = 12.dp)
                    )
                }

                NewsListContent(
                    items = displayedItems,
                    feeds = feeds,
                    currentFilter = activeFilter,
                    selectedItem = selectedItem,
                    isLoading = isLoading,
                    isRefreshing = isRefreshing,
                    settings = settings,
                    // So that a search with no matches says "No results for "x"" and not "No articles yet". On a phone
                    // the search box is in the other pane, so the term is not visible from here.
                    searchQuery = searchQuery,
                    onItemClick = onItemClick,
                    onToggleItemRead = onToggleItemRead,
                    onToggleItemStarred = onToggleItemStarred,
                    onShareItem = onShareItem,
                    onRefresh = onRefresh,
                    onScrollMarkAsRead = onScrollMarkAsRead,
                    markReadOnScroll = settings.markReadOnScroll,
                    listState = articlesListState,
                    // Hide the per-item feed name when the user is already
                    // looking at a single feed (avoids repeating the same
                    // string on every card). Show it on global views and
                    // when searching, where items mix from multiple feeds.
                    showFeedTitle = selectedFeed == null || searchQuery.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    topPadding = PaddingValues(top = if (error != null) 0.dp else topPadding),
                    bottomPadding = if (backdropBlur.isSupported) {
                        PaddingValues(bottom = bottomInset)
                    } else {
                        PaddingValues(0.dp)
                    }
                )
            }
        }
    }

    if (showMarkAllReadDialog) {
        val scope = when {
            searchQuery.isNotBlank() -> stringResource(R.string.news_this_list)
            selectedFeed != null -> "\"${selectedFeed.title}\""
            selectedFolder != null -> "\"${selectedFolder.name}\""
            currentFilter == NewsFilter.STARRED -> stringResource(R.string.news_starred_quoted)
            else -> stringResource(R.string.news_all_feeds)
        }
        AlertDialog(
            onDismissRequest = { showMarkAllReadDialog = false },
            icon = { Icon(Icons.Outlined.DoneAll, contentDescription = null) },
            title = { Text(stringResource(R.string.news_mark_all_as_read_question)) },
            text = { Text(stringResource(R.string.news_this_marks_every_article_in_as_read_this, scope)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMarkAllReadDialog = false
                        onMarkAllRead()
                    }
                ) {
                    Text(stringResource(R.string.news_mark_all_read))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMarkAllReadDialog = false }) {
                    Text(stringResource(UiR.string.common_cancel))
                }
            }
        )
    }
}
