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
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkGridCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BulkEditingBar
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.EmptyBookmarksContent
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.FolderCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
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
    /** F22: marcadores sin subir (etiqueta «Pending»). */
    pendingBookmarkIds: Set<Int> = emptySet(),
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
    isRefreshing: Boolean,
    error: String?,
    /** Number of bookmark/folder mutations queued offline — drives the sync badge. */
    pendingSyncCount: Int = 0,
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
    onActionClick: (BookmarkAction) -> Unit,
    /** Invoked when a folder card is tapped while on the TRASH filter. */
    onRestoreFolder: (Folder) -> Unit = {},
    /** Invoked when the user confirms emptying the trash. */
    onEmptyTrash: () -> Unit = {},
    /** Mensaje pendiente de mostrar en el snackbar, o null. Ver [onSnackbarShown]. */
    snackbarMessage: String? = null,
    /** Se invoca cuando el snackbar ya se ha mostrado, para que el VM limpie el mensaje. */
    onSnackbarShown: () -> Unit = {},
    /** Monotonic counter; when it changes, the list scrolls to the first item. */
    scrollToTopEvent: Int = 0
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showFab by remember { mutableStateOf(true) }
    var previousScrollOffset by remember { mutableIntStateOf(0) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    // Show the pull spinner only when the pull started in THIS pane — both panes
    // share uiState.isRefreshing, so the sidebar pull must not light up the list.
    var refreshStartedHere by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) { if (!isRefreshing) refreshStartedHere = false }
    val backdropBlur = rememberBackdropBlurState()

    // While in bulk-selection mode, system back should exit selection first instead of
    // navigating away (previously back fell straight through to nav and could exit the
    // app). Composed inside the scaffold so it takes priority over the scaffold's own
    // back handling.
    BackHandler(enabled = isBulkMode) {
        onClearSelection()
    }

    // QA-A3-14: el atrás del SISTEMA se iba directo al scaffold, que devuelve el panel de la barra
    // lateral pero **no toca el ViewModel**: la carpeta seguía seleccionada por dentro. Con la raíz
    // en pantalla, «New folder» creaba dentro de la última carpeta abierta —comprobado en el
    // emulador el 2026-09-12: `QA_A3_Carpeta` acabó dentro de *Downloads*— y lo mismo el marcador
    // nuevo. Ahora hace exactamente lo que la flecha: subir de carpeta y, si no hay padre, volver.
    BackHandler(enabled = !isBulkMode && onBackClick != null) {
        if (!onNavigateUp()) {
            onBackClick?.invoke()
        }
    }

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

    // AND-4: el SnackbarHost estaba montado pero NADIE lo alimentaba, así que los 46
    // showSnackbar() del BookmarksViewModel —incluidos todos los errores de acción y el aviso
    // de que el servidor no vació la papelera— no llegaban nunca al usuario en Android.
    // clearSnackbar() existía en el VM y no lo llamaba nadie.
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            onSnackbarShown()
        }
    }


    val screenTitle = when {
        activeFilter == BookmarkFilter.ROOT -> "No folder"
        activeFilter == BookmarkFilter.RECENT -> "Recent"
        activeFilter == BookmarkFilter.FREQUENTLY_CLICKED -> "Frequently Clicked"
        activeFilter == BookmarkFilter.SHARED_WITH_YOU -> "Shared with You"
        activeFilter == BookmarkFilter.ARCHIVED -> "Archived"
        activeFilter == BookmarkFilter.DUPLICATED -> "Duplicated"
        activeFilter == BookmarkFilter.BROKEN_LINKS -> "Broken Links"
        // QA-A3-12: era el único filtro sin título, así que la barra decía «Bookmarks» y no había
        // forma de saber que estabas en una vista filtrada.
        activeFilter == BookmarkFilter.UNTAGGED -> "Untagged"
        activeFilter == BookmarkFilter.TRASH -> "Trash"
        selectedFolder != null -> selectedFolder.title
        else -> "Bookmarks"
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                Column {
                    // AND-749: pararrayos del foco. Va el PRIMERO a propósito — la captura
                    // automática del pane cae aquí en vez de en el buscador, y así el teclado
                    // no se abre solo al entrar.
                    FocusSink()
                    if (isBulkMode) {
                        BulkEditingBar(
                            selectedCount = selectedBookmarks.size,
                            onSelectAll = onSelectAll,
                            onClearSelection = onClearSelection,
                            onDelete = onBulkDelete,
                            onMoveToFolder = onBulkMove,
                            onAddTags = onBulkTag,
                            permiteEditar = activeFilter != BookmarkFilter.TRASH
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
                                // AND-750: la flecha sube por la jerarquía de carpetas, y cuando no
                                // hay padre recurre a `onBackClick` — que en tablet es null porque
                                // los dos paneles ya están a la vista. Antes eso no se notaba: la
                                // pila SIEMPRE tenía algo, porque cada salto desde la barra lateral
                                // se apilaba (justamente el bug). Ahora una carpeta de primer nivel
                                // deja la pila vacía, así que sin este guard la flecha quedaría ahí
                                // sin hacer nada. Se muestra sólo si tiene a dónde ir.
                                val canGoUp = selectedFolder != null &&
                                    (folderStack.isNotEmpty() || onBackClick != null)
                                if (canGoUp) {
                                    // La flecha va en `FilledIconButton` como en Notes, Deck y
                                    // News: Bookmarks era la única con un `IconButton` pelado,
                                    // sin el círculo de fondo.
                                    FilledIconButton(
                                        onClick = {
                                            if (!onNavigateUp()) {
                                                onBackClick?.invoke()
                                            }
                                        },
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
                                } else if (selectedFolder == null && onBackClick != null) {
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
                                // Pending offline changes: tap to drain them now (push + refresh).
                                // Mirrors the Notes/News pending indicator. Bookmarks have no
                                // conflicts, so there's no separate warning badge.
                                if (pendingSyncCount > 0) {
                                    BadgedBox(
                                        badge = { Badge { Text(pendingSyncCount.toString()) } },
                                        modifier = Modifier.padding(end = 4.dp)
                                    ) {
                                        FilledIconButton(
                                            onClick = onRefresh,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            modifier = Modifier.semantics {
                                                contentDescription = "Sync pending changes"
                                                role = Role.Button
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Sync,
                                                contentDescription = null
                                            )
                                        }
                                    }
                                }
                                // Empty trash button — only visible inside the trash filter
                                // when there's at least one item to delete.
                                if (activeFilter == BookmarkFilter.TRASH &&
                                    (bookmarks.isNotEmpty() || currentFolderChildren.isNotEmpty())
                                ) {
                                    FilledIconButton(
                                        onClick = { showEmptyTrashConfirm = true },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                        ),
                                        // Explicit contentDescription on the button so TalkBack
                                        // announces "Empty trash, button" even when the inner
                                        // Icon's description doesn't merge (e.g. if wrapped
                                        // in a clearAndSetSemantics ancestor).
                                        modifier = Modifier.testTag("bm_empty_trash").semantics {
                                            contentDescription = "Empty trash permanently"
                                            role = Role.Button
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteSweep,
                                            contentDescription = null
                                        )
                                    }
                                }
                                // View mode toggle — description reflects the action (what the
                                // tap will DO), not the current state, which is standard a11y
                                // practice for toggle buttons.
                                val viewToggleDescription = if (viewMode == BookmarkViewMode.GRID) {
                                    "Switch to list view"
                                } else {
                                    "Switch to grid view"
                                }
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
                                    ),
                                    modifier = Modifier
                                        .testTag("bm_viewmode_toggle")
                                        .semantics {
                                            contentDescription = viewToggleDescription
                                            role = Role.Button
                                        }
                                ) {
                                    Icon(
                                        imageVector = if (viewMode == BookmarkViewMode.GRID)
                                            Icons.AutoMirrored.Filled.ViewList
                                        else
                                            Icons.Default.GridView,
                                        contentDescription = null
                                    )
                                }

                                // Sort button (opens a dropdown)
                                // QA-A3-13: sólo donde el orden se aplica de verdad. En Recent,
                                // Frequently clicked y las vistas que vienen directas del servidor
                                // el menú se abría, la marca se movía y la lista no cambiaba.
                                if (activeFilter.admiteOrden) {
                                FilledIconButton(
                                    onClick = { showSortMenu = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("bm_sort_menu").semantics {
                                        contentDescription = "Sort options"
                                        role = Role.Button
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = null
                                    )
                                }

                                val effectiveSortBy = when (activeFilter) {
                                    BookmarkFilter.FREQUENTLY_CLICKED -> BookmarkSortBy.CLICK_COUNT
                                    BookmarkFilter.RECENT -> BookmarkSortBy.ADDED
                                    else -> sortBy
                                }

                                AppDropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    BookmarkSortBy.entries.forEach { sort ->
                                        AppDropdownMenuSelectableItem(
                                            text = when (sort) {
                                                BookmarkSortBy.LAST_MODIFIED -> "Last Modified"
                                                BookmarkSortBy.TITLE -> "Title"
                                                BookmarkSortBy.URL -> "URL"
                                                BookmarkSortBy.CLICK_COUNT -> "Most Visited"
                                                BookmarkSortBy.ADDED -> "Date Added"
                                            },
                                            selected = effectiveSortBy == sort,
                                            onClick = {
                                                onSortByChange(sort)
                                                showSortMenu = false
                                            },
                                            // El tag sale del enum: si manana se anade un orden,
                                            // se etiqueta solo y ningun test se queda ciego.
                                            modifier = Modifier.testTag(
                                                "bm_sort_option_" + sort.name.lowercase()
                                            )
                                        )
                                    }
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
                                // AND-746: era `surface.copy(alpha = 0.9f)`, que en M3 queda a un
                                // paso indistinguible del `background` del Surface de detrás — la
                                // barra desaparecía. Deck, News y Notes usan `surfaceContainer`,
                                // que es el rol pensado para esto; Bookmarks era el único distinto.
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                                    val on = selectedTags.contains(tag)
                                    // Colores por defecto (`secondaryContainer`) y la marca de
                                    // verificación, como los chips de categoría de Notes. Estaban
                                    // pintados con `primary`/`onPrimary`: una etiqueta elegida
                                    // pesaba en la pantalla más que el propio marcador, y era el
                                    // único chip de la app que lo hacía.
                                    FilterChip(
                                        selected = on,
                                        onClick = { onTagToggled(tag) },
                                        label = { Text(tag) },
                                        leadingIcon = if (on) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }
                }
            },
            floatingActionButton = {
                AnimatedVisibility(
                    // Dentro de la PAPELERA no se crea nada: el marcador se crearía en la raíz
                    // y desaparecería de la pantalla en el acto. Es además la regla que ya sigue el
                    // estado vacío de las vistas calculadas (`EmptyBookmarksContent` no ofrece
                    // añadir en Broken links / Shared / Duplicated).
                    visible = showFab && !isLoading && error == null && !isBulkMode &&
                        activeFilter != BookmarkFilter.TRASH,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it * 2 }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it * 2 })
                ) {
                    // AND-747: este era el único FAB de la app pintado con `primary`/`onPrimary`
                    // (azul oscuro, icono blanco). El resto va por `AppCreateFab`, que usa
                    // `primaryContainer`, así que al entrar en una carpeta de Bookmarks el botón
                    // cambiaba de color de golpe. Un mismo gesto no puede cambiar de aspecto según
                    // la pantalla: se unifica en el componente compartido.
                    AppCreateFab(
                        modifier = Modifier.testTag("bm_fab_add"),
                        contentDescription = "Add Bookmark",
                        onClick = onCreateBookmark
                    )
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = if (backdropBlur.isSupported) 0.dp else topInset,
                        bottom = paddingValues.calculateBottomPadding()
                    )
                    .backdropBlurSource(backdropBlur)
            ) {
                // When the backdrop-blur source consumes the TopBar space, the outer
                // Box has top=0 so content can render under the blur. Loading / empty /
                // error overlays need their own top-inset padding to stay visible
                // instead of sitting hidden behind the TopAppBar + search bar.
                val overlayTopPadding = if (backdropBlur.isSupported) topInset else 0.dp
                // Buscar tiene que estrechar TAMBIÉN las tarjetas de carpeta. En *Trash* y
                // en *Shared with you* no se filtraban: escribías cualquier cosa en el buscador
                // y seguían saliendo las ~40 carpetas borradas, tapando los marcadores que sí
                // coincidían (medido el 2026-09-02). En el resto de vistas se escondían enteras
                // al buscar; estrecharlas es mejor, y es lo que hace la web.
                val carpetasVisibles = if (searchQuery.isBlank()) currentFolderChildren
                    else currentFolderChildren.filter { it.title.contains(searchQuery, ignoreCase = true) }
                when {
                    isLoading && bookmarks.isEmpty() -> {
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

                    error != null -> {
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

                    // Show the empty state only when BOTH bookmarks and folder cards are empty.
                    // `Shared with you` intentionally leaves `bookmarks` empty and fills
                    // `currentFolderChildren` with the shared folders — in that case we want
                    // the folder cards to render, not the empty state.
                    //
                    // Se mira `carpetasVisibles`, no la lista entera: buscando algo que no está,
                    // las carpetas ya no cuentan y así sale el "no hay resultados" con el término,
                    // en vez de una pantalla con 40 carpetas y ningún marcador.
                    bookmarks.isEmpty() && carpetasVisibles.isEmpty() && !isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = overlayTopPadding)
                        ) {
                            EmptyBookmarksContent(
                                onCreateBookmark = onCreateBookmark,
                                activeFilter = activeFilter,
                                searchQuery = searchQuery
                            )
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
                            // Folder cards should only appear when we're genuinely browsing
                            // the folder tree (no tag/search filter applied), or on filters
                            // where folders ARE the primary content:
                            //  - SHARED_WITH_YOU → folders other users shared with me
                            //  - TRASH → deleted folders awaiting restore/permanent delete
                            // On tablet the sidebar already shows folders, so the detail pane omits them.
                            val showFolders = carpetasVisibles.isNotEmpty() && when (activeFilter) {
                                // Shared / Trash folders don't appear in the sidebar, so they must
                                // render here on EVERY layout — including tablet/expanded, where the
                                // detail pane otherwise omits folders. (This was the "Shared with you
                                // is empty on tablet" bug.)
                                BookmarkFilter.SHARED_WITH_YOU,
                                BookmarkFilter.TRASH -> true
                                // Browsing INSIDE a folder shows its subfolders as cards on EVERY
                                // layout (phone AND tablet — iOS parity, pedido 2026-07-16). The flat
                                // "All bookmarks" root still omits them (redundant with the sidebar +
                                // the flat list already includes their bookmarks).
                                BookmarkFilter.ALL -> selectedFolder != null &&
                                    selectedTags.isEmpty() &&
                                    searchQuery.isEmpty()
                                else -> false
                            }
                            if (viewMode == BookmarkViewMode.GRID) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 160.dp),
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = if (backdropBlur.isSupported) topInset + 16.dp else 16.dp,
                                        bottom = 80.dp
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (showFolders) {
                                        items(
                                            items = carpetasVisibles,
                                            key = { "folder_${it.id}" }
                                        ) { folder ->
                                            FolderCard(
                                                folder = folder,
                                                // Inside trash the folder can't be browsed, tap restores it.
                                                onClick = if (activeFilter == BookmarkFilter.TRASH) {
                                                    { onRestoreFolder(folder) }
                                                } else {
                                                    { onFolderClick(folder) }
                                                }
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
                                            onActionClick = { onActionClick(it) },
                                            inTrash = activeFilter == BookmarkFilter.TRASH
                                        )
                                    }
                                }
                            } else {
                                // Reset scroll whenever the "context" changes (filter / folder / tag / search),
                                // otherwise the previous offset lands on a random spot of the new list.
                                val scrollKey = listOf(
                                    activeFilter,
                                    selectedFolder?.id ?: -1,
                                    selectedTags,
                                    searchQuery
                                )
                                val listState = androidx.compose.runtime.saveable.rememberSaveable(
                                    scrollKey,
                                    saver = androidx.compose.foundation.lazy.LazyListState.Saver
                                ) { androidx.compose.foundation.lazy.LazyListState() }

                                LaunchedEffect(listState.firstVisibleItemScrollOffset) {
                                    val currentOffset = listState.firstVisibleItemScrollOffset
                                    if (kotlin.math.abs(currentOffset - previousScrollOffset) > 10) {
                                        showFab = currentOffset < previousScrollOffset ||
                                                listState.firstVisibleItemIndex == 0
                                        previousScrollOffset = currentOffset
                                    }
                                }

                                // React to the VM's one-shot scroll-to-top event so a
                                // newly created bookmark (sorted first by default) is
                                // visible instead of hidden below the fold.
                                LaunchedEffect(scrollToTopEvent) {
                                    if (scrollToTopEvent > 0) {
                                        val antes = listState.layoutInfo.totalItemsCount
                                        listState.animateScrollToItem(0)
                                        // El evento llega antes de que Room emita la fila nueva, y al
                                        // insertarse arriba la lista conserva el primer elemento que
                                        // tenía: el marcador nuevo quedaba por encima, tapado por la
                                        // cabecera (autopass 2026-10-07, visto en BookmarksTrashE2ETest).
                                        // Se espera a que cambie el número de filas y se vuelve arriba.
                                        kotlinx.coroutines.withTimeoutOrNull(5_000L) {
                                            while (listState.layoutInfo.totalItemsCount == antes) {
                                                kotlinx.coroutines.delay(50)
                                            }
                                        }
                                        listState.animateScrollToItem(0)
                                    }
                                }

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
                                    if (showFolders) {
                                        items(
                                            items = carpetasVisibles,
                                            key = { "folder_${it.id}" }
                                        ) { folder ->
                                            FolderCard(
                                                folder = folder,
                                                // Inside trash the folder can't be browsed, tap restores it.
                                                onClick = if (activeFilter == BookmarkFilter.TRASH) {
                                                    { onRestoreFolder(folder) }
                                                } else {
                                                    { onFolderClick(folder) }
                                                }
                                            )
                                        }
                                    }

                                    items(
                                        items = bookmarks,
                                        key = { it.id }
                                    ) { bookmark ->
                                        BookmarkCard(
                                            isPending = bookmark.id in pendingBookmarkIds,
                                            bookmark = bookmark,
                                            isSelected = selectedBookmarks.contains(bookmark.id),
                                            isBulkMode = isBulkMode,
                                            onClick = { onBookmarkClick(bookmark) },
                                            onLongClick = { onBookmarkLongClick(bookmark.id) },
                                            onActionClick = { onActionClick(it) },
                                            inTrash = activeFilter == BookmarkFilter.TRASH,
                                            // Misma acción que los chips de arriba: la etiqueta
                                            // entra y sale del filtro.
                                            onTagClick = onTagToggled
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

    if (showEmptyTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text("Empty trash?") },
            text = {
                Text("This will permanently delete all items currently in the trash. This cannot be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmptyTrashConfirm = false
                        onEmptyTrash()
                    }
                ) { Text("Empty trash", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
