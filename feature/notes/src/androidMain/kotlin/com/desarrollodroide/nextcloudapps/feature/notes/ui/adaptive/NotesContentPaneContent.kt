package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.EmptyNotesContent
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.EmptyNotesReason
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteCard
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteGridCard
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.SwipeableNoteCard
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteSortBy
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteViewMode
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ClearFocusOnEntry
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.notes.Note

/**
 * Content pane for the notes adaptive layout.
 * Follows the same visual pattern as BookmarksContentPaneContent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesContentPaneContent(
    notes: List<Note>,
    selectedNote: Note?,
    searchQuery: String,
    selectedCategory: String?,
    showFavoritesOnly: Boolean,
    isLoading: Boolean,
    error: String?,
    categories: List<String>,
    sortBy: NoteSortBy,
    viewMode: NoteViewMode,
    isExpanded: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSortByChange: (NoteSortBy) -> Unit,
    onViewModeChange: (NoteViewMode) -> Unit,
    onNoteClick: (Note) -> Unit,
    onFavoriteClick: (Note) -> Unit,
    onDeleteClick: (Note) -> Unit,
    onCategoryClick: (Note) -> Unit,
    onNewNote: () -> Unit,
    onRefresh: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    pendingSyncCount: Int = 0,
    conflictCount: Int = 0,
    onSyncClick: () -> Unit = {},
    onConflictsClick: () -> Unit = {}
) {
    ClearFocusOnEntry()

    var showSortMenu by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(isLoading) {
        if (!isLoading) {
            isRefreshing = false
        }
    }

    val screenTitle = when {
        showFavoritesOnly -> "Favorites"
        selectedCategory == "" -> "Uncategorized"
        selectedCategory != null -> selectedCategory
        else -> "Notes"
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
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = screenTitle,
                                fontWeight = FontWeight.Bold,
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
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back"
                                    )
                                }
                            }
                        },
                        actions = {
                            // Pending offline changes: tap to drain them now (parity with phone).
                            if (pendingSyncCount > 0) {
                                BadgedBox(
                                    badge = { Badge { Text(pendingSyncCount.toString()) } }
                                ) {
                                    FilledIconButton(
                                        onClick = onSyncClick,
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = "Sync pending changes"
                                        )
                                    }
                                }
                            }
                            // Deferred 412 conflicts: open the resolution tray.
                            if (conflictCount > 0) {
                                BadgedBox(
                                    badge = { Badge { Text(conflictCount.toString()) } }
                                ) {
                                    FilledIconButton(
                                        onClick = onConflictsClick,
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = "Sync conflicts"
                                        )
                                    }
                                }
                            }
                            // View mode toggle
                            FilledIconButton(
                                onClick = {
                                    onViewModeChange(
                                        if (viewMode == NoteViewMode.GRID)
                                            NoteViewMode.LIST
                                        else
                                            NoteViewMode.GRID
                                    )
                                },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = if (viewMode == NoteViewMode.GRID)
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

                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                NoteSortBy.entries.forEach { sort ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                when (sort) {
                                                    NoteSortBy.LAST_MODIFIED -> "Last Modified"
                                                    NoteSortBy.TITLE_ASC -> "Title (A-Z)"
                                                    NoteSortBy.TITLE_DESC -> "Title (Z-A)"
                                                }
                                            )
                                        },
                                        onClick = {
                                            onSortByChange(sort)
                                            showSortMenu = false
                                        },
                                        leadingIcon = {
                                            if (sortBy == sort) {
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
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        placeholder = {
                            Text(
                                text = "Search notes...",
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
                            // Match News/Bookmarks/Deck: surfaceContainer
                            // for a clearly distinct search bar.
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(28.dp),
                        singleLine = true
                    )
                }
                }
            }
            // New-note action lives in the sidebar top bar now (see
            // NotesSidebarPaneContent), not a floating button over the list.
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            val bottomInset = paddingValues.calculateBottomPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = if (backdropBlur.isSupported) 0.dp else topInset,
                        bottom = bottomInset
                    )
                    .backdropBlurSource(backdropBlur)
            ) {
                // When the backdrop-blur source consumes the TopBar space, the outer
                // Box has top=0 so content can render under the blur. Loading / empty /
                // error overlays need their own top-inset padding to stay visible
                // instead of sitting hidden behind the TopAppBar + search bar.
                val overlayTopPadding = if (backdropBlur.isSupported) topInset else 0.dp
                when {
                    isLoading && notes.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = overlayTopPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    error != null && notes.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = overlayTopPadding)
                        ) {
                            ErrorContent(
                                error = error,
                                onRetry = onRefresh
                            )
                        }
                    }

                    notes.isEmpty() && !isLoading -> {
                        val reason = when {
                            searchQuery.isNotBlank() -> EmptyNotesReason.NO_SEARCH_RESULTS
                            showFavoritesOnly -> EmptyNotesReason.NO_FAVORITES
                            selectedCategory != null -> EmptyNotesReason.NO_CATEGORY_NOTES
                            else -> EmptyNotesReason.NO_NOTES
                        }
                        // Wrap the empty state in PullToRefreshBox + a scrollable LazyColumn
                        // so pull-to-refresh works even when there are no notes (otherwise
                        // there's nothing to pull and the user must relaunch to sync).
                        val emptyPullToRefreshState = rememberPullToRefreshState()
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = {
                                isRefreshing = true
                                onRefresh()
                            },
                            state = emptyPullToRefreshState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillParentMaxSize()
                                            .padding(top = overlayTopPadding),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        EmptyNotesContent(
                                            reason = reason,
                                            categoryName = selectedCategory ?: "",
                                            onCreateNote = onNewNote
                                        )
                                    }
                                }
                            }
                        }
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
                            if (viewMode == NoteViewMode.GRID) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 160.dp),
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        // Push first row below the TopAppBar+search when the
                                        // backdrop-blur source steals the outer top padding.
                                        top = if (backdropBlur.isSupported) topInset + 16.dp else 16.dp,
                                        bottom = 80.dp
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(
                                        items = notes,
                                        key = { it.id }
                                    ) { note ->
                                        NoteGridCard(
                                            note = note,
                                            onClick = { onNoteClick(note) },
                                            onFavoriteClick = { onFavoriteClick(note) }
                                        )
                                    }
                                }
                            } else {
                                val listState = rememberLazyListState()

                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = if (backdropBlur.isSupported) topInset + 16.dp else 16.dp,
                                        bottom = 80.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(
                                        items = notes,
                                        key = { it.id }
                                    ) { note ->
                                        SwipeableNoteCard(
                                            note = note,
                                            onClick = { onNoteClick(note) },
                                            onFavoriteClick = { onFavoriteClick(note) },
                                            onEditClick = { onNoteClick(note) },
                                            onDeleteClick = { onDeleteClick(note) },
                                            onCategoryClick = { onCategoryClick(note) }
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
