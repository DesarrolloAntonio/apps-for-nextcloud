package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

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
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.LabelOff
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.EmptyNotesContent
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.EmptyNotesReason
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteCard
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteGridCard
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.SwipeableNoteCard
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteSortBy
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteViewMode
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import androidx.compose.ui.tooling.preview.Preview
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
    isRefreshing: Boolean,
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
    /** Ids of the notes with an unresolved 412 conflict, to mark them in the list. */
    conflictNoteIds: Set<Int> = emptySet(),
    /** Ids of the notes that have not been uploaded yet, for the "Pending" mark. */
    pendingNoteIds: Set<Int> = emptySet(),
    onNewNote: () -> Unit,
    onRefresh: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    // Compact style (phone default): render the category filter as horizontal chips
    // between the search bar and the list — mirrors the iOS NotesListView layout so the
    // user never has to open a separate categories screen. Off by default so the tablet
    // 3-pane layout (which has a dedicated sidebar) is unaffected.
    showCategoryChips: Boolean = false,
    /** Notes without a category, for the "Uncategorized" chip of the Compact style. */
    uncategorizedCount: Int = 0,
    onSelectCategory: (String?) -> Unit = {},
    onToggleFavorites: () -> Unit = {},
    // Offline-first indicators — shown in this top bar only in Compact style, where there
    // is no sidebar to host them (tablet keeps them in NotesSidebarPaneContent).
    pendingSyncCount: Int = 0,
    conflictCount: Int = 0,
    onSyncClick: () -> Unit = {},
    onConflictsClick: () -> Unit = {},
    // Non-null in Compact only → renders a "switch to Sidebar style" button in the top bar.
    onToggleListStyle: (() -> Unit)? = null
) {
    var showSortMenu by remember { mutableStateOf(false) }
    // Show the pull spinner only when the pull started in THIS pane — both panes
    // share uiState.isRefreshing, so without this the sidebar pull would light up
    // the list pane's spinner on tablet.
    var refreshStartedHere by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) { if (!isRefreshing) refreshStartedHere = false }

    val screenTitle = when {
        showFavoritesOnly -> "Favorites"
        selectedCategory == "" -> "Uncategorized"
        selectedCategory != null -> selectedCategory
        // On tablet the two panes are visible at the same time and the sidebar is already titled "Notes":
        // putting "Notes" here too repeated the same word twice in the same header. This pane
        // is the CONTENT of the chosen filter, so it is named like the filter, same as iOS, which
        // passes `rootTitle: "All notes"` to its right pane.
        isExpanded -> "All notes"
        else -> "Notes"
    }

    val backdropBlur = rememberBackdropBlurState()

    // The SnackbarHost does NOT go here. It used to, and that is why save errors were not shown: on
    // the phone the scaffold composes one pane at a time, so with the editor in front this pane
    // does not exist. It lives in `NotesAdaptiveScreen`, above the panes.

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
                    // Absorbs the initial focus so the search field below does not take it.
                    FocusSink()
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
                            // List-style toggle (Compact → Sidebar). Only present in
                            // Compact, where this list is the phone entry screen.
                            onToggleListStyle?.let { toggle ->
                                FilledIconButton(
                                    onClick = toggle,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ViewSidebar,
                                        contentDescription = "Switch to sidebar view"
                                    )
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

                            AppDropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                NoteSortBy.entries.forEach { sort ->
                                    AppDropdownMenuSelectableItem(
                                        text = when (sort) {
                                            NoteSortBy.LAST_MODIFIED -> "Last Modified"
                                            NoteSortBy.TITLE_ASC -> "Title (A-Z)"
                                            NoteSortBy.TITLE_DESC -> "Title (Z-A)"
                                        },
                                        selected = sortBy == sort,
                                        onClick = {
                                            onSortByChange(sort)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }

                            // Compact style has no sidebar, so surface the offline-first
                            // sync/conflict indicators + new-note action here (parity with
                            // the iOS NotesListView toolbar).
                            if (showCategoryChips && pendingSyncCount > 0) {
                                BadgedBox(badge = { Badge { Text(pendingSyncCount.toString()) } }) {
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
                            if (showCategoryChips && conflictCount > 0) {
                                BadgedBox(badge = { Badge { Text(conflictCount.toString()) } }) {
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
                            // The "+" for a new note. On the phone it is the FAB at the bottom
                            // right; on tablet it lives HERE, in the list pane's bar, and goes
                            // last on purpose: it is the closest point to the editor, which is where
                            // the effect is seen. It used to be in the sidebar and you tapped at the far left
                            // while the change happened ~2000 px away, in the periphery: you
                            // did not notice. Also, creation belongs to the collection (the list), not
                            // to the filter (the categories), like Apple Notes or Mail.
                            if (isExpanded) {
                                FilledIconButton(
                                    onClick = onNewNote,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "New note"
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

                    // Compact style: horizontal category filter chips (parity with iOS).
                    if (showCategoryChips) {
                        NoteCategoryChips(
                            categories = categories,
                            uncategorizedCount = uncategorizedCount,
                            selectedCategory = selectedCategory,
                            showFavoritesOnly = showFavoritesOnly,
                            onAllClick = { onSelectCategory(null) },
                            onFavoritesClick = onToggleFavorites,
                            onCategoryClick = { onSelectCategory(it) },
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }
                }
            },
            // On the phone the "+" is the FAB at the bottom right, and it goes on
            // EVERY screen that shows notes, not only the root. It used to be conditioned on
            // `showCategoryChips` (i.e. only the Compact style) on the argument that in the
            // Sidebar style this is a drill-in and the FAB would be "superfluous": that was false, because it left the
            // list of a category with NO way to create a note. And it is exactly where it makes the most
            // sense: `startNewNote()` inherits `selectedCategory`, so the note is born already
            // inside the category you are looking at.
            // On tablet (`isExpanded`) there is no FAB: the "+" lives at the top, in the bar actions.
            floatingActionButton = {
                if (!isExpanded) {
                    AppCreateFab(contentDescription = "New note", onClick = onNewNote)
                }
            }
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
                            isRefreshing = isRefreshing && refreshStartedHere,
                            onRefresh = {
                                refreshStartedHere = true
                                onRefresh()
                            },
                            state = emptyPullToRefreshState,
                            modifier = Modifier.fillMaxSize(),
                            indicator = {
                                PullToRefreshDefaults.Indicator(
                                    state = emptyPullToRefreshState,
                                    isRefreshing = isRefreshing && refreshStartedHere,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = overlayTopPadding)
                                )
                            }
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
                            isRefreshing = isRefreshing && refreshStartedHere,
                            onRefresh = {
                                refreshStartedHere = true
                                onRefresh()
                            },
                            state = pullToRefreshState,
                            modifier = Modifier.fillMaxSize(),
                            // Push the spinner below the (blurred) top bar so it
                            // isn't hidden/blurred behind it while pulling.
                            indicator = {
                                PullToRefreshDefaults.Indicator(
                                    state = pullToRefreshState,
                                    isRefreshing = isRefreshing && refreshStartedHere,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = overlayTopPadding)
                                )
                            }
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
                                            hasConflict = note.id in conflictNoteIds,
                                            hasPendingSync = note.id in pendingNoteIds,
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

/**
 * Horizontal category filter used by the Compact style (phone). Mirrors the iOS
 * NotesListView chips: a tinted "All" and "Favorites" quick filter, then one neutral
 * chip per category. The three are mutually exclusive because the VM's selectCategory /
 * toggleFavoritesFilter each clear the other filter.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteCategoryChips(
    categories: List<String>,
    /** How many notes have no category: with 0 the chip is not drawn. */
    uncategorizedCount: Int,
    selectedCategory: String?,
    showFavoritesOnly: Boolean,
    onAllClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onCategoryClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "chip_all") {
            FilterChip(
                selected = !showFavoritesOnly && selectedCategory == null,
                onClick = onAllClick,
                label = { Text("All") }
            )
        }
        item(key = "chip_favorites") {
            FilterChip(
                selected = showFavoritesOnly,
                onClick = onFavoritesClick,
                label = { Text("Favorites") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }
        items(items = categories, key = { "chip_$it" }) { category ->
            FilterChip(
                selected = !showFavoritesOnly && selectedCategory == category,
                onClick = { onCategoryClick(category) },
                label = { Text(category) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Label,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }
        // Notes without a category need their door too. The sidebar already had its
        // "Uncategorized" row; in the Compact style (the phone default) there
        // was none, so they were only reachable through "All".
        if (uncategorizedCount > 0) {
            item(key = "chip_uncategorized") {
                FilterChip(
                    // "" is the sentinel for "no category"; null is "all".
                    selected = !showFavoritesOnly && selectedCategory == "",
                    onClick = { onCategoryClick("") },
                    label = { Text("Uncategorized") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.LabelOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }
        }
    }
}

// States that are hard to reach with the app in hand: you would have to cut the network at the right moment.

private val previewNotes = listOf(
    Note(1, "Monday meeting", "Review the backlog and close the release.", "Work", true, 1_756_000_000L),
    Note(2, "Shopping list", "Bread, coffee, and that fruit I can never remember.", "", false, 1_755_900_000L),
    Note(3, "", "Sometimes the first line IS the title, so the card has to cope with an " +
        "empty title without leaving a weird gap.", "Personal", false, 1_755_800_000L)
)

@Composable
private fun NotesContentPanePreviewHost(
    notes: List<Note>,
    isLoading: Boolean = false,
    error: String? = null,
    isExpanded: Boolean = false,
    showCategoryChips: Boolean = false
) {
    MaterialTheme {
        NotesContentPaneContent(
            notes = notes,
            selectedNote = null,
            searchQuery = "",
            selectedCategory = null,
            showFavoritesOnly = false,
            isLoading = isLoading,
            isRefreshing = false,
            error = error,
            categories = listOf("Trabajo", "Personal", "Recetas"),
            sortBy = NoteSortBy.LAST_MODIFIED,
            viewMode = NoteViewMode.LIST,
            isExpanded = isExpanded,
            onSearchQueryChange = {},
            onSortByChange = {},
            onViewModeChange = {},
            onNoteClick = {},
            onFavoriteClick = {},
            onDeleteClick = {},
            onCategoryClick = {},
            onNewNote = {},
            onRefresh = {},
            showCategoryChips = showCategoryChips
        )
    }
}

@Preview(name = "Phone with chips", device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun NotesContentPanePhonePreview() {
    NotesContentPanePreviewHost(notes = previewNotes, showCategoryChips = true)
}

@Preview(name = "Cargando", device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun NotesContentPaneLoadingPreview() {
    NotesContentPanePreviewHost(notes = emptyList(), isLoading = true)
}

@Preview(name = "Error without cache", device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun NotesContentPaneErrorPreview() {
    NotesContentPanePreviewHost(
        notes = emptyList(),
        error = "Unable to resolve host \"cloud.example.com\""
    )
}

// Tablet: no FAB, the "+" lives in the bar actions.
@Preview(name = "Tablet", device = "spec:width=1280dp,height=800dp,dpi=240")
@Composable
fun NotesContentPaneTabletPreview() {
    NotesContentPanePreviewHost(notes = previewNotes, isExpanded = true)
}
