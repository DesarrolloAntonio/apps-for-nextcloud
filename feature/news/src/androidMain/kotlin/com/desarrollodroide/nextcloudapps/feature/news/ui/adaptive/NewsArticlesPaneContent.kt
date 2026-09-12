package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.CloudOff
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
import com.desarrollodroide.nextcloudapps.feature.ui.components.SyncIconButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsListContent
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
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
    onFeedChange: ((NewsFeed) -> Unit)? = null,
    /**
     * Aviso de error, o null (QA-A13-02).
     *
     * Este panel no tenía **ninguna** UI de error: un refresco o un sync que fallan desde la lista
     * de artículos no decían nada, y lo que se hace desde aquí —marcar leído, marcar todo leído—
     * tampoco. El aviso que sí existía vivía en el panel de feeds, que en el teléfono ni se ve.
     */
    error: String? = null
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

    // Apply local in-memory filter when viewing a specific feed/folder
    // QA-A4-11: sin feed ni carpeta lo que llega YA viene filtrado por el ViewModel, con la
    // reposición de lo recién leído incluida; filtrar otra vez aquí la tiraba.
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
        currentFilter == NewsFilter.STARRED -> "Starred"
        currentFilter == NewsFilter.UNREAD -> "Unread"
        else -> "Articles"
    }

    val backdropBlur = rememberBackdropBlurState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        // Brand wash now lives inside the Scaffold body (and inside the Haze
        // source) so the blurred bars actually pick it up. Legacy
        // `GradientBackground()` removed to avoid double-tinting.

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
                        // AND-759: el botón de sincronizar también aquí dentro, como en iOS
                        // (`NewsArticlesView`): estando dentro de un feed es donde se marcan cosas
                        // como leídas, y era donde más raro resultaba no tener dónde empujarlas.
                        //
                        // La condición lleva `|| isSyncing` a propósito, igual que iOS: sin eso el
                        // botón desaparece a mitad de la animación en cuanto el contador baja a 0.
                        if (pendingSyncCount > 0 || isSyncing) {
                            SyncIconButton(
                                isSyncing = isSyncing,
                                onClick = onSyncPendingChanges,
                                icon = Icons.Outlined.Sync,
                                contentDescription = "Sync pending changes",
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
                        // M3 Expressive HorizontalFloatingToolbar with three
                        // mutually-exclusive ToggleButtons (filters) followed
                        // by two IconButton actions. The trick to fit them all:
                        // only the SELECTED filter shows its label, the others
                        // are icon-only. Pattern lifted from the CaffeineHealth
                        // sample — `AnimatedVisibility(visible = selected)`
                        // expands horizontally for the active label.
                        HorizontalFloatingToolbar(expanded = true) {
                            data class FilterEntry(
                                val filter: NewsFilter,
                                val icon: ImageVector,
                                val label: String
                            )
                            val entries = listOf(
                                FilterEntry(NewsFilter.ALL, Icons.Outlined.Inbox, "All"),
                                FilterEntry(
                                    NewsFilter.UNREAD,
                                    Icons.Outlined.MarkEmailUnread,
                                    if (unreadCount > 0) "Unread ${compactCount(unreadCount)}" else "Unread"
                                ),
                                FilterEntry(
                                    NewsFilter.STARRED,
                                    Icons.Outlined.StarOutline,
                                    if (starredCount > 0) "Starred ${compactCount(starredCount)}" else "Starred"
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
                                        contentDescription = "Sort"
                                    )
                                }
                                AppDropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    NewsSortOption.entries.forEach { option ->
                                        AppDropdownMenuSelectableItem(
                                            text = option.displayName,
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
                                    contentDescription = "Mark all as read"
                                )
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
                if (error != null) {
                    ErrorBand(
                        error = error,
                        onRefresh = onRefresh,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = topInset + 8.dp, start = 12.dp, end = 12.dp)
                            .zIndex(1f)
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
                    // Sin esto la lista filtraba por el término pero **no sabía que había uno**, así
                    // que un feed con 34 artículos y una búsqueda sin resultados enseñaba «No
                    // articles yet» —como si estuviera vacío—. El estado bueno («No results for
                    // "x"») ya estaba escrito en `NewsListContent`; sólo faltaba pasarle el dato.
                    // Y en el teléfono es peor: el buscador vive en el panel de al lado, así que
                    // desde aquí ni se ve el término para poder borrarlo.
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
            }
        }
    }

    if (showMarkAllReadDialog) {
        val scopeLabel = when {
            selectedFeed != null -> selectedFeed.title
            selectedFolder != null -> selectedFolder.name
            currentFilter == NewsFilter.STARRED -> "Starred"
            else -> "all feeds"
        }
        AlertDialog(
            onDismissRequest = { showMarkAllReadDialog = false },
            icon = { Icon(Icons.Outlined.DoneAll, contentDescription = null) },
            title = { Text("Mark all as read?") },
            text = { Text("This marks every article in \"$scopeLabel\" as read. This can't be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMarkAllReadDialog = false
                        onMarkAllRead()
                    }
                ) {
                    Text("Mark all read")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMarkAllReadDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}


/**
 * Banda discreta de error sobre la lista de artículos (QA-A13-02).
 *
 * La misma forma que la del panel de feeds: no tapa el contenido cacheado, dice lo que ha pasado y
 * ofrece reintentar. Los fallos de sincronización llevan la frase amable; el resto dice lo suyo.
 */
@Composable
private fun ErrorBand(
    error: String,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (error.startsWith("Failed to sync")) {
                    "Couldn't sync — showing saved articles"
                } else {
                    error
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRefresh) {
                Text(text = "Retry", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}
