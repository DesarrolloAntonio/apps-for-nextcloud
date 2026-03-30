package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkGridCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BulkEditingBar
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.EmptyBookmarksContent
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.FolderCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

/**
 * Content pane for the bookmarks adaptive layout.
 * Shows the bookmarks list/grid with search, tag chips, and folder navigation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksContentPaneContent(
    bookmarks: List<Bookmark>,
    folders: List<Folder>,
    currentFolderChildren: List<Folder>,
    tags: List<String>,
    selectedFolder: Folder?,
    selectedTags: Set<String>,
    folderStack: List<Folder>,
    activeFilter: BookmarkFilter,
    searchQuery: String,
    sortBy: BookmarkSortBy,
    viewMode: BookmarkViewMode,
    isLoading: Boolean,
    error: String?,
    isBulkMode: Boolean,
    selectedBookmarks: Set<Int>,
    isExpanded: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSortByChange: (BookmarkSortBy) -> Unit,
    onViewModeChange: (BookmarkViewMode) -> Unit,
    onBookmarkClick: (Bookmark) -> Unit,
    onBookmarkLongClick: (Int) -> Unit,
    onFolderClick: (Folder) -> Unit,
    onNavigateUp: () -> Boolean,
    onRefresh: () -> Unit,
    onCreateBookmark: () -> Unit,
    onTagToggled: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onBulkDelete: () -> Unit,
    onBulkMove: () -> Unit,
    onBulkTag: () -> Unit,
    onBackClick: (() -> Unit)?,
    onActionClick: (BookmarkAction) -> Unit
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showFab by remember { mutableStateOf(true) }
    var previousScrollOffset by remember { mutableStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }

    // When inside a folder, show only tags from bookmarks in that folder
    val displayTags = remember(bookmarks, selectedFolder, tags) {
        if (selectedFolder != null) {
            bookmarks.flatMap { it.tags }.distinct().sorted()
        } else {
            tags
        }
    }

    // Snackbar
    val snackbarHostState = remember { SnackbarHostState() }

    // Handle refresh completion
    LaunchedEffect(isLoading) {
        if (!isLoading) {
            isRefreshing = false
        }
    }

    val screenTitle = when {
        activeFilter == BookmarkFilter.RECENT -> "Recent"
        activeFilter == BookmarkFilter.FREQUENTLY_CLICKED -> "Frequently Clicked"
        activeFilter == BookmarkFilter.SHARED_WITH_YOU -> "Shared with You"
        activeFilter == BookmarkFilter.DUPLICATED -> "Duplicated"
        activeFilter == BookmarkFilter.BROKEN_LINKS -> "Broken Links"
        selectedFolder != null -> selectedFolder.title
        else -> "Bookmarks"
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        GradientBackground()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    if (isBulkMode) {
                        BulkEditingBar(
                            selectedCount = selectedBookmarks.size,
                            onSelectAll = onSelectAll,
                            onClearSelection = onClearSelection,
                            onDelete = onBulkDelete,
                            onMoveToFolder = onBulkMove,
                            onAddTags = onBulkTag
                        )
                    } else {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        text = screenTitle,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    // Breadcrumb for folder navigation (only shown when nested)
                                    if (selectedFolder != null && folderStack.isNotEmpty()) {
                                        val breadcrumb = folderStack.joinToString(" > ") { it.title }
                                        Text(
                                            text = breadcrumb,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            },
                            navigationIcon = {
                                if (selectedFolder != null) {
                                    IconButton(onClick = {
                                        if (!onNavigateUp()) {
                                            onBackClick?.invoke()
                                        }
                                    }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                } else if (onBackClick != null) {
                                    IconButton(onClick = onBackClick) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                            },
                            actions = {
                                // View mode toggle
                                FilledIconButton(
                                    onClick = {
                                        onViewModeChange(
                                            if (viewMode == BookmarkViewMode.GRID)
                                                BookmarkViewMode.LIST
                                            else
                                                BookmarkViewMode.GRID
                                        )
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (viewMode == BookmarkViewMode.GRID)
                                            Icons.AutoMirrored.Filled.ViewList
                                        else
                                            Icons.Default.GridView,
                                        contentDescription = "Toggle view"
                                    )
                                }

                                // Sort button
                                FilledIconButton(
                                    onClick = { showSortMenu = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = "Sort"
                                    )
                                }

                                val effectiveSortBy = when (activeFilter) {
                                    BookmarkFilter.FREQUENTLY_CLICKED -> BookmarkSortBy.CLICK_COUNT
                                    BookmarkFilter.RECENT -> BookmarkSortBy.ADDED
                                    else -> sortBy
                                }

                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    BookmarkSortBy.entries.forEach { sort ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    when (sort) {
                                                        BookmarkSortBy.LAST_MODIFIED -> "Last Modified"
                                                        BookmarkSortBy.TITLE -> "Title"
                                                        BookmarkSortBy.URL -> "URL"
                                                        BookmarkSortBy.CLICK_COUNT -> "Most Visited"
                                                        BookmarkSortBy.ADDED -> "Date Added"
                                                    }
                                                )
                                            },
                                            onClick = {
                                                onSortByChange(sort)
                                                showSortMenu = false
                                            },
                                            leadingIcon = {
                                                if (effectiveSortBy == sort) {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent
                            )
                        )
                    }

                    // Search bar
                    if (!isBulkMode) {
                        TextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 8.dp),
                            placeholder = {
                                Text(
                                    text = "Search bookmarks...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = "Search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") }
                                    ) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "Clear search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            shape = RoundedCornerShape(28.dp),
                            singleLine = true
                        )

                        // Tags filter (horizontal scrollable) — shows only local tags when in a folder
                        if (displayTags.isNotEmpty() && activeFilter == BookmarkFilter.ALL) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(displayTags) { tag ->
                                    FilterChip(
                                        selected = selectedTags.contains(tag),
                                        onClick = { onTagToggled(tag) },
                                        label = { Text(tag) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = showFab && !isLoading && error == null && !isBulkMode,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it * 2 }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it * 2 })
                ) {
                    FloatingActionButton(
                        onClick = onCreateBookmark,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Bookmark"
                        )
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when {
                    isLoading && bookmarks.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    error != null -> {
                        ErrorContent(
                            error = error,
                            onRetry = onRefresh
                        )
                    }

                    bookmarks.isEmpty() && !isLoading -> {
                        EmptyBookmarksContent(
                            onCreateBookmark = onCreateBookmark,
                            activeFilter = activeFilter,
                            searchQuery = searchQuery
                        )
                    }

                    else -> {
                        val pullToRefreshState = rememberPullToRefreshState()

                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = {
                                isRefreshing = true
                                onRefresh()
                            },
                            state = pullToRefreshState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (viewMode == BookmarkViewMode.GRID) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 160.dp),
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 16.dp,
                                        bottom = 80.dp
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Only show folder cards on phones (not on tablet where sidebar has them)
                                    if (!isExpanded) {
                                        items(
                                            items = currentFolderChildren,
                                            key = { "folder_${it.id}" }
                                        ) { folder ->
                                            FolderCard(
                                                folder = folder,
                                                onClick = { onFolderClick(folder) }
                                            )
                                        }
                                    }

                                    items(
                                        items = bookmarks,
                                        key = { it.id }
                                    ) { bookmark ->
                                        BookmarkGridCard(
                                            bookmark = bookmark,
                                            isSelected = selectedBookmarks.contains(bookmark.id),
                                            isBulkMode = isBulkMode,
                                            onClick = { onBookmarkClick(bookmark) },
                                            onLongClick = { onBookmarkLongClick(bookmark.id) },
                                            onActionClick = { onActionClick(it) }
                                        )
                                    }
                                }
                            } else {
                                val listState = rememberLazyListState()

                                LaunchedEffect(listState.firstVisibleItemScrollOffset) {
                                    val currentOffset = listState.firstVisibleItemScrollOffset
                                    if (kotlin.math.abs(currentOffset - previousScrollOffset) > 10) {
                                        showFab = currentOffset < previousScrollOffset ||
                                                listState.firstVisibleItemIndex == 0
                                        previousScrollOffset = currentOffset
                                    }
                                }

                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 16.dp,
                                        bottom = 80.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Only show folder cards on phones (not on tablet where sidebar has them)
                                    if (!isExpanded &&
                                        currentFolderChildren.isNotEmpty() &&
                                        activeFilter == BookmarkFilter.ALL
                                    ) {
                                        items(
                                            items = currentFolderChildren,
                                            key = { "folder_${it.id}" }
                                        ) { folder ->
                                            FolderCard(
                                                folder = folder,
                                                onClick = { onFolderClick(folder) }
                                            )
                                        }
                                    }

                                    items(
                                        items = bookmarks,
                                        key = { it.id }
                                    ) { bookmark ->
                                        BookmarkCard(
                                            bookmark = bookmark,
                                            isSelected = selectedBookmarks.contains(bookmark.id),
                                            isBulkMode = isBulkMode,
                                            onClick = { onBookmarkClick(bookmark) },
                                            onLongClick = { onBookmarkLongClick(bookmark.id) },
                                            onActionClick = { onActionClick(it) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
