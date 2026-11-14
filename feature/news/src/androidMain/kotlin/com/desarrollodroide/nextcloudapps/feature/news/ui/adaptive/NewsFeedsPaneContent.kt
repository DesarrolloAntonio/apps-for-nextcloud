package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import com.desarrollodroide.nextcloudapps.feature.ui.components.SyncIconButton
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsFeedsContent
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder

/**
 * Content for the feeds list pane in the adaptive layout.
 * Contains the TopAppBar, NewsFeedsContent (with search bar), and dialogs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsFeedsPaneContent(
    folders: List<NewsFolder>,
    /**
     * TODAS las carpetas de la cuenta, para los selectores de destino.
     *
     * QA-A4-10: los diálogos de añadir y mover feed usaban la lista **visible**, y con «Hide empty
     * folders» puesto una carpeta recién creada —vacía, por definición— no salía como destino: no
     * había forma de meter el primer feed en ella.
     */
    allFolders: List<NewsFolder> = folders,
    feeds: List<NewsFeed>,
    selectedFeed: NewsFeed?,
    selectedFolder: NewsFolder?,
    currentFilter: NewsFilter,
    totalUnreadCount: Int,
    totalStarredCount: Int,
    isLoading: Boolean,
    isRefreshing: Boolean,
    error: String? = null, // IOS-70
    expandedFolders: Set<Long>,
    isExpanded: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    searchResultCountByFeed: Map<Long, Int> = emptyMap(),
    searchResultTotalCount: Int = 0,
    searchResultUnreadCount: Int = 0,
    searchResultStarredCount: Int = 0,
    onFeedClick: (NewsFeed) -> Unit,
    onFolderClick: (NewsFolder) -> Unit,
    onUnreadClick: () -> Unit,
    onStarredClick: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFolderExpand: (Long) -> Unit,
    /** Ajuste «Expand folder by tapping» (QA-A4-07). */
    folderTapBehavior: FolderTapBehavior = FolderTapBehavior.ENTIRE_ROW,
    onBackClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCreateFeed: (String, Long?) -> Unit,
    onCreateFolder: (String) -> Unit,
    pendingSyncCount: Int = 0,
    onSyncClick: () -> Unit = {},
    /** AND-759: para que la rueda gire mientras sincroniza. */
    isSyncing: Boolean = false,
    onRenameFolder: (Long, String) -> Unit = { _, _ -> },
    onDeleteFolder: (Long) -> Unit = { _ -> },
    onRenameFeed: (Long, String) -> Unit = { _, _ -> },
    onMoveFeed: (Long, Long?) -> Unit = { _, _ -> },
    onDeleteFeed: (Long) -> Unit = { _ -> },
    initialSyncProgress: Int? = null,
    showRefreshIndicator: Boolean = true,
    feedsListState: LazyListState = rememberLazyListState()
) {
    var showAddMenu by remember { mutableStateOf(false) } // sólo para el botón de la barra (tablet)
    var showAddFeedDialog by remember { mutableStateOf(false) }
    var showAddFolderDialog by remember { mutableStateOf(false) }
    var folderToRename by remember { mutableStateOf<NewsFolder?>(null) }
    var folderToDelete by remember { mutableStateOf<NewsFolder?>(null) }
    var feedToRename by remember { mutableStateOf<NewsFeed?>(null) }
    var feedToMove by remember { mutableStateOf<NewsFeed?>(null) }
    var feedToDelete by remember { mutableStateOf<NewsFeed?>(null) }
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
                TopAppBar(
                    title = {
                        Text(
                            text = "News",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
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
                    },
                    actions = {
                        // Offline-first: pending read/star changes — tap to push now. On the home
                        // (feeds) top bar, matching iOS' NewsFeedsView toolbar.
                        // En tablet este botón vive en el panel de la DERECHA (la lista de
                        // artículos) y aquí sobra: los dos paneles se ven a la vez y saldría dos
                        // veces el mismo botón con el mismo globo. En teléfono cada pantalla va
                        // por su cuenta, así que sale en las dos. El panel derecho siempre está
                        // poblado en tablet (auto-selección del primer feed sin leer, o el filtro
                        // Unread), así que esconderlo aquí no deja al usuario sin botón.
                        //
                        // `|| isSyncing`: si no, el botón se esfuma a mitad del giro cuando el
                        // contador llega a 0 (mismo criterio que iOS).
                        if (!isExpanded && (pendingSyncCount > 0 || isSyncing)) {
                            SyncIconButton(
                                isSyncing = isSyncing,
                                onClick = onSyncClick,
                                icon = Icons.Outlined.Sync,
                                contentDescription = "Sync pending changes",
                                count = pendingSyncCount
                            )
                        }

                        // AND-51: FAB en teléfono; en tablet el FAB caería dentro del panel de feeds
                        // y tapa filas (visto: cubría "Jake Wharton"), así que ahí vuelve a la barra.
                        if (isExpanded) {
                            Box {
                                FilledIconButton(
                                    onClick = { showAddMenu = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(imageVector = Icons.Outlined.Add, contentDescription = "Add")
                                }
                                AppDropdownMenu(
                                    expanded = showAddMenu,
                                    onDismissRequest = { showAddMenu = false }
                                ) {
                                    NewsAddMenuItems(
                                        onNewFeed = { showAddMenu = false; showAddFeedDialog = true },
                                        onNewFolder = { showAddMenu = false; showAddFolderDialog = true }
                                    )
                                }
                            }
                        }

                        // Settings — last
                        FilledIconButton(
                            onClick = onSettingsClick,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings"
                            )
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
                    AppCreateFab(contentDescription = "Add") { expanded, dismiss ->
                        AppDropdownMenu(expanded = expanded, onDismissRequest = dismiss) {
                            NewsAddMenuItems(
                                onNewFeed = { dismiss(); showAddFeedDialog = true },
                                onNewFolder = { dismiss(); showAddFolderDialog = true }
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (backdropBlur.isSupported) 0.dp else topInset)
                    .backdropBlurSource(backdropBlur)
            ) {
                NewsFeedsContent(
                    isSyncing = isSyncing,
                    // AND-51: hueco para el FAB, o tapa la última carpeta.
                    bottomPadding = PaddingValues(bottom = 88.dp),
                    error = error,
                    folders = folders,
                    feeds = feeds,
                    selectedFeed = selectedFeed,
                    selectedFolder = selectedFolder,
                    currentFilter = currentFilter,
                    totalUnreadCount = totalUnreadCount,
                    totalStarredCount = totalStarredCount,
                    isLoading = isLoading,
                    isRefreshing = isRefreshing,
                    expandedFolders = expandedFolders,
                    searchQuery = searchQuery,
                    onSearchQueryChange = onSearchQueryChange,
                    searchResultCountByFeed = searchResultCountByFeed,
                    searchResultTotalCount = searchResultTotalCount,
                    searchResultUnreadCount = searchResultUnreadCount,
                    searchResultStarredCount = searchResultStarredCount,
                    onFeedClick = onFeedClick,
                    onFolderClick = onFolderClick,
                    onUnreadClick = onUnreadClick,
                    onStarredClick = onStarredClick,
                    onRefresh = onRefresh,
                    onToggleFolderExpand = onToggleFolderExpand,
                    folderTapBehavior = folderTapBehavior,
                    onFolderRename = { folder -> folderToRename = folder },
                    onFolderDelete = { folder -> folderToDelete = folder },
                    onFeedRename = { feed -> feedToRename = feed },
                    onFeedMove = { feed -> feedToMove = feed },
                    onFeedDelete = { feed -> feedToDelete = feed },
                    modifier = Modifier.fillMaxSize(),
                    initialSyncProgress = initialSyncProgress,
                    showRefreshIndicator = showRefreshIndicator,
                    feedsListState = feedsListState,
                    topPadding = if (backdropBlur.isSupported) {
                        PaddingValues(top = topInset)
                    } else {
                        PaddingValues(0.dp)
                    }
                )
            }
        }
    }

    // Add feed dialog
    if (showAddFeedDialog) {
        AddFeedDialog(
            folders = allFolders,
            onDismiss = { showAddFeedDialog = false },
            onConfirm = { url, folderId ->
                onCreateFeed(url, folderId)
                showAddFeedDialog = false
            }
        )
    }

    // Add folder dialog
    if (showAddFolderDialog) {
        AddFolderDialog(
            onDismiss = { showAddFolderDialog = false },
            onConfirm = { name ->
                onCreateFolder(name)
                showAddFolderDialog = false
            }
        )
    }

    // Rename folder dialog
    folderToRename?.let { folder ->
        RenameFolderDialog(
            initialName = folder.name,
            onDismiss = { folderToRename = null },
            onConfirm = { newName ->
                onRenameFolder(folder.id, newName)
                folderToRename = null
            }
        )
    }

    // Delete folder confirmation dialog
    folderToDelete?.let { folder ->
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            title = { Text("Delete folder?") },
            text = {
                Text("\"${folder.name}\" and its feeds' subscriptions will be removed. The articles already downloaded stay until the next sync.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFolder(folder.id)
                        folderToDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Renombrar feed. El título es del cliente: el servidor guarda el que le pongas y no vuelve a
    // pisarlo con el del RSS.
    feedToRename?.let { feed ->
        RenameFeedDialog(
            initialTitle = feed.title,
            onDismiss = { feedToRename = null },
            onConfirm = { newTitle ->
                onRenameFeed(feed.id, newTitle)
                feedToRename = null
            }
        )
    }

    // Mover feed a otra carpeta (o sacarlo a la raíz).
    feedToMove?.let { feed ->
        MoveFeedDialog(
            feed = feed,
            folders = allFolders,
            onDismiss = { feedToMove = null },
            onConfirm = { folderId ->
                onMoveFeed(feed.id, folderId)
                feedToMove = null
            }
        )
    }

    // Darse de baja de un feed.
    feedToDelete?.let { feed ->
        AlertDialog(
            onDismissRequest = { feedToDelete = null },
            title = { Text("Unsubscribe?") },
            text = {
                Text(
                    "\"${feed.title}\" and its articles will be removed from the server. " +
                        "You can subscribe again with the same URL."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFeed(feed.id)
                        feedToDelete = null
                    }
                ) {
                    Text("Unsubscribe", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { feedToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun RenameFeedDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename feed") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Feed name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title.trim()) },
                enabled = title.isNotBlank() && title.trim() != initialTitle
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun MoveFeedDialog(
    feed: NewsFeed,
    folders: List<NewsFolder>,
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit
) {
    // `folderId == 0L` es la raíz en la API de News; se enseña como «No folder».
    val actual = feed.folderId?.takeIf { it != 0L }
    var selected by remember { mutableStateOf(actual) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move feed") },
        text = {
            Column {
                Text(
                    text = feed.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(12.dp))
                // Sin carpetas la única opción sería la que ya tiene, así que se dice y ya.
                if (folders.isEmpty()) {
                    Text("You don't have any folders yet. Create one first.")
                } else {
                    Column(modifier = Modifier.selectableGroup()) {
                        MoveFeedOption(
                            label = "No folder",
                            selected = selected == null,
                            onClick = { selected = null }
                        )
                        folders.forEach { folder ->
                            MoveFeedOption(
                                label = folder.name,
                                selected = selected == folder.id,
                                onClick = { selected = folder.id }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selected) },
                enabled = folders.isNotEmpty() && selected != actual
            ) {
                Text("Move")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun MoveFeedOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AddFeedDialog(
    folders: List<NewsFolder>,
    onDismiss: () -> Unit,
    onConfirm: (String, Long?) -> Unit
) {
    var feedUrl by remember { mutableStateOf("") }
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var showFolderDropdown by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Feed") },
        text = {
            Column {
                OutlinedTextField(
                    value = feedUrl,
                    onValueChange = { feedUrl = it },
                    label = { Text("Feed URL") },
                    placeholder = { Text("https://example.com/feed.xml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (folders.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Box {
                        OutlinedTextField(
                            value = folders.find { it.id == selectedFolderId }?.name ?: "No folder",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Folder (optional)") },
                            trailingIcon = {
                                IconButton(onClick = { showFolderDropdown = true }) {
                                    Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        DropdownMenu(
                            expanded = showFolderDropdown,
                            onDismissRequest = { showFolderDropdown = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("No folder") },
                                onClick = {
                                    selectedFolderId = null
                                    showFolderDropdown = false
                                }
                            )
                            folders.forEach { folder ->
                                DropdownMenuItem(
                                    text = { Text(folder.name) },
                                    onClick = {
                                        selectedFolderId = folder.id
                                        showFolderDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(feedUrl, selectedFolderId) },
                enabled = feedUrl.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun AddFolderDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var folderName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Folder") },
        text = {
            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text("Folder Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(folderName) },
                enabled = folderName.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun RenameFolderDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var folderName by remember { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename folder") },
        text = {
            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text("Folder name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(folderName.trim()) },
                enabled = folderName.isNotBlank() && folderName.trim() != initialName
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * AND-51: los dos platos del "+" de News. Viven aquí sueltos porque los usan dos anfitriones
 * distintos —el botón de la barra en tablet y el FAB en teléfono— y duplicarlos era pedir que se
 * fueran separando con el tiempo.
 */
@Composable
private fun ColumnScope.NewsAddMenuItems(
    onNewFeed: () -> Unit,
    onNewFolder: () -> Unit,
) {
    AppDropdownMenuItem(
        text = "New feed",
        icon = Icons.Outlined.RssFeed,
        accent = AppMenuAccent.Orange,
        onClick = onNewFeed
    )
    AppDropdownMenuItem(
        text = "New folder",
        icon = Icons.Outlined.CreateNewFolder,
        accent = AppMenuAccent.Blue,
        onClick = onNewFolder
    )
}
