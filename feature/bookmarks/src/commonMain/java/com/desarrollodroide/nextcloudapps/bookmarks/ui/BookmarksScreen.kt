package com.desarrollodroide.nextcloudapps.bookmarks.ui

import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BookmarksScreen(
    onNavigateToAdd: () -> Unit,
    onNavigateToEdit: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BookmarksViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    
    val pullRefreshState = rememberPullToRefreshState()
    
    LaunchedEffect(uiState.error) {
        uiState.error?.let { error ->
            snackbarHostState.showSnackbar(
                message = error,
                duration = SnackbarDuration.Short
            )
            viewModel.clearError()
        }
    }
    
    Scaffold(
        modifier = modifier,
        topBar = {
            BookmarksTopBar(
                viewMode = uiState.viewMode,
                sortBy = uiState.sortBy,
                showArchived = uiState.showArchived,
                onToggleViewMode = viewModel::toggleViewMode,
                onSortByChange = viewModel::setSortBy,
                onToggleArchived = viewModel::toggleShowArchived,
                onSearch = viewModel::search
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToAdd,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add bookmark")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .nestedScroll(pullRefreshState.nestedScrollConnection)
        ) {
            Column {
                // Tags filter
                if (uiState.tags.isNotEmpty()) {
                    TagsFilter(
                        tags = uiState.tags,
                        selectedTags = uiState.selectedTags,
                        onTagClick = viewModel::toggleTag
                    )
                }
                
                // Folders filter
                if (uiState.folders.isNotEmpty()) {
                    FoldersFilter(
                        folders = uiState.folders,
                        selectedFolder = uiState.selectedFolder,
                        onFolderClick = viewModel::selectFolder
                    )
                }
                
                // Bookmarks content
                when {
                    uiState.isLoading && uiState.bookmarks.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    
                    uiState.bookmarks.isEmpty() -> {
                        EmptyState(
                            message = if (uiState.searchQuery.isNotEmpty()) {
                                "No bookmarks found for \"${uiState.searchQuery}\""
                            } else if (uiState.selectedTags.isNotEmpty() || uiState.selectedFolder != null) {
                                "No bookmarks match the selected filters"
                            } else {
                                "No bookmarks yet. Add your first bookmark!"
                            }
                        )
                    }
                    
                    else -> {
                        when (uiState.viewMode) {
                            ViewMode.GRID -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(160.dp),
                                    contentPadding = PaddingValues(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(
                                        items = uiState.bookmarks,
                                        key = { it.id }
                                    ) { bookmark ->
                                        BookmarkGridItem(
                                            bookmark = bookmark,
                                            onClick = {
                                                viewModel.openBookmark(bookmark.id)
                                                val intent = CustomTabsIntent.Builder()
                                                    .setShowTitle(true)
                                                    .build()
                                                intent.launchUrl(context, bookmark.url.toUri())
                                            },
                                            onEdit = { onNavigateToEdit(bookmark.id) },
                                            onDelete = { viewModel.deleteBookmark(bookmark.id) },
                                            onArchive = { viewModel.archiveBookmark(bookmark.id) },
                                            modifier = Modifier.animateItemPlacement()
                                        )
                                    }
                                }
                            }
                            
                            ViewMode.LIST -> {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        items = uiState.bookmarks,
                                        key = { it.id }
                                    ) { bookmark ->
                                        BookmarkListItem(
                                            bookmark = bookmark,
                                            onClick = {
                                                viewModel.openBookmark(bookmark.id)
                                                val intent = CustomTabsIntent.Builder()
                                                    .setShowTitle(true)
                                                    .build()
                                                intent.launchUrl(context, bookmark.url.toUri())
                                            },
                                            onEdit = { onNavigateToEdit(bookmark.id) },
                                            onDelete = { viewModel.deleteBookmark(bookmark.id) },
                                            onArchive = { viewModel.archiveBookmark(bookmark.id) },
                                            modifier = Modifier.animateItemPlacement()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            
            PullToRefreshContainer(
                state = pullRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )
            
            if (pullRefreshState.isRefreshing) {
                LaunchedEffect(true) {
                    viewModel.refresh()
                }
            }
            
            LaunchedEffect(uiState.isRefreshing) {
                if (!uiState.isRefreshing) {
                    pullRefreshState.endRefresh()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookmarksTopBar(
    viewMode: ViewMode,
    sortBy: SortBy,
    showArchived: Boolean,
    onToggleViewMode: () -> Unit,
    onSortByChange: (SortBy) -> Unit,
    onToggleArchived: () -> Unit,
    onSearch: (String) -> Unit
) {
    var showSearchBar by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    
    TopAppBar(
        title = {
            if (showSearchBar) {
                TextField(
                    value = searchQuery,
                    onValueChange = { 
                        searchQuery = it
                        onSearch(it)
                    },
                    placeholder = { Text("Search bookmarks...") },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text("Bookmarks")
            }
        },
        actions = {
            IconButton(onClick = { 
                showSearchBar = !showSearchBar
                if (!showSearchBar) {
                    searchQuery = ""
                    onSearch("")
                }
            }) {
                Icon(
                    if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = if (showSearchBar) "Close search" else "Search"
                )
            }
            
            IconButton(onClick = onToggleViewMode) {
                Icon(
                    if (viewMode == ViewMode.GRID) Icons.Default.List else Icons.Default.GridView,
                    contentDescription = "Toggle view mode"
                )
            }
            
            Box {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(Icons.Default.Sort, contentDescription = "Sort")
                }
                
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Date modified") },
                        onClick = {
                            onSortByChange(SortBy.DATE_MODIFIED)
                            showSortMenu = false
                        },
                        leadingIcon = {
                            if (sortBy == SortBy.DATE_MODIFIED) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Title") },
                        onClick = {
                            onSortByChange(SortBy.TITLE)
                            showSortMenu = false
                        },
                        leadingIcon = {
                            if (sortBy == SortBy.TITLE) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Most visited") },
                        onClick = {
                            onSortByChange(SortBy.CLICK_COUNT)
                            showSortMenu = false
                        },
                        leadingIcon = {
                            if (sortBy == SortBy.CLICK_COUNT) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        }
                    )
                    Divider()
                    DropdownMenuItem(
                        text = { Text("Show archived") },
                        onClick = {
                            onToggleArchived()
                            showSortMenu = false
                        },
                        leadingIcon = {
                            if (showArchived) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        }
                    )
                }
            }
        }
    )
}

@Composable
private fun BookmarkGridItem(
    bookmark: com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onArchive: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp)
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (bookmark.preview != null) {
                    AsyncImage(
                        model = bookmark.preview,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (bookmark.favicon != null) {
                    AsyncImage(
                        model = bookmark.favicon,
                        contentDescription = null,
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.Center)
                    )
                } else {
                    Icon(
                        Icons.Default.Bookmark,
                        contentDescription = null,
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.Center),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "More options",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        onClick = {
                            onEdit()
                            showMenu = false
                        },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) }
                    )
                    DropdownMenuItem(
                        text = { Text(if (bookmark.archived) "Unarchive" else "Archive") },
                        onClick = {
                            onArchive()
                            showMenu = false
                        },
                        leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = {
                            onDelete()
                            showMenu = false
                        },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) }
                    )
                }
            }
            
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Text(
                    text = bookmark.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                
                if (bookmark.tags.isNotEmpty()) {
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        bookmark.tags.take(2).forEach { tag ->
                            AssistChip(
                                onClick = { },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.height(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkListItem(
    bookmark: com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onArchive: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (bookmark.favicon != null) {
                AsyncImage(
                    model = bookmark.favicon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Icon(
                    Icons.Default.Bookmark,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = bookmark.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                bookmark.description?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                
                if (bookmark.tags.isNotEmpty()) {
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        bookmark.tags.forEach { tag ->
                            AssistChip(
                                onClick = { },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.height(20.dp)
                            )
                        }
                    }
                }
            }
            
            IconButton(onClick = { showMenu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "More options")
            }
            
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Edit") },
                    onClick = {
                        onEdit()
                        showMenu = false
                    },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) }
                )
                DropdownMenuItem(
                    text = { Text(if (bookmark.archived) "Unarchive" else "Archive") },
                    onClick = {
                        onArchive()
                        showMenu = false
                    },
                    leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) }
                )
                DropdownMenuItem(
                    text = { Text("Delete") },
                    onClick = {
                        onDelete()
                        showMenu = false
                    },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) }
                )
            }
        }
    }
}

@Composable
private fun TagsFilter(
    tags: List<com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarkTag>,
    selectedTags: Set<String>,
    onTagClick: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tags) { tag ->
            FilterChip(
                selected = tag.name in selectedTags,
                onClick = { onTagClick(tag.name) },
                label = { Text("${tag.name} (${tag.count})") }
            )
        }
    }
}

@Composable
private fun FoldersFilter(
    folders: List<com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarkFolder>,
    selectedFolder: Long?,
    onFolderClick: (Long?) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = selectedFolder == null,
                onClick = { onFolderClick(null) },
                label = { Text("All folders") }
            )
        }
        items(folders) { folder ->
            FilterChip(
                selected = folder.id == selectedFolder,
                onClick = { onFolderClick(folder.id) },
                label = { Text("${folder.title} (${folder.bookmarkCount})") }
            )
        }
    }
}

@Composable
private fun EmptyState(
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                Icons.Default.BookmarkBorder,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
