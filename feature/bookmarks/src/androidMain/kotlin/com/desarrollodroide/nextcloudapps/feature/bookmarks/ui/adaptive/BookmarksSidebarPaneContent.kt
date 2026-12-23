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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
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
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Sidebar pane for the bookmarks adaptive layout. */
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
     * Pending message for the snackbar, or null.
     *
     * On phones this is the entry screen of Bookmarks: without its own `snackbarHost`, the ViewModel's notices
     * ("Couldn't sync", share errors) would only show after entering a list, too late to make sense. On tablets the
     * content pane shows them, so null arrives here.
     */
    snackbarMessage: String? = null,
    onSnackbarShown: () -> Unit = {},
    currentUserId: String? = null,
    /** Folders owned by others with write permission (shared roots). See `BookmarksUiState`. */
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
            snackbarMessage?.let { messageText ->
                snackbarHostState.showSnackbar(messageText)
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
                            text = stringResource(UiR.string.common_bookmarks),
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
                                    contentDescription = stringResource(UiR.string.common_back)
                                )
                            }
                        }
                    },
                    actions = {
                        // A FAB on phones; on tablets it would cover the ⋮ of a folder.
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
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(UiR.string.common_add)
                                    )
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
                        contentDescription = stringResource(UiR.string.common_add),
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
                // Focus sink: the tag search is a `TextField` inside the list. When coming back from a tag,
                // the `LazyColumn` restores its position with the field already visible, and the pane's
                // initial focus would go to it: the keyboard would pop up and the list would jump. Tapping the
                // field still focuses it normally.
                FocusSink()

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (backdropBlur.isSupported) topInset + 16.dp else 16.dp,
                        bottom = if (isExpanded) 16.dp else 88.dp // room for the FAB
                    ),
                    // Tight spacing so connected-group cards visually touch.
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Quick Access section
                    item {
                        SectionLabel(stringResource(UiR.string.common_quick_access))
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Bookmark,
                            title = stringResource(R.string.bookmarks_all_bookmarks),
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
                            title = stringResource(R.string.bookmarks_recent),
                            testTag = "bm_filter_recent",
                            isSelected = activeFilter == BookmarkFilter.RECENT,
                            onClick = { onFilterSelected(BookmarkFilter.RECENT) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            title = stringResource(R.string.bookmarks_frequently_clicked),
                            testTag = "bm_filter_frequent",
                            isSelected = activeFilter == BookmarkFilter.FREQUENTLY_CLICKED,
                            onClick = { onFilterSelected(BookmarkFilter.FREQUENTLY_CLICKED) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Share,
                            title = stringResource(R.string.bookmarks_shared_with_you),
                            testTag = "bm_filter_shared",
                            isSelected = activeFilter == BookmarkFilter.SHARED_WITH_YOU,
                            onClick = { onFilterSelected(BookmarkFilter.SHARED_WITH_YOU) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Archive,
                            title = stringResource(R.string.bookmarks_archived),
                            testTag = "bm_filter_archived",
                            isSelected = activeFilter == BookmarkFilter.ARCHIVED,
                            onClick = { onFilterSelected(BookmarkFilter.ARCHIVED) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.ContentCopy,
                            title = stringResource(R.string.bookmarks_duplicated),
                            testTag = "bm_filter_duplicated",
                            isSelected = activeFilter == BookmarkFilter.DUPLICATED,
                            onClick = { onFilterSelected(BookmarkFilter.DUPLICATED) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    // "Untagged": the web has it too.
                    item {
                        SidebarFilterItem(
                            icon = Icons.AutoMirrored.Filled.Label,
                            title = stringResource(R.string.bookmarks_untagged),
                            testTag = "bm_filter_untagged",
                            isSelected = activeFilter == BookmarkFilter.UNTAGGED,
                            onClick = { onFilterSelected(BookmarkFilter.UNTAGGED) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.LinkOff,
                            title = stringResource(R.string.bookmarks_broken_links),
                            testTag = "bm_filter_broken",
                            isSelected = activeFilter == BookmarkFilter.BROKEN_LINKS,
                            onClick = { onFilterSelected(BookmarkFilter.BROKEN_LINKS) },
                            shape = connectedListItemShape(ListGroupPosition.Middle)
                        )
                    }

                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Delete,
                            title = stringResource(R.string.bookmarks_trash),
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
                                        text = pluralStringResource(
                                            R.plurals.bookmarks_folders_selected_count,
                                            selectedFolders.size,
                                            selectedFolders.size
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = onMoveSelectedFolders) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.DriveFileMove,
                                            contentDescription = stringResource(UiR.string.common_move),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    IconButton(onClick = onDeleteSelectedFolders) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(UiR.string.common_delete),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    IconButton(onClick = onClearFolderSelection) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = stringResource(UiR.string.common_cancel),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        } else {
                            SectionLabel(stringResource(UiR.string.common_folders))
                        }
                    }

                    // "No folder" pseudo-folder: root-only bookmarks. Sits at the top of the
                    // Folders group and selects BookmarkFilter.ROOT.
                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.FolderOff,
                            title = stringResource(UiR.string.common_no_folder),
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
                            SectionLabel(stringResource(UiR.string.common_tags))
                        }

                        item {
                            var tagSearch by remember { mutableStateOf("") }

                            if (tags.size > 5) {
                                TextField(
                                    value = tagSearch,
                                    onValueChange = { tagSearch = it },
                                    placeholder = {
                                        Text(
                                            stringResource(R.string.bookmarks_search_tags),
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
                                                    contentDescription = stringResource(UiR.string.common_clear),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    },
                                    colors = TextFieldDefaults.colors(
                                        // `surfaceContainer` so that it stands out from the background.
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

/** A filter of the sidebar. The selected one is filled with `primaryContainer`. */
@Composable
private fun SidebarFilterItem(
    icon: ImageVector,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    count: Int? = null,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium,
    // Stable identifier for tests, not translated, unlike `title`. It is a parameter without a default so that
    // a new filter cannot forget it.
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

/** A folder of the tree, with expand/collapse. */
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
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium
) {
    // Ownership alone is not enough: the server shares each folder with its own `canWrite`, and the web lets you manage
    // a shared folder WITH write access.
    val isOwnFolder = folder.userId == null || folder.userId == currentUserId
    val canManage = isOwnFolder || folder.id in writableSharedFolders
    // Saveable: plain `remember` is lost when the side pane is unmounted (e.g. when entering a folder on a phone) and
    // the folder would come back collapsed. It is keyed by position, which here is the folder id: the `key` of
    // `itemsIndexed` and `key(child.id)` in the children.
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val hasChildren = !folder.children.isNullOrEmpty()

    val isFolderSelected = selectedFolders.contains(folder.id)

    Surface(
        // In selection mode, tapping the row of a folder owned by someone else does not select it.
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
                // The server rejects deleting or moving a read-only folder shared with you, so it cannot go in a batch.
                // The checkbox stays visible but disabled: removing it would misalign the list.
                Checkbox(
                    checked = isFolderSelected,
                    onCheckedChange = { onSelect() },
                    enabled = canManage,
                    // 40dp touch target: at 24dp it is hard to hit with a finger.
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }

            // No leading chevron: it would shift the expandable rows to the right and make them LOOK nested. The expand
            // control lives at the trailing edge.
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
                    // 40dp touch target: at 24dp it is hard to hit with a finger. The icon stays at 18dp.
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("bm_folder_chevron_${folder.id}")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandMore
                        else Icons.Default.ChevronRight,
                        contentDescription = stringResource(
                            if (expanded) UiR.string.common_collapse else UiR.string.common_expand
                        ),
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
                    // 40dp touch target: at 24dp it is hard to hit with a finger. The icon stays at 18dp.
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("bm_folder_menu_${folder.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(UiR.string.common_more_options),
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
                    // When actions are missing, say WHY: otherwise the app looks broken.
                    if (!canManage) {
                        AppDropdownMenuItem(
                            text = folder.userDisplayName?.let { stringResource(R.string.bookmarks_shared_by_read_only, it) }
                                ?: stringResource(R.string.bookmarks_shared_with_you_read_only),
                            icon = Icons.Default.Lock,
                            accent = AppMenuAccent.Blue,
                            enabled = false,
                            onClick = {}
                        )
                        AppDropdownMenuDivider()
                    }
                    AppDropdownMenuItem(
                        text = stringResource(UiR.string.common_details),
                        icon = Icons.Default.Info,
                        accent = AppMenuAccent.Blue,
                        onClick = {
                            showMenu = false
                            onDetails()
                        }
                    )
                    if (canManage) {
                        AppDropdownMenuItem(
                            text = stringResource(R.string.bookmarks_select),
                            icon = Icons.Default.CheckBox,
                            accent = AppMenuAccent.Teal,
                            onClick = {
                                showMenu = false
                                onSelect()
                            }
                        )
                        AppDropdownMenuItem(
                            text = stringResource(UiR.string.common_share),
                            icon = Icons.Default.Share,
                            accent = AppMenuAccent.Purple,
                            onClick = {
                                showMenu = false
                                onShare()
                            }
                        )
                        AppDropdownMenuDivider()
                        AppDropdownMenuItem(
                            text = stringResource(UiR.string.common_rename),
                            icon = Icons.Default.Edit,
                            accent = AppMenuAccent.Green,
                            onClick = {
                                showMenu = false
                                onEdit()
                            }
                        )
                        AppDropdownMenuItem(
                            text = stringResource(UiR.string.common_move),
                            icon = Icons.AutoMirrored.Filled.DriveFileMove,
                            accent = AppMenuAccent.Orange,
                            onClick = {
                                showMenu = false
                                onMove()
                            }
                        )
                        AppDropdownMenuDivider()
                        AppDropdownMenuItem(
                            text = stringResource(UiR.string.common_delete),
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
                        writableSharedFolders = writableSharedFolders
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
                    // 40dp touch target: at 24dp it is hard to hit with a finger. The icon stays at 18dp.
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("bm_tag_menu_$tag")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(UiR.string.common_more_options),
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
                        text = stringResource(UiR.string.common_rename),
                        icon = Icons.Default.Edit,
                        accent = AppMenuAccent.Green,
                        onClick = {
                            showMenu = false
                            onRename()
                        }
                    )
                    AppDropdownMenuDivider()
                    AppDropdownMenuItem(
                        text = stringResource(UiR.string.common_delete),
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

/** The two items of Bookmarks' "+" menu, shared by the bar button (tablet) and the FAB (phone). */
@Composable
private fun ColumnScope.BookmarksAddMenuItems(
    onNewBookmark: () -> Unit,
    onNewFolder: () -> Unit,
) {
    AppDropdownMenuItem(
        text = stringResource(R.string.bookmarks_new_bookmark),
        icon = Icons.Default.Bookmark,
        accent = AppMenuAccent.Blue,
        onClick = onNewBookmark
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_new_folder),
        icon = Icons.Outlined.CreateNewFolder,
        accent = AppMenuAccent.Orange,
        onClick = onNewFolder
    )
}
