package com.desarrollodroide.nextcloudapps.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotesScreen(
    onNavigateToNote: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotesViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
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
            NotesTopBar(
                viewMode = uiState.viewMode,
                sortBy = uiState.sortBy,
                showOnlyFavorites = uiState.showOnlyFavorites,
                onViewModeChange = viewModel::setViewMode,
                onSortByChange = viewModel::setSortBy,
                onToggleFavorites = viewModel::toggleFavorites,
                onSearch = viewModel::search
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onNavigateToNote(null) },
                icon = { Icon(Icons.Default.Add, contentDescription = "New note") },
                text = { Text("New Note") }
            )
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
                // Categories filter
                if (uiState.categories.isNotEmpty()) {
                    CategoriesFilter(
                        categories = uiState.categories,
                        selectedCategory = uiState.selectedCategory,
                        onCategoryClick = viewModel::selectCategory
                    )
                }
                
                // Notes content
                when {
                    uiState.isLoading && uiState.notes.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    
                    uiState.notes.isEmpty() -> {
                        EmptyState(
                            message = when {
                                uiState.searchQuery.isNotEmpty() -> "No notes found for \"${uiState.searchQuery}\""
                                uiState.showOnlyFavorites -> "No favorite notes yet"
                                uiState.selectedCategory != null -> "No notes in this category"
                                else -> "No notes yet. Create your first note!"
                            }
                        )
                    }
                    
                    else -> {
                        when (uiState.viewMode) {
                            NotesViewMode.LIST -> {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        items = uiState.notes,
                                        key = { it.note.id }
                                    ) { noteWithMeta ->
                                        NoteListItem(
                                            noteWithMetadata = noteWithMeta,
                                            onClick = { onNavigateToNote(noteWithMeta.note.id) },
                                            onDelete = { viewModel.deleteNote(noteWithMeta.note.id) },
                                            onToggleFavorite = { viewModel.toggleFavorite(noteWithMeta.note.id) },
                                            modifier = Modifier.animateItemPlacement()
                                        )
                                    }
                                }
                            }
                            
                            NotesViewMode.GRID -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(180.dp),
                                    contentPadding = PaddingValues(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(
                                        items = uiState.notes,
                                        key = { it.note.id }
                                    ) { noteWithMeta ->
                                        NoteGridItem(
                                            noteWithMetadata = noteWithMeta,
                                            onClick = { onNavigateToNote(noteWithMeta.note.id) },
                                            onDelete = { viewModel.deleteNote(noteWithMeta.note.id) },
                                            onToggleFavorite = { viewModel.toggleFavorite(noteWithMeta.note.id) },
                                            modifier = Modifier.animateItemPlacement()
                                        )
                                    }
                                }
                            }
                            
                            NotesViewMode.CARDS -> {
                                LazyVerticalStaggeredGrid(
                                    columns = StaggeredGridCells.Adaptive(180.dp),
                                    contentPadding = PaddingValues(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalItemSpacing = 12.dp
                                ) {
                                    items(
                                        items = uiState.notes,
                                        key = { it.note.id }
                                    ) { noteWithMeta ->
                                        NoteCardItem(
                                            noteWithMetadata = noteWithMeta,
                                            onClick = { onNavigateToNote(noteWithMeta.note.id) },
                                            onDelete = { viewModel.deleteNote(noteWithMeta.note.id) },
                                            onToggleFavorite = { viewModel.toggleFavorite(noteWithMeta.note.id) }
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
private fun NotesTopBar(
    viewMode: NotesViewMode,
    sortBy: NotesSortBy,
    showOnlyFavorites: Boolean,
    onViewModeChange: (NotesViewMode) -> Unit,
    onSortByChange: (NotesSortBy) -> Unit,
    onToggleFavorites: () -> Unit,
    onSearch: (String) -> Unit
) {
    var showSearchBar by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showViewMenu by remember { mutableStateOf(false) }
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
                    placeholder = { Text("Search notes...") },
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
                Text("Notes")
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
            
            IconButton(onClick = onToggleFavorites) {
                Icon(
                    if (showOnlyFavorites) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Toggle favorites",
                    tint = if (showOnlyFavorites) MaterialTheme.colorScheme.error else LocalContentColor.current
                )
            }
            
            Box {
                IconButton(onClick = { showViewMenu = true }) {
                    Icon(
                        when (viewMode) {
                            NotesViewMode.LIST -> Icons.Default.ViewList
                            NotesViewMode.GRID -> Icons.Default.GridView
                            NotesViewMode.CARDS -> Icons.Default.ViewAgenda
                        },
                        contentDescription = "View mode"
                    )
                }
                
                DropdownMenu(
                    expanded = showViewMenu,
                    onDismissRequest = { showViewMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("List") },
                        onClick = {
                            onViewModeChange(NotesViewMode.LIST)
                            showViewMenu = false
                        },
                        leadingIcon = {
                            Icon(Icons.Default.ViewList, contentDescription = null)
                        },
                        trailingIcon = {
                            if (viewMode == NotesViewMode.LIST) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Grid") },
                        onClick = {
                            onViewModeChange(NotesViewMode.GRID)
                            showViewMenu = false
                        },
                        leadingIcon = {
                            Icon(Icons.Default.GridView, contentDescription = null)
                        },
                        trailingIcon = {
                            if (viewMode == NotesViewMode.GRID) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Cards") },
                        onClick = {
                            onViewModeChange(NotesViewMode.CARDS)
                            showViewMenu = false
                        },
                        leadingIcon = {
                            Icon(Icons.Default.ViewAgenda, contentDescription = null)
                        },
                        trailingIcon = {
                            if (viewMode == NotesViewMode.CARDS) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        }
                    )
                }
            }
            
            Box {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(Icons.Default.Sort, contentDescription = "Sort")
                }
                
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    NotesSortBy.values().forEach { sortOption ->
                        DropdownMenuItem(
                            text = { 
                                Text(
                                    when (sortOption) {
                                        NotesSortBy.MODIFIED -> "Last modified"
                                        NotesSortBy.TITLE -> "Title"
                                        NotesSortBy.CATEGORY -> "Category"
                                        NotesSortBy.FAVORITE -> "Favorites first"
                                    }
                                )
                            },
                            onClick = {
                                onSortByChange(sortOption)
                                showSortMenu = false
                            },
                            leadingIcon = {
                                if (sortBy == sortOption) {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                }
                            }
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun NoteListItem(
    noteWithMetadata: NoteWithMetadata,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    val dateFormatter = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }
    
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
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (noteWithMetadata.note.favorite) {
                        Icon(
                            Icons.Filled.Favorite,
                            contentDescription = "Favorite",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    
                    Text(
                        text = noteWithMetadata.note.title.ifEmpty { "Untitled" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                
                Text(
                    text = noteWithMetadata.note.content.take(150),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    noteWithMetadata.note.category?.let { category ->
                        AssistChip(
                            onClick = { },
                            label = { Text(category, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.height(24.dp)
                        )
                    }
                    
                    Text(
                        text = dateFormatter.format(Date(noteWithMetadata.note.modified * 1000)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    if (noteWithMetadata.wordCount > 0) {
                        Text(
                            text = "${noteWithMetadata.wordCount} words",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    if (noteWithMetadata.hasTodos) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(
                                Icons.Default.CheckBox,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${noteWithMetadata.completedTodoCount}/${noteWithMetadata.todoCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    text = { Text(if (noteWithMetadata.note.favorite) "Remove from favorites" else "Add to favorites") },
                    onClick = {
                        onToggleFavorite()
                        showMenu = false
                    },
                    leadingIcon = {
                        Icon(
                            if (noteWithMetadata.note.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null
                        )
                    }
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
private fun NoteGridItem(
    noteWithMetadata: NoteWithMetadata,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = noteWithMetadata.note.title.ifEmpty { "Untitled" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    
                    if (noteWithMetadata.note.favorite) {
                        Icon(
                            Icons.Filled.Favorite,
                            contentDescription = "Favorite",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                
                Text(
                    text = noteWithMetadata.note.content.take(100),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                noteWithMetadata.note.category?.let { category ->
                    AssistChip(
                        onClick = { },
                        label = { Text(category, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.height(20.dp)
                    )
                } ?: Spacer(modifier = Modifier.width(1.dp))
                
                if (noteWithMetadata.hasTodos) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(
                            Icons.Default.CheckBox,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${noteWithMetadata.completedTodoCount}/${noteWithMetadata.todoCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteCardItem(
    noteWithMetadata: NoteWithMetadata,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentHeight = (noteWithMetadata.note.content.length / 10).coerceIn(100, 300)
    
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = when {
                noteWithMetadata.note.favorite -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                noteWithMetadata.note.category == "Work" -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                noteWithMetadata.note.category == "Personal" -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = noteWithMetadata.note.title.ifEmpty { "Untitled" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                
                if (noteWithMetadata.note.favorite) {
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = "Favorite",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            
            Text(
                text = noteWithMetadata.note.content,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = ((contentHeight / 20).coerceAtLeast(3)),
                overflow = TextOverflow.Ellipsis
            )
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                noteWithMetadata.note.category?.let { category ->
                    AssistChip(
                        onClick = { },
                        label = { Text(category, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.height(20.dp)
                    )
                }
                
                if (noteWithMetadata.hasTodos) {
                    AssistChip(
                        onClick = { },
                        label = {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(
                                    Icons.Default.CheckBox,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    "${noteWithMetadata.completedTodoCount}/${noteWithMetadata.todoCount}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        },
                        modifier = Modifier.height(20.dp)
                    )
                }
                
                if (noteWithMetadata.hasImages) {
                    Icon(
                        Icons.Default.Image,
                        contentDescription = "Has images",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoriesFilter(
    categories: List<NoteCategory>,
    selectedCategory: String?,
    onCategoryClick: (String?) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onCategoryClick(null) },
                label = { Text("All") }
            )
        }
        items(categories) { category ->
            FilterChip(
                selected = category.name == selectedCategory,
                onClick = { onCategoryClick(category.name) },
                label = { Text("${category.name} (${category.count})") }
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
                Icons.Outlined.StickyNote2,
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
