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
    /** Ids de las notas con un conflicto 412 sin resolver, para marcarlas en la lista. */
    conflictNoteIds: Set<Int> = emptySet(),
    /** Ids de las notas que aún no han subido, para la marca «Pending». */
    pendingNoteIds: Set<Int> = emptySet(),
    onNewNote: () -> Unit,
    onRefresh: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    // Compact style (phone default): render the category filter as horizontal chips
    // between the search bar and the list — mirrors the iOS NotesListView layout so the
    // user never has to open a separate categories screen. Off by default so the tablet
    // 3-pane layout (which has a dedicated sidebar) is unaffected.
    showCategoryChips: Boolean = false,
    /** Notas sin categoría, para el chip «Uncategorized» del estilo Compact. */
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
        // En tablet los dos paneles se ven a la vez y la barra lateral ya se titula "Notes": poner
        // "Notes" también aquí dejaba la misma palabra dos veces en la misma cabecera. Este panel
        // es el CONTENIDO del filtro elegido, así que se llama como el filtro — igual que iOS, que
        // pasa `rootTitle: "All notes"` a su panel derecho.
        isExpanded -> "All notes"
        else -> "Notes"
    }

    val backdropBlur = rememberBackdropBlurState()

    // AND-4: el SnackbarHost NO va aquí. Estuvo, y por eso los errores de guardar no se veían: en
    // el teléfono el scaffold compone un panel cada vez, así que con el editor delante este panel
    // no existe. Vive en `NotesAdaptiveScreen`, por encima de los tres paneles.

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
                    // AND-749: absorbe el foco inicial para que no lo pille el buscador de abajo.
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
                            // AND-51: el "+" de nueva nota. En el teléfono es el FAB de abajo a la
                            // derecha; en tablet vive AQUÍ, en la barra del panel de la lista, y va
                            // el último a propósito: es el punto más cercano al editor, que es donde
                            // se ve el efecto. Estaba en la barra lateral y pulsabas a la izquierda
                            // del todo mientras el cambio ocurría a ~2000 px, en la periferia: no te
                            // enterabas. Además la creación pertenece a la colección (la lista), no
                            // al filtro (las categorías) — como Apple Notes o Mail.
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
            // AND-51 / AND-748: en el teléfono el "+" es el FAB de abajo a la derecha, y va en
            // TODA pantalla que muestre notas, no solo en la raíz. Antes se condicionaba a
            // `showCategoryChips` (o sea, solo el estilo Compact) con el argumento de que en el
            // estilo Sidebar esto es un drill-in y el FAB "sobraría": era falso, porque dejaba la
            // lista de una categoría SIN ninguna forma de crear una nota. Y es justo donde más
            // sentido tiene — `startNewNote()` hereda `selectedCategory`, así que la nota nace ya
            // dentro de la categoría que estás viendo.
            // En tablet (`isExpanded`) no hay FAB: el "+" vive arriba, en las acciones de la barra.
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
    /** Cuántas notas no tienen categoría: con 0 el chip no se pinta. */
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
        // Las notas sin categoría también necesitan su puerta. La barra lateral ya tenía su fila
        // «Uncategorized»; en el estilo Compact —que es el que trae el teléfono por defecto— no
        // había ninguna, así que sólo se llegaba a ellas por «All».
        if (uncategorizedCount > 0) {
            item(key = "chip_uncategorized") {
                FilterChip(
                    // "" es el centinela de «sin categoría»; null es «todas».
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

// Estados que cuesta alcanzar con la app en la mano: hay que tirar la red en el momento justo.

private val previewNotes = listOf(
    Note(1, "Reunión del lunes", "Repasar el backlog y cerrar QA-20.", "Trabajo", true, 1_756_000_000L),
    Note(2, "Lista de la compra", "Pan, café, y la fruta esa que nunca me acuerdo.", "", false, 1_755_900_000L),
    Note(3, "", "A veces la primera línea ES el título, así que la tarjeta tiene que aguantar un " +
        "título vacío sin dejar un hueco raro.", "Personal", false, 1_755_800_000L)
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

@Preview(name = "Teléfono con chips", device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun NotesContentPanePhonePreview() {
    NotesContentPanePreviewHost(notes = previewNotes, showCategoryChips = true)
}

@Preview(name = "Cargando", device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun NotesContentPaneLoadingPreview() {
    NotesContentPanePreviewHost(notes = emptyList(), isLoading = true)
}

@Preview(name = "Error sin caché", device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun NotesContentPaneErrorPreview() {
    NotesContentPanePreviewHost(
        notes = emptyList(),
        error = "Unable to resolve host \"nas.local\""
    )
}

// Tablet: sin FAB, el "+" vive en las acciones de la barra (AND-51).
@Preview(name = "Tablet", device = "spec:width=1280dp,height=800dp,dpi=240")
@Composable
fun NotesContentPaneTabletPreview() {
    NotesContentPanePreviewHost(notes = previewNotes, isExpanded = true)
}
