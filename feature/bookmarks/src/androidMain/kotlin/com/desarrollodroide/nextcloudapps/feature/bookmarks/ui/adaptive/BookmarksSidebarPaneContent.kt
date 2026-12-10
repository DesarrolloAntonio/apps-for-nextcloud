package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.connectedListItemShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.components.SectionLabel
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

/**
 * Sidebar pane for the bookmarks adaptive layout.
 * Follows the same visual pattern as NewsFeedsPaneContent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksSidebarPaneContent(
    folders: List<Folder>,
    tags: List<String>,
    selectedFolder: Folder?,
    activeFilter: BookmarkFilter,
    selectedTags: Set<String>,
    isExpanded: Boolean,
    onFolderSelected: (Folder) -> Unit,
    onFilterSelected: (BookmarkFilter) -> Unit,
    onTagToggled: (String) -> Unit,
    onNavigateToRoot: () -> Unit,
    onAddBookmark: () -> Unit,
    onCreateFolder: () -> Unit,
    onEditFolder: (Folder) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
    onMoveFolder: (Folder) -> Unit,
    onFolderDetails: (Folder) -> Unit = {},
    onSelectFolder: (Folder) -> Unit = {},
    onShareFolder: (Folder) -> Unit = {},
    selectedFolders: Set<Int> = emptySet(),
    isFolderSelectionMode: Boolean = false,
    /**
     * Mensaje pendiente para el snackbar, o null (QA-A3-08).
     *
     * En el teléfono ESTA es la pantalla de entrada de Bookmarks y no tenía `snackbarHost`: los
     * avisos del ViewModel —«Couldn't sync», un movimiento de carpeta rechazado sin red, los
     * errores de compartir— no se veían hasta entrar en una lista, cuando ya no venían a cuento.
     * En tablet lo enseña el panel de contenido, que se ve a la vez: por eso llega null desde allí.
     */
    snackbarMessage: String? = null,
    onSnackbarShown: () -> Unit = {},
    currentUserId: String? = null,
    /** Carpetas ajenas con permiso de escritura (raíces compartidas). Ver `BookmarksUiState`. */
    writableSharedFolders: Set<Int> = emptySet(),
    onClearFolderSelection: () -> Unit = {},
    onDeleteSelectedFolders: () -> Unit = {},
    onMoveSelectedFolders: () -> Unit = {},
    onRenameTag: (String) -> Unit,
    onDeleteTag: (String) -> Unit,
    onBackClick: (() -> Unit)? = null,
    tagCounts: Map<String, Int> = emptyMap(),
    folderCounts: Map<Int, Int> = emptyMap(),
    totalBookmarkCount: Int = 0,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {}
) {
    val backdropBlur = rememberBackdropBlurState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(snackbarMessage) {
            snackbarMessage?.let { mensaje ->
                snackbarHostState.showSnackbar(mensaje)
                onSnackbarShown()
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                TopAppBar(
                    title = {
                        Text(
                            text = "Bookmarks",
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
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        // AND-51: FAB en teléfono; en tablet el FAB tapaba el ⋮ de una carpeta —y una
                        // barra lateral no se scrollea, así que quedaba tapado para siempre.
                        if (isExpanded) {
                            var showAddMenu by remember { mutableStateOf(false) }
                            Box {
                                FilledIconButton(
                                    onClick = { showAddMenu = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add")
                                }
                                AppDropdownMenu(
                                    expanded = showAddMenu,
                                    onDismissRequest = { showAddMenu = false }
                                ) {
                                    BookmarksAddMenuItems(
                                        onNewBookmark = { showAddMenu = false; onAddBookmark() },
                                        onNewFolder = { showAddMenu = false; onCreateFolder() }
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
                }
            },
            floatingActionButton = {
                if (!isExpanded) {
                    AppCreateFab(
                        contentDescription = "Add",
                        modifier = Modifier.testTag("bm_new_folder")
                    ) { expanded, dismiss ->
                        AppDropdownMenu(expanded = expanded, onDismissRequest = dismiss) {
                            BookmarksAddMenuItems(
                                onNewBookmark = { dismiss(); onAddBookmark() },
                                onNewFolder = { dismiss(); onCreateFolder() }
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            val pullToRefreshState = rememberPullToRefreshState()
            // The sidebar is the first screen (and the only one on a phone), so it
            // needs its own pull-to-refresh. Both panes share uiState.isRefreshing,
            // so gate the spinner on whether the pull started HERE — otherwise on
            // tablet it would jump to the content pane.
            var refreshStartedHere by remember { mutableStateOf(false) }
            LaunchedEffect(isRefreshing) { if (!isRefreshing) refreshStartedHere = false }
            PullToRefreshBox(
                isRefreshing = isRefreshing && refreshStartedHere,
                onRefresh = {
                    refreshStartedHere = true
                    onRefresh()
                },
                state = pullToRefreshState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (backdropBlur.isSupported) 0.dp else topInset)
                    .backdropBlurSource(backdropBlur),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = isRefreshing && refreshStartedHere,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (backdropBlur.isSupported) topInset else 0.dp)
                    )
                }
            ) {
                // AND-749/678/AND-50, otra vez y aquí: el buscador de etiquetas es un `TextField`
                // dentro de la lista. Al ENTRAR por primera vez no molesta porque las etiquetas
                // están fuera de pantalla y ni se componen; pero al **volver de una etiqueta** el
                // `LazyColumn` restaura su posición con el campo ya visible, el pane pide el foco
                // inicial y se lo lleva él: teclado en la cara y la lista saltando.
                //
                // Reproducido en el emulador desde un arranque limpio el 2026-08-10:
                // `mInputShown=false` al abrir Bookmarks, y `true` nada más volver de un tag.
                // El sumidero se lo queda antes; tocar el campo sigue enfocándolo con normalidad.
                FocusSink()

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (backdropBlur.isSupported) topInset + 16.dp else 16.dp,
                        bottom = if (isExpanded) 16.dp else 88.dp // AND-51: hueco para el FAB
                    ),
                    // Tight spacing so connected-group cards visually touch.
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Quick Access section
                    item {
                        SectionLabel("Quick Access")
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Bookmark,
                            title = "All bookmarks",
                            testTag = "bm_filter_all",
                            isSelected = activeFilter == BookmarkFilter.ALL && selectedFolder == null,
                            onClick = onNavigateToRoot,
                            count = if (totalBookmarkCount > 0) totalBookmarkCount else null,
                            shape = connectedListItemShape(ListGroupPosition.Top)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.AccessTime,
                            title = "Recent",
                            testTag = "bm_filter_recent",
                            isSelected = activeFilter == BookmarkFilter.RECENT,
                            onClick = { onFilterSelected(BookmarkFilter.RECENT) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            title = "Frequently clicked",
                            testTag = "bm_filter_frequent",
                            isSelected = activeFilter == BookmarkFilter.FREQUENTLY_CLICKED,
                            onClick = { onFilterSelected(BookmarkFilter.FREQUENTLY_CLICKED) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Share,
                            title = "Shared with you",
                            testTag = "bm_filter_shared",
                            isSelected = activeFilter == BookmarkFilter.SHARED_WITH_YOU,
                            onClick = { onFilterSelected(BookmarkFilter.SHARED_WITH_YOU) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Archive,
                            title = "Archived",
                            testTag = "bm_filter_archived",
                            isSelected = activeFilter == BookmarkFilter.ARCHIVED,
                            onClick = { onFilterSelected(BookmarkFilter.ARCHIVED) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.ContentCopy,
                            title = "Duplicated",
                            testTag = "bm_filter_duplicated",
                            isSelected = activeFilter == BookmarkFilter.DUPLICATED,
                            onClick = { onFilterSelected(BookmarkFilter.DUPLICATED) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    // «Untagged» — lo tiene la web y aquí faltaba, aunque toda la pila estaba
                    // hecha y el caso de uso llevaba tiempo escrito sin que lo llamara nadie.
                    item {
                        SidebarFilterItem(
                            icon = Icons.AutoMirrored.Filled.Label,
                            title = "Untagged",
                            testTag = "bm_filter_untagged",
                            isSelected = activeFilter == BookmarkFilter.UNTAGGED,
                            onClick = { onFilterSelected(BookmarkFilter.UNTAGGED) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.LinkOff,
                            title = "Broken links",
                            testTag = "bm_filter_broken",
                            isSelected = activeFilter == BookmarkFilter.BROKEN_LINKS,
                            onClick = { onFilterSelected(BookmarkFilter.BROKEN_LINKS) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Delete,
                            title = "Trash",
                            testTag = "bm_filter_trash",
                            isSelected = activeFilter == BookmarkFilter.TRASH,
                            onClick = { onFilterSelected(BookmarkFilter.TRASH) },
                            shape = connectedListItemShape(ListGroupPosition.Bottom)
                        )
                    }

                    // Folders section — always shown so the "No folder" (root) entry is
                    // reachable even for accounts that only have root bookmarks and no folders.
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                        if (isFolderSelectionMode) {
                            // Selection toolbar
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${selectedFolders.size} selected",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = onMoveSelectedFolders) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.DriveFileMove,
                                            contentDescription = "Move",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    IconButton(onClick = onDeleteSelectedFolders) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    IconButton(onClick = onClearFolderSelection) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Cancel",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        } else {
                            SectionLabel("Folders")
                        }
                    }

                    // "No folder" pseudo-folder: root-only bookmarks. Sits at the top of the
                    // Folders group and selects BookmarkFilter.ROOT.
                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.FolderOff,
                            title = "No folder",
                            testTag = "bm_filter_root",
                            isSelected = activeFilter == BookmarkFilter.ROOT,
                            onClick = { onFilterSelected(BookmarkFilter.ROOT) },
                            // Root-only bookmarks carry folder id -1 in the Bookmarks API, so the
                            // count for "No folder" is the -1 bucket of the folder counts.
                            count = folderCounts[-1],
                            shape = connectedListItemShape(
                                if (folders.isEmpty()) ListGroupPosition.Single else ListGroupPosition.Top
                            )
                        )
                    }

                    if (folders.isNotEmpty()) {
                        itemsIndexed(folders, key = { _, f -> "folder_${f.id}" }) { index, folder ->
                            // The "No folder" row above is the group's Top, so folders are
                            // Middle except the last one which closes the group (Bottom).
                            val position = when {
                                index == folders.lastIndex -> ListGroupPosition.Bottom
                                else -> ListGroupPosition.Middle
                            }
                            SidebarFolderTreeItem(
                                folder = folder,
                                isSelected = selectedFolder?.id == folder.id,
                                level = 0,
                                shape = connectedListItemShape(position),
                                onClick = {
                                    if (isFolderSelectionMode) onSelectFolder(folder)
                                    else onFolderSelected(folder)
                                },
                                onEdit = { onEditFolder(folder) },
                                onDelete = { onDeleteFolder(folder) },
                                onMove = { onMoveFolder(folder) },
                                onDetails = { onFolderDetails(folder) },
                                onSelect = { onSelectFolder(folder) },
                                onShare = { onShareFolder(folder) },
                                onChildSelected = { child ->
                                    if (isFolderSelectionMode) onSelectFolder(child)
                                    else onFolderSelected(child)
                                },
                                onChildEdit = onEditFolder,
                                onChildDelete = onDeleteFolder,
                                onChildMove = onMoveFolder,
                                onChildDetails = onFolderDetails,
                                onChildSelect = onSelectFolder,
                                onChildShare = onShareFolder,
                                selectedFolderId = selectedFolder?.id,
                                folderCounts = folderCounts,
                                selectedFolders = selectedFolders,
                                isFolderSelectionMode = isFolderSelectionMode,
                                currentUserId = currentUserId,
                                writableSharedFolders = writableSharedFolders
                            )
                        }
                    }

                    // Tags section
                    if (tags.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                            SectionLabel("Tags")
                        }

                        item {
                            var tagSearch by remember { mutableStateOf("") }

                            if (tags.size > 5) {
                                TextField(
                                    value = tagSearch,
                                    onValueChange = { tagSearch = it },
                                    placeholder = {
                                        Text(
                                            "Search tags...",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp),
                                    singleLine = true,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        )
                                    },
                                    trailingIcon = {
                                        if (tagSearch.isNotEmpty()) {
                                            IconButton(
                                                onClick = { tagSearch = "" }
                                            ) {
                                                Icon(
                                                    Icons.Default.Clear,
                                                    contentDescription = "Clear",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    },
                                    colors = TextFieldDefaults.colors(
                                        // AND-746: mismo cambio que en la barra de búsqueda del
                                        // panel de contenido — `surfaceContainer` para que se
                                        // despegue del fondo.
                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent
                                    ),
                                    shape = RoundedCornerShape(28.dp)
                                )
                            }

                            val filteredTags = if (tagSearch.isBlank()) tags
                                else tags.filter { it.contains(tagSearch, ignoreCase = true) }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                filteredTags.forEachIndexed { index, tag ->
                                    val position = when {
                                        filteredTags.size == 1 -> ListGroupPosition.Single
                                        index == 0 -> ListGroupPosition.Top
                                        index == filteredTags.lastIndex -> ListGroupPosition.Bottom
                                        else -> ListGroupPosition.Middle
                                    }
                                    SidebarTagItem(
                                        tag = tag,
                                        isSelected = selectedTags.contains(tag),
                                        count = tagCounts[tag],
                                        onClick = { onTagToggled(tag) },
                                        onRename = { onRenameTag(tag) },
                                        onDelete = { onDeleteTag(tag) },
                                        shape = connectedListItemShape(position)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }

            }
        }
    }
}

/**
 * Filter item following News QuickFilterItem pattern.
 * Uses Surface with shapes.medium and primaryContainer for selection.
 */
@Composable
private fun SidebarFilterItem(
    icon: ImageVector,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    count: Int? = null,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium,
    // Identificador estable para los tests. Va como parámetro y no puesto en cada llamada para que
    // no se pueda olvidar: si mañana se añade un filtro, el compilador obliga a nombrarlo.
    // El nombre NO se traduce, al revés que `title` — que es justo el problema de seleccionar por
    // texto visible.
    testTag: String
) {
    Surface(
        modifier = Modifier.testTag(testTag),
        onClick = onClick,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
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
                style = MaterialTheme.typography.bodyLarge,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )

            if (count != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    }
                ) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }
        }
    }
}

/**
 * Folder tree item following News folder pattern with expand/collapse.
 */
@Composable
private fun SidebarFolderTreeItem(
    folder: Folder,
    isSelected: Boolean,
    level: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    onDetails: () -> Unit = {},
    onSelect: () -> Unit = {},
    onShare: () -> Unit = {},
    onChildSelected: (Folder) -> Unit,
    onChildEdit: (Folder) -> Unit,
    onChildDelete: (Folder) -> Unit,
    onChildMove: (Folder) -> Unit,
    onChildDetails: (Folder) -> Unit = {},
    onChildSelect: (Folder) -> Unit = {},
    onChildShare: (Folder) -> Unit = {},
    selectedFolderId: Int?,
    folderCounts: Map<Int, Int> = emptyMap(),
    selectedFolders: Set<Int> = emptySet(),
    isFolderSelectionMode: Boolean = false,
    currentUserId: String? = null,
    writableSharedFolders: Set<Int> = emptySet(),
    /** El padre ya era gestionable: el permiso de una carpeta compartida baja a sus hijas. */
    inheritedWrite: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium
) {
    // Ser el dueño no es la única forma de poder tocarla: el servidor comparte cada carpeta con su
    // propio `canWrite`, y la web deja gestionar una carpeta compartida CON escritura. Antes se
    // comparaba sólo el nombre del dueño y esas carpetas salían muertas (sólo *Details*).
    val isOwnFolder = folder.userId == null || folder.userId == currentUserId
    val canManage = isOwnFolder || inheritedWrite || folder.id in writableSharedFolders
    // Saveable: con un `remember` a secas se pierde al desmontarse el panel lateral (p. ej. al entrar
    // en una carpeta en el móvil) y la carpeta vuelve cerrada. Va por posición, y la posición ya es
    // el id de la carpeta: el `key` de `itemsIndexed` arriba y `key(child.id)` en las hijas.
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val hasChildren = !folder.children.isNullOrEmpty()

    val isFolderSelected = selectedFolders.contains(folder.id)

    Surface(
        // AND-22: en modo selección, tocar la fila de una carpeta ajena no la marca.
        onClick = { if (!isFolderSelectionMode || canManage) onClick() },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bm_folder_row_${folder.id}")
            .padding(start = (level * 16).dp),
        color = when {
            isFolderSelected -> MaterialTheme.colorScheme.secondaryContainer
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isFolderSelectionMode) {
                // AND-22: una carpeta compartida CONTIGO no es tuya y el servidor rechaza borrarla
                // o moverla, así que no puede entrar en un lote. La casilla se deja visible pero
                // desactivada —quitarla descuadraría la lista— y el menú de la fila ya ocultaba
                // esas mismas acciones.
                Checkbox(
                    checked = isFolderSelected,
                    onCheckedChange = { onSelect() },
                    enabled = canManage,
                    // 40dp touch target (24dp era casi imposible de acertar con el dedo
                    // en device físico — reportado 2026-07-16); el icono se queda en 18dp.
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }

            // No leading chevron: it shifted expandable rows right, making them LOOK nested
            // (the expand control lives at the trailing edge instead — decisión final 2026-07-16).
            Icon(
                imageVector = if (expanded && hasChildren) Icons.Default.FolderOpen
                else Icons.Default.Folder,
                contentDescription = null,
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = folder.title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )

            // Trailing expand/collapse control — keeps every row's leading edge aligned.
            if (hasChildren) {
                IconButton(
                    onClick = { expanded = !expanded },
                    // 40dp touch target (24dp era casi imposible de acertar con el dedo
                    // en device físico — reportado 2026-07-16); el icono se queda en 18dp.
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("bm_folder_chevron_${folder.id}")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandMore
                        else Icons.Default.ChevronRight,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        modifier = Modifier.size(18.dp),
                        tint = if (isSelected)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            val count = folderCounts[folder.id]
            if (count != null && count > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    }
                ) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    // 40dp touch target (24dp era casi imposible de acertar con el dedo
                    // en device físico — reportado 2026-07-16); el icono se queda en 18dp.
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("bm_folder_menu_${folder.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        modifier = Modifier.size(18.dp),
                        tint = if (isSelected)
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        else
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }

                AppDropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    // Cuando faltan acciones hay que DECIR por qué. Antes desaparecían cinco
                    // entradas sin explicación y parecía que la app estuviera rota.
                    if (!canManage) {
                        AppDropdownMenuItem(
                            text = folder.userDisplayName?.let { "Shared by $it · read-only" }
                                ?: "Shared with you · read-only",
                            icon = Icons.Default.Lock,
                            accent = AppMenuAccent.Blue,
                            enabled = false,
                            onClick = {}
                        )
                        AppDropdownMenuDivider()
                    }
                    AppDropdownMenuItem(
                        text = "Details",
                        icon = Icons.Default.Info,
                        accent = AppMenuAccent.Blue,
                        onClick = {
                            showMenu = false
                            onDetails()
                        }
                    )
                    if (canManage) {
                        AppDropdownMenuItem(
                            text = "Select",
                            icon = Icons.Default.CheckBox,
                            accent = AppMenuAccent.Teal,
                            onClick = {
                                showMenu = false
                                onSelect()
                            }
                        )
                        AppDropdownMenuItem(
                            text = "Share",
                            icon = Icons.Default.Share,
                            accent = AppMenuAccent.Purple,
                            onClick = {
                                showMenu = false
                                onShare()
                            }
                        )
                        AppDropdownMenuDivider()
                        AppDropdownMenuItem(
                            text = "Rename",
                            icon = Icons.Default.Edit,
                            accent = AppMenuAccent.Green,
                            onClick = {
                                showMenu = false
                                onEdit()
                            }
                        )
                        AppDropdownMenuItem(
                            text = "Move",
                            icon = Icons.AutoMirrored.Filled.DriveFileMove,
                            accent = AppMenuAccent.Orange,
                            onClick = {
                                showMenu = false
                                onMove()
                            }
                        )
                        AppDropdownMenuDivider()
                        AppDropdownMenuItem(
                            text = "Delete",
                            icon = Icons.Default.Delete,
                            isDestructive = true,
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }

    // Render children when expanded
    AnimatedVisibility(visible = expanded && hasChildren) {
        Column(
            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            folder.children?.forEach { child ->
                key(child.id) {
                    SidebarFolderTreeItem(
                        folder = child,
                        isSelected = selectedFolderId == child.id,
                        level = level + 1,
                        onClick = {
                            if (isFolderSelectionMode) onChildSelect(child)
                            else onChildSelected(child)
                        },
                        onEdit = { onChildEdit(child) },
                        onDelete = { onChildDelete(child) },
                        onMove = { onChildMove(child) },
                        onDetails = { onChildDetails(child) },
                        onSelect = { onChildSelect(child) },
                        onShare = { onChildShare(child) },
                        onChildSelected = onChildSelected,
                        onChildEdit = onChildEdit,
                        onChildDelete = onChildDelete,
                        onChildMove = onChildMove,
                        onChildDetails = onChildDetails,
                        onChildSelect = onChildSelect,
                        onChildShare = onChildShare,
                        selectedFolderId = selectedFolderId,
                        folderCounts = folderCounts,
                        selectedFolders = selectedFolders,
                        isFolderSelectionMode = isFolderSelectionMode,
                        currentUserId = currentUserId,
                        writableSharedFolders = writableSharedFolders,
                        inheritedWrite = canManage
                    )
                }
            }
        }
    }
}

/**
 * Tag item following the same Surface pattern as filters and folders.
 */
@Composable
private fun SidebarTagItem(
    tag: String,
    isSelected: Boolean,
    count: Int? = null,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium
) {
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        modifier = Modifier.testTag("bm_tag_row_$tag"),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Label,
                contentDescription = null,
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = tag,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )

            if (count != null && count > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    }
                ) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    // 40dp touch target (24dp era casi imposible de acertar con el dedo
                    // en device físico — reportado 2026-07-16); el icono se queda en 18dp.
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("bm_tag_menu_$tag")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        modifier = Modifier.size(18.dp),
                        tint = if (isSelected)
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        else
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }

                AppDropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    AppDropdownMenuItem(
                        text = "Rename",
                        icon = Icons.Default.Edit,
                        accent = AppMenuAccent.Green,
                        onClick = {
                            showMenu = false
                            onRename()
                        }
                    )
                    AppDropdownMenuDivider()
                    AppDropdownMenuItem(
                        text = "Delete",
                        icon = Icons.Default.Delete,
                        isDestructive = true,
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

/**
 * AND-51: los dos platos del "+" de Bookmarks, compartidos por el botón de la barra (tablet) y el
 * FAB (teléfono). Ver la nota gemela en `NewsFeedsPaneContent`.
 */
@Composable
private fun ColumnScope.BookmarksAddMenuItems(
    onNewBookmark: () -> Unit,
    onNewFolder: () -> Unit,
) {
    AppDropdownMenuItem(
        text = "New bookmark",
        icon = Icons.Default.Bookmark,
        accent = AppMenuAccent.Blue,
        onClick = onNewBookmark
    )
    AppDropdownMenuItem(
        text = "New folder",
        icon = Icons.Outlined.CreateNewFolder,
        accent = AppMenuAccent.Orange,
        onClick = onNewFolder
    )
}
