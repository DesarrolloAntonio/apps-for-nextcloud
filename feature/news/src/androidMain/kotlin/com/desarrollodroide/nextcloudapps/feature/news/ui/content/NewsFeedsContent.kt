package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.SectionLabel
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsFeedItem
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsFolderItem
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.common.utils.compactCount

/**
 * Reusable content for the feeds list.
 * Can be used in both full-screen mode and as a pane in adaptive layouts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsFeedsContent(
    folders: List<NewsFolder>,
    /** F27: sincronizando; una carpeta sin feeds aún puede estar a medio llegar. */
    isSyncing: Boolean = false,
    feeds: List<NewsFeed>,
    selectedFeed: NewsFeed?,
    selectedFolder: NewsFolder?,
    currentFilter: NewsFilter,
    totalUnreadCount: Int,
    totalStarredCount: Int,
    isLoading: Boolean,
    isRefreshing: Boolean,
    /**
     * IOS-70: hace falta para no confundir «no he podido cargar» con «no tienes feeds».
     * Sin esto la lista vacía se pintaba igual en los dos casos.
     */
    error: String? = null,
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
    /** Qué hace el toque en una fila de carpeta (QA-A4-07). */
    folderTapBehavior: FolderTapBehavior = FolderTapBehavior.ENTIRE_ROW,
    onFolderRename: ((NewsFolder) -> Unit)? = null,
    onFolderDelete: ((NewsFolder) -> Unit)? = null,
    onFeedRename: ((NewsFeed) -> Unit)? = null,
    onFeedMove: ((NewsFeed) -> Unit)? = null,
    onFeedDelete: ((NewsFeed) -> Unit)? = null,
    modifier: Modifier = Modifier,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    topPadding: PaddingValues = PaddingValues(0.dp),
    initialSyncProgress: Int? = null,
    showRefreshIndicator: Boolean = true,
    feedsListState: LazyListState = rememberLazyListState()
) {
    val isSearching = searchQuery.isNotBlank()
    val focusManager = LocalFocusManager.current
    // Group feeds by folder
    val feedsByFolder = remember(feeds) {
        feeds.groupBy { it.folderId }
    }

    // Pull gesture always works; on tablet the spinning indicator is suppressed
    // (only the articles pane shows it) to avoid double indicators.
    // El spinner sólo acompaña al gesto. Un Retry (o la sync de entrada) también pone
    // `isRefreshing`, pero ahí ya se ve «Syncing feeds…» y salían dos indicadores.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) { if (!isRefreshing) pulled = false }
    val showSpinner = isRefreshing && pulled && showRefreshIndicator
    val pullToRefreshState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = showSpinner,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        state = pullToRefreshState,
        modifier = modifier.fillMaxSize(),
        // Push the spinner below the (blurred) top bar so it isn't
        // hidden/blurred behind it while pulling.
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullToRefreshState,
                isRefreshing = showSpinner,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topPadding.calculateTopPadding())
            )
        }
    ) {
        NewsFeedsInnerContent(
            isSyncing = isSyncing,
            isLoading = isLoading,
            feeds = feeds,
            folders = folders,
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
            error = error,
            onRefresh = onRefresh,
            expandedFolders = expandedFolders,
            onFeedClick = onFeedClick,
            onFolderClick = onFolderClick,
            onUnreadClick = onUnreadClick,
            onStarredClick = onStarredClick,
            onToggleFolderExpand = onToggleFolderExpand,
            folderTapBehavior = folderTapBehavior,
            onFolderRename = onFolderRename,
            onFolderDelete = onFolderDelete,
            onFeedRename = onFeedRename,
            onFeedMove = onFeedMove,
            onFeedDelete = onFeedDelete,
            bottomPadding = bottomPadding,
            topPadding = topPadding,
            isRefreshing = isRefreshing,
            initialSyncProgress = initialSyncProgress,
            focusManager = focusManager,
            feedsListState = feedsListState
        )
    }
}

