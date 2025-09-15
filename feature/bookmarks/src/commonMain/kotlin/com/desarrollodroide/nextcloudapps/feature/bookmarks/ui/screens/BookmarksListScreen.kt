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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.EmptyBookmarksContent
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.CreateBookmarkDialog
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.DeleteBookmarkDialog
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.EditBookmarkDialog
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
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
    
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<Bookmark?>(null) }
    var bookmarkToDelete by remember { mutableStateOf<Bookmark?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    
    // State for UI interactions
    var showFab by remember { mutableStateOf(true) }
    var previousScrollOffset by remember { mutableStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    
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
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background gradients
        GradientBackground()
        
        BottomGradientBackground(
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = "Bookmarks",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                val selectedFolder = uiState.selectedFolder
                                if (selectedFolder != null) {
                                    Text(
                                        text = selectedFolder.title,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onBackClick) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        },
                        actions = {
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
                            
                            // Filter button
                            BadgedBox(
                                badge = {
                                    if (uiState.selectedTags.isNotEmpty() || 
                                        uiState.showArchived || 
                                        uiState.showUnavailable) {
                                        Badge(
                                            containerColor = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            ) {
                                IconButton(onClick = { showFilterSheet = true }) {
                                    Icon(
                                        imageVector = Icons.Default.FilterList,
                                        contentDescription = "Filter",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                            
                            // Sort dropdown menu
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
                                            if (uiState.sortBy == sortBy) {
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
                    
                    // Search bar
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
                    
                    // Tags filter (horizontal scrollable)
                    if (uiState.tags.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(uiState.tags) { tag ->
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
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = showFab && !uiState.isLoading && uiState.error == null,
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
                    
                    uiState.bookmarks.isEmpty() -> {
                        EmptyBookmarksContent(
                            onCreateBookmark = { showCreateDialog = true }
                        )
                    }
                    
                    else -> {
                        val listState = rememberLazyListState()
                        val pullToRefreshState = rememberPullToRefreshState()
                        
                        // Track scroll for FAB visibility
                        LaunchedEffect(listState.firstVisibleItemScrollOffset) {
                            val currentOffset = listState.firstVisibleItemScrollOffset
                            if (kotlin.math.abs(currentOffset - previousScrollOffset) > 10) {
                                showFab = currentOffset < previousScrollOffset || 
                                         listState.firstVisibleItemIndex == 0
                                previousScrollOffset = currentOffset
                            }
                        }
                        
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = {
                                isRefreshing = true
                                viewModel.refreshBookmarks()
                            },
                            state = pullToRefreshState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = 80.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Quick stats card
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.primary
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            horizontalArrangement = Arrangement.SpaceAround
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "${uiState.bookmarks.size}",
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Text(
                                                    text = "Total",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                                )
                                            }
                                            
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "${uiState.folders.size}",
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Text(
                                                    text = "Folders",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                                )
                                            }
                                            
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "${uiState.tags.size}",
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Text(
                                                    text = "Tags",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                                )
                                            }
                                        }
                                    }
                                }
                                
                                // Bookmarks list
                                items(
                                    items = uiState.bookmarks,
                                    key = { it.id }
                                ) { bookmark ->
                                    BookmarkCard(
                                        bookmark = bookmark,
                                        onClick = { 
                                            viewModel.clickBookmark(bookmark)
                                            onBookmarkClick(bookmark)
                                        },
                                        onActionClick = { action ->
                                            when (action) {
                                                is BookmarkAction.Edit -> editingBookmark = bookmark
                                                is BookmarkAction.Delete -> bookmarkToDelete = bookmark
                                                is BookmarkAction.Archive -> {
                                                    // TODO: Implement archive
                                                }
                                                is BookmarkAction.Unarchive -> {
                                                    // TODO: Implement unarchive
                                                }
                                                is BookmarkAction.Share -> {
                                                    // TODO: Implement share
                                                }
                                                is BookmarkAction.CopyUrl -> {
                                                    // TODO: Implement copy URL
                                                }
                                                is BookmarkAction.OpenInBrowser -> {
                                                    onBookmarkClick(bookmark)
                                                }
                                                else -> {}
                                            }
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
    
    // Dialogs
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
            onSave = { title, description, tags ->
                viewModel.updateBookmark(bookmark, title, description, tags)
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
    
    // Filter bottom sheet
    if (showFilterSheet) {
        // TODO: Implement filter bottom sheet
        showFilterSheet = false
    }
}
