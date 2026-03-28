package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.*
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.*
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksListScreen(
    viewModel: BookmarksViewModel,
    onBookmarkClick: (Bookmark) -> Unit,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<Bookmark?>(null) }
    var bookmarkToDelete by remember { mutableStateOf<Bookmark?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var bookmarkToMove by remember { mutableStateOf<Bookmark?>(null) }
    var showBulkTagDialog by remember { mutableStateOf(false) }
    var showBulkMoveDialog by remember { mutableStateOf(false) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var tagToDelete by remember { mutableStateOf<String?>(null) }

    // Drawer state
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    // State for UI interactions
    var showFab by remember { mutableStateOf(true) }
    var previousScrollOffset by remember { mutableStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }

    // When inside a folder, show only tags from bookmarks in that folder
    val displayTags = remember(uiState.bookmarks, uiState.selectedFolder, uiState.tags) {
        if (uiState.selectedFolder != null) {
            uiState.bookmarks.flatMap { it.tags }.distinct().sorted()
        } else {
            uiState.tags
        }
    }

    // Snackbar
    val snackbarHostState = remember { SnackbarHostState() }

    // Load data on first composition
    LaunchedEffect(Unit) {
        viewModel.refreshBookmarks()
    }

    // Handle refresh completion
    LaunchedEffect(uiState.isLoading) {
        if (!uiState.isLoading) {
            isRefreshing = false
        }
    }

    // Snackbar handler
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    val screenTitle = when {
        uiState.activeFilter == BookmarkFilter.RECENT -> "Recent"
        uiState.activeFilter == BookmarkFilter.FREQUENTLY_CLICKED -> "Frequently Clicked"
        uiState.activeFilter == BookmarkFilter.SHARED_WITH_YOU -> "Shared with You"
        uiState.activeFilter == BookmarkFilter.DUPLICATED -> "Duplicated"
        uiState.activeFilter == BookmarkFilter.BROKEN_LINKS -> "Broken Links"
        uiState.selectedFolder != null -> uiState.selectedFolder!!.title
        else -> "Bookmarks"
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            FoldersSidebar(
                folders = uiState.folders,
                tags = uiState.tags,
                selectedFolder = uiState.selectedFolder,
                activeFilter = uiState.activeFilter,
                selectedTags = uiState.selectedTags,
                tagCounts = uiState.tagCounts,
                totalBookmarkCount = uiState.totalBookmarkCount,
                onFolderSelected = { folder ->
                    viewModel.navigateToFolder(folder)
                    scope.launch { drawerState.close() }
                },
                onFilterSelected = { filter ->
                    viewModel.selectFilter(filter)
                    scope.launch { drawerState.close() }
                },
                onTagToggled = { tag ->
                    viewModel.toggleTag(tag)
                    scope.launch { drawerState.close() }
                },
                onCreateFolder = { viewModel.showCreateFolderDialog() },
                onEditFolder = { viewModel.showEditFolder(it) },
                onDeleteFolder = { viewModel.showDeleteFolder(it) },
                onMoveFolder = { viewModel.showMoveFolderPicker(it) },
                onRenameTag = { viewModel.showEditTag(it) },
                onDeleteTag = { tagToDelete = it },
                onNavigateToRoot = {
                    viewModel.navigateToRoot()
                    scope.launch { drawerState.close() }
                }
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            GradientBackground()

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column {
                        // Bulk editing bar
                        if (uiState.isBulkMode) {
                            BulkEditingBar(
                                selectedCount = uiState.selectedBookmarks.size,
                                onSelectAll = { viewModel.selectAllBookmarks() },
                                onClearSelection = { viewModel.clearSelection() },
                                onDelete = { showBulkDeleteConfirm = true },
                                onMoveToFolder = { showBulkMoveDialog = true },
                                onAddTags = { showBulkTagDialog = true }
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
                                        if (uiState.selectedFolder != null && uiState.folderStack.isNotEmpty()) {
                                            val breadcrumb = uiState.folderStack.joinToString(" > ") { it.title }
                                            Text(
                                                text = breadcrumb,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                                            )
                                        }
                                    }
                                },
                                navigationIcon = {
                                    if (uiState.selectedFolder != null) {
                                        IconButton(onClick = {
                                            if (!viewModel.navigateUp()) onBackClick()
                                        }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "Back",
                                                tint = MaterialTheme.colorScheme.onBackground
                                            )
                                        }
                                    } else {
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
                                    // Menu/drawer button
                                    IconButton(onClick = {
                                        scope.launch { drawerState.open() }
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.Menu,
                                            contentDescription = "Open menu",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }

                                    // View mode toggle
                                    IconButton(
                                        onClick = {
                                            viewModel.changeViewMode(
                                                if (uiState.viewMode == BookmarkViewMode.GRID)
                                                    BookmarkViewMode.LIST
                                                else
                                                    BookmarkViewMode.GRID
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.viewMode == BookmarkViewMode.GRID)
                                                Icons.AutoMirrored.Filled.ViewList
                                            else
                                                Icons.Default.GridView,
                                            contentDescription = "Toggle view",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }

                                    // Sort button
                                    IconButton(onClick = { showSortMenu = true }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Sort,
                                            contentDescription = "Sort",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }

                                    // Sort dropdown menu
                                    val effectiveSortBy = when (uiState.activeFilter) {
                                        BookmarkFilter.FREQUENTLY_CLICKED -> BookmarkSortBy.CLICK_COUNT
                                        BookmarkFilter.RECENT -> BookmarkSortBy.ADDED
                                        else -> uiState.sortBy
                                    }

                                    DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false }
                                    ) {
                                        BookmarkSortBy.entries.forEach { sortBy ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        when (sortBy) {
                                                            BookmarkSortBy.LAST_MODIFIED -> "Last Modified"
                                                            BookmarkSortBy.TITLE -> "Title"
                                                            BookmarkSortBy.URL -> "URL"
                                                            BookmarkSortBy.CLICK_COUNT -> "Most Visited"
                                                            BookmarkSortBy.ADDED -> "Date Added"
                                                        }
                                                    )
                                                },
                                                onClick = {
                                                    viewModel.changeSortBy(sortBy)
                                                    showSortMenu = false
                                                },
                                                leadingIcon = {
                                                    if (effectiveSortBy == sortBy) {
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
                        if (!uiState.isBulkMode) {
                            TextField(
                                value = uiState.searchQuery,
                                onValueChange = { viewModel.updateSearchQuery(it) },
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
                                    if (uiState.searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { viewModel.updateSearchQuery("") }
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
                            if (displayTags.isNotEmpty() && uiState.activeFilter == BookmarkFilter.ALL) {
                                LazyRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(displayTags) { tag ->
                                        FilterChip(
                                            selected = uiState.selectedTags.contains(tag),
                                            onClick = { viewModel.toggleTag(tag) },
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
                        visible = showFab && !uiState.isLoading && uiState.error == null && !uiState.isBulkMode,
                        enter = fadeIn() + slideInVertically(initialOffsetY = { it * 2 }),
                        exit = fadeOut() + slideOutVertically(targetOffsetY = { it * 2 })
                    ) {
                        FloatingActionButton(
                            onClick = { showCreateDialog = true },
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
                        uiState.isLoading && uiState.bookmarks.isEmpty() -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        uiState.error != null -> {
                            val errorMessage = uiState.error
                            if (errorMessage != null) {
                                ErrorContent(
                                    error = errorMessage,
                                    onRetry = { viewModel.refreshBookmarks() }
                                )
                            }
                        }

                        uiState.bookmarks.isEmpty() && !uiState.isLoading -> {
                            EmptyBookmarksContent(
                                onCreateBookmark = { showCreateDialog = true },
                                activeFilter = uiState.activeFilter,
                                searchQuery = uiState.searchQuery
                            )
                        }

                        else -> {
                            val pullToRefreshState = rememberPullToRefreshState()

                            PullToRefreshBox(
                                isRefreshing = isRefreshing,
                                onRefresh = {
                                    isRefreshing = true
                                    viewModel.refreshBookmarks()
                                },
                                state = pullToRefreshState,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (uiState.viewMode == BookmarkViewMode.GRID) {
                                    // Grid view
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
                                        // Subfolder cards in grid
                                        items(
                                            items = uiState.currentFolderChildren,
                                            key = { "folder_${it.id}" }
                                        ) { folder ->
                                            FolderCard(
                                                folder = folder,
                                                onClick = { viewModel.navigateToFolder(folder) }
                                            )
                                        }

                                        items(
                                            items = uiState.bookmarks,
                                            key = { it.id }
                                        ) { bookmark ->
                                            BookmarkGridCard(
                                                bookmark = bookmark,
                                                isSelected = uiState.selectedBookmarks.contains(bookmark.id),
                                                isBulkMode = uiState.isBulkMode,
                                                onClick = {
                                                    if (uiState.isBulkMode) {
                                                        viewModel.toggleBookmarkSelection(bookmark.id)
                                                    } else {
                                                        viewModel.clickBookmark(bookmark)
                                                        onBookmarkClick(bookmark)
                                                    }
                                                },
                                                onLongClick = {
                                                    viewModel.toggleBookmarkSelection(bookmark.id)
                                                },
                                                onActionClick = { action ->
                                                    handleAction(
                                                        action = action,
                                                        viewModel = viewModel,
                                                        clipboardManager = clipboardManager,
                                                        onEdit = { editingBookmark = it },
                                                        onDelete = { bookmarkToDelete = it },
                                                        onMove = { bookmarkToMove = it },
                                                        onOpenUrl = onBookmarkClick,
                                                        onShowDetail = { viewModel.selectBookmark(it) }
                                                    )
                                                }
                                            )
                                        }
                                    }
                                } else {
                                    // List view
                                    val listState = rememberLazyListState()

                                    // Track scroll for FAB visibility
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
                                        // Subfolder items
                                        if (uiState.currentFolderChildren.isNotEmpty() &&
                                            uiState.activeFilter == BookmarkFilter.ALL
                                        ) {
                                            items(
                                                items = uiState.currentFolderChildren,
                                                key = { "folder_${it.id}" }
                                            ) { folder ->
                                                FolderCard(
                                                    folder = folder,
                                                    onClick = { viewModel.navigateToFolder(folder) }
                                                )
                                            }
                                        }

                                        // Bookmarks list
                                        items(
                                            items = uiState.bookmarks,
                                            key = { it.id }
                                        ) { bookmark ->
                                            BookmarkCard(
                                                bookmark = bookmark,
                                                isSelected = uiState.selectedBookmarks.contains(bookmark.id),
                                                isBulkMode = uiState.isBulkMode,
                                                onClick = {
                                                    if (uiState.isBulkMode) {
                                                        viewModel.toggleBookmarkSelection(bookmark.id)
                                                    } else {
                                                        viewModel.clickBookmark(bookmark)
                                                        onBookmarkClick(bookmark)
                                                    }
                                                },
                                                onLongClick = {
                                                    viewModel.toggleBookmarkSelection(bookmark.id)
                                                },
                                                onActionClick = { action ->
                                                    handleAction(
                                                        action = action,
                                                        viewModel = viewModel,
                                                        clipboardManager = clipboardManager,
                                                        onEdit = { editingBookmark = it },
                                                        onDelete = { bookmarkToDelete = it },
                                                        onMove = { bookmarkToMove = it },
                                                        onOpenUrl = onBookmarkClick,
                                                        onShowDetail = { viewModel.selectBookmark(it) }
                                                    )
                                                }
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

    // region Dialogs

    if (showCreateDialog) {
        CreateBookmarkDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { url, title, description, tags ->
                viewModel.createBookmark(url, title, description, tags)
                showCreateDialog = false
            }
        )
    }

    editingBookmark?.let { bookmark ->
        EditBookmarkDialog(
            bookmark = bookmark,
            onDismiss = { editingBookmark = null },
            onSave = { title, url, description, tags ->
                viewModel.updateBookmark(bookmark, title, description, tags, url)
                editingBookmark = null
            }
        )
    }

    bookmarkToDelete?.let { bookmark ->
        DeleteBookmarkDialog(
            bookmarkTitle = bookmark.title,
            onDismiss = { bookmarkToDelete = null },
            onConfirm = {
                viewModel.deleteBookmark(bookmark.id)
                bookmarkToDelete = null
            }
        )
    }

    bookmarkToMove?.let { bookmark ->
        FolderPickerDialog(
            title = "Move bookmark",
            folders = uiState.folders,
            onDismiss = { bookmarkToMove = null },
            onFolderSelected = { folderId ->
                viewModel.moveBookmarkToFolder(bookmark, folderId)
                bookmarkToMove = null
            }
        )
    }

    // Folder dialogs
    if (uiState.showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { viewModel.dismissCreateFolderDialog() },
            onCreate = { title -> viewModel.createFolder(title) }
        )
    }

    uiState.editingFolder?.let { folder ->
        RenameFolderDialog(
            currentTitle = folder.title,
            onDismiss = { viewModel.dismissEditFolder() },
            onRename = { newTitle -> viewModel.renameFolder(folder, newTitle) }
        )
    }

    uiState.folderToDelete?.let { folder ->
        DeleteFolderDialog(
            folderTitle = folder.title,
            onDismiss = { viewModel.dismissDeleteFolder() },
            onConfirm = { viewModel.deleteFolder(folder) }
        )
    }

    if (uiState.showMoveFolderPicker) {
        uiState.movingFolder?.let { folder ->
            FolderPickerDialog(
                title = "Move folder",
                folders = uiState.folders,
                excludeFolderId = folder.id,
                onDismiss = { viewModel.dismissMoveFolderPicker() },
                onFolderSelected = { targetId ->
                    viewModel.moveFolder(folder, targetId)
                }
            )
        }
    }

    // Tag dialogs
    uiState.editingTag?.let { tag ->
        RenameTagDialog(
            currentTag = tag,
            onDismiss = { viewModel.dismissEditTag() },
            onRename = { newTag -> viewModel.renameTag(tag, newTag) }
        )
    }

    tagToDelete?.let { tag ->
        AlertDialog(
            onDismissRequest = { tagToDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete Tag") },
            text = { Text("Are you sure you want to delete the tag \"$tag\"? It will be removed from all bookmarks.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTag(tag)
                        tagToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { tagToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Bookmark detail sheet
    uiState.selectedBookmark?.let { bookmark ->
        BookmarkDetailSheet(
            bookmark = bookmark,
            availableTags = uiState.tags,
            allFolders = uiState.folders,
            onDismiss = { viewModel.selectBookmark(null) },
            onSave = { title, description, tags, url ->
                viewModel.updateBookmark(bookmark, title, description, tags, url)
            },
            onOpenUrl = {
                viewModel.clickBookmark(bookmark)
                onBookmarkClick(bookmark)
            },
            onDelete = {
                viewModel.deleteBookmark(bookmark.id)
                viewModel.selectBookmark(null)
            }
        )
    }

    // Bulk operation dialogs
    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete ${uiState.selectedBookmarks.size} bookmarks?") },
            text = { Text("This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSelectedBookmarks()
                        showBulkDeleteConfirm = false
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showBulkMoveDialog) {
        FolderPickerDialog(
            title = "Move ${uiState.selectedBookmarks.size} bookmarks",
            folders = uiState.folders,
            onDismiss = { showBulkMoveDialog = false },
            onFolderSelected = { folderId ->
                viewModel.moveSelectedToFolder(folderId)
                showBulkMoveDialog = false
            }
        )
    }

    if (showBulkTagDialog) {
        BulkTagDialog(
            availableTags = uiState.tags,
            onDismiss = { showBulkTagDialog = false },
            onApply = { tags ->
                viewModel.addTagsToSelected(tags)
                showBulkTagDialog = false
            }
        )
    }

    // endregion
}

private fun handleAction(
    action: BookmarkAction,
    viewModel: BookmarksViewModel,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager,
    onEdit: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    onMove: (Bookmark) -> Unit,
    onOpenUrl: (Bookmark) -> Unit,
    onShowDetail: (Bookmark) -> Unit
) {
    when (action) {
        is BookmarkAction.Edit -> onEdit(action.bookmark)
        is BookmarkAction.Delete -> onDelete(action.bookmark)
        is BookmarkAction.CopyUrl -> {
            clipboardManager.setText(AnnotatedString(action.bookmark.url))
            viewModel.clearSnackbar()
        }
        is BookmarkAction.Share -> {
            // Share is handled via platform-specific intents
            // For now, copy URL as fallback
            clipboardManager.setText(AnnotatedString(action.bookmark.url))
        }
        is BookmarkAction.Archive -> {
            // Archive is server-side functionality (auto-archiving)
            // No client action needed
        }
        is BookmarkAction.Unarchive -> {
            // Unarchive is server-side functionality
        }
        is BookmarkAction.OpenInBrowser -> onOpenUrl(action.bookmark)
        is BookmarkAction.MoveToFolder -> onMove(action.bookmark)
        is BookmarkAction.Details -> onShowDetail(action.bookmark)
    }
}

@Composable
private fun BulkTagDialog(
    availableTags: List<String>,
    onDismiss: () -> Unit,
    onApply: (List<String>) -> Unit
) {
    var tagsText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Tags") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags (comma separated)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (availableTags.isNotEmpty()) {
                    Text(
                        "Suggestions:",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(availableTags.take(10)) { tag ->
                            AssistChip(
                                onClick = {
                                    tagsText = if (tagsText.isBlank()) tag
                                    else "$tagsText, $tag"
                                },
                                label = { Text(tag, fontSize = 12.sp) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (tags.isNotEmpty()) onApply(tags)
                },
                enabled = tagsText.isNotBlank()
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