@Composable
private fun NewsFeedsInnerContent(
    isLoading: Boolean,
    isSyncing: Boolean = false,
    error: String?,
    onRefresh: () -> Unit,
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
    folderTapBehavior: FolderTapBehavior = FolderTapBehavior.ENTIRE_ROW,
    onFolderRename: ((NewsFolder) -> Unit)? = null,
    onFolderDelete: ((NewsFolder) -> Unit)? = null,
    onFeedRename: ((NewsFeed) -> Unit)? = null,
    onFeedMove: ((NewsFeed) -> Unit)? = null,
    onFeedDelete: ((NewsFeed) -> Unit)? = null,
    bottomPadding: PaddingValues,
    topPadding: PaddingValues,
    initialSyncProgress: Int?,
    focusManager: androidx.compose.ui.focus.FocusManager,
    feedsListState: LazyListState = rememberLazyListState()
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

    // Placed here (not at pane level): while loading, the early-return above means
    // the search field doesn't exist yet, so a pane-level clear fires too early to
    // stop the focus grab that happens when the field finally composes.
    LazyColumn(
        state = feedsListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = topPadding.calculateTopPadding() + 16.dp,
            bottom = bottomPadding.calculateBottomPadding() + 16.dp
        ),
        // Tight spacing so connected-group folder cards visually touch and
        // read as one block. Section headers add their own top padding for
        // separation between sections.
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
            // QA 2026-08-11: un refresco que FALLA teniendo caché no decía nada de nada.
            //
            // El aviso de abajo (IOS-70) sólo se pinta con `feeds.isEmpty()`, o sea la primera
            // sincronización. Con feeds ya cacheados —el caso normal— `refresh()` ponía
            // `error = "Failed to sync: …"` y **ninguna pantalla lo leía**: tirabas de la lista,
            // el pull fallaba con `ConnectException` y no aparecía ni un mensaje. Comprobado en el
            // emulador con la wifi apagada: en el log salía «Pull failed», en pantalla nada.
            //
            // Esto es la otra mitad: una banda discreta arriba, sin tapar el contenido cacheado,
            // que es lo que el usuario sí quiere seguir viendo. `refresh()` limpia el error al
            // empezar el siguiente intento, así que desaparece sola.
            if (error != null && feeds.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer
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
                                // QA-A13-01: todos los errores se pintaban con esta misma frase,
                                // así que un «Failed to create feed: …» —que dice exactamente qué
                                // ha pasado— se anunciaba como si fuera un problema de red. Sólo
                                // los fallos de sincronización llevan la frase amable; el resto
                                // dice lo suyo.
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
                                Text(
                                    text = "Retry",
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            // Search bar
            item {
                FocusSink() // AND-749: evita que este campo se lleve el foco al entrar.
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
                        // surfaceContainer instead of surface so the bar is
                        // visibly distinct from the canvas without using
                        // elevation (which looks bad on Android M3 anyway).
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                SectionLabel("Quick Access")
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
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                    ) {
                        Text(
                            text = if (isLoading || isRefreshing) "Syncing feeds…" else "Folders",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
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

                itemsIndexed(folders, key = { _, f -> "folder_${f.id}" }) { index, folder ->
                    val feedsInFolder = feedsByFolder[folder.id] ?: emptyList()
                    val isExpanded = expandedFolders.contains(folder.id)
                    // Connected-list group shape: outer corners stay round,
                    // inner edges between siblings stay tight so the folders
                    // read as one block (M3 Expressive list reference).
                    val position = when {
                        folders.size == 1 -> ListGroupPosition.Single
                        index == 0 -> ListGroupPosition.Top
                        index == folders.lastIndex -> ListGroupPosition.Bottom
                        else -> ListGroupPosition.Middle
                    }

                    NewsFolderItem(
                        folder = folder,
                        feedsInFolder = feedsInFolder,
                        countStillLoading = isSyncing && feedsInFolder.isEmpty(),
                        isSelected = selectedFolder?.id == folder.id,
                        isExpanded = isExpanded,
                        onFolderClick = {
                            // El tap pliega y despliega…
                            onToggleFolderExpand(folder.id)
                        },
                        // …y la pulsación larga abre la carpeta (QA-A4-06), que es lo que
                        // prometen los ajustes y lo único que enciende `SelectFolder`.
                        onFolderLongClick = { onFolderClick(folder) },
                        tapBehavior = folderTapBehavior,
                        onFeedClick = onFeedClick,
                        selectedFeed = selectedFeed,
                        searchResultCountByFeed = searchResultCountByFeed,
                        position = position,
                        onRename = onFolderRename?.let { rename -> { rename(folder) } },
                        onDelete = onFolderDelete?.let { delete -> { delete(folder) } },
                        onFeedRename = onFeedRename,
                        onFeedMove = onFeedMove,
                        onFeedDelete = onFeedDelete
                    )
                }
            }

            // Feeds without folder
            val feedsWithoutFolder = feedsByFolder[null] ?: emptyList()
            if (feedsWithoutFolder.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    SectionLabel("Feeds")
                }

                items(feedsWithoutFolder, key = { "feed_${it.id}" }) { feed ->
                    NewsFeedItem(
                        feed = feed,
                        isSelected = selectedFeed?.id == feed.id,
                        onClick = { onFeedClick(feed) },
                        searchResultCount = if (isSearching) searchResultCountByFeed[feed.id] ?: 0 else null,
                        onRename = onFeedRename?.let { cb -> { cb(feed) } },
                        onMove = onFeedMove?.let { cb -> { cb(feed) } },
                        onDelete = onFeedDelete?.let { cb -> { cb(feed) } }
                    )
                }
            }

        // IOS-70: un fallo de sincronización NO es "no tienes feeds". Antes las dos situaciones
        // pintaban lo mismo, así que si la primera sincronización fallaba y la caché estaba vacía la
        // app invitaba a crear un feed que a lo mejor ya existe en el servidor.
        if (feeds.isEmpty() && !isLoading && error != null) {
            item {
                Spacer(modifier = Modifier.height(32.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Couldn't load your feeds",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = onRefresh) { Text("Retry") }
                }
            }
        }

        // Empty state — de verdad no hay nada que enseñar y nada ha fallado.
        if (feeds.isEmpty() && !isLoading && error == null) {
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
            MaterialTheme.colorScheme.surfaceContainer
        },
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )

            if (count > 0) {
                // Pill badge — full-rounded for an Expressive feel that
                // matches the larger, rounder pill the row sits on.
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isSearching) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                ) {
                    Text(
                        text = compactCount(count),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSearching) {
                            MaterialTheme.colorScheme.onTertiary
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
