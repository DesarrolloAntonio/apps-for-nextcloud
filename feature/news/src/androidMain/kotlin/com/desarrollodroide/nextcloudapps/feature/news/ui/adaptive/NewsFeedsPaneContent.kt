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
import androidx.compose.ui.res.stringResource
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
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Content for the feeds list pane in the adaptive layout.
 * Contains the TopAppBar, NewsFeedsContent (with search bar), and dialogs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsFeedsPaneContent(
    folders: List<NewsFolder>,
    /**
     * ALL the account's folders, for the destination pickers. With "Hide empty folders" on, [folders] lacks a newly
     * created one, and there would be no way to put the first feed in it.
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
    error: UiText? = null,
    onDismissError: () -> Unit = {},
    expandedFolders: Set<Long>,
    isExpanded: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    searchResultCountByFeed: Map<Long, Int> = emptyMap(),
    searchResultUnreadCount: Int = 0,
    searchResultStarredCount: Int = 0,
    onFeedClick: (NewsFeed) -> Unit,
    onFolderClick: (NewsFolder) -> Unit,
    onUnreadClick: () -> Unit,
    onStarredClick: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFolderExpand: (Long) -> Unit,
    /** The "Expand folder by tapping" setting. */
    folderTapBehavior: FolderTapBehavior = FolderTapBehavior.ENTIRE_ROW,
    onBackClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCreateFeed: (String, Long?) -> Unit,
    onCreateFolder: (String) -> Unit,
    pendingSyncCount: Int = 0,
    onSyncClick: () -> Unit = {},
    /** So the wheel spins while syncing. */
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
    var showAddMenu by remember { mutableStateOf(false) } // only for the top bar button (tablet)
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
                            text = stringResource(UiR.string.common_news),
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
                                contentDescription = stringResource(UiR.string.common_back)
                            )
                        }
                    },
                    actions = {
                        // Offline-first: pending read/star changes — tap to push now. On tablet the right pane, which
                        // is always populated, has this same button, so here it would show twice.
                        //
                        // `|| isSyncing`: otherwise the button vanishes halfway through the
                        // spin when the counter reaches 0.
                        if (!isExpanded && (pendingSyncCount > 0 || isSyncing)) {
                            SyncIconButton(
                                isSyncing = isSyncing,
                                onClick = onSyncClick,
                                icon = Icons.Outlined.Sync,
                                contentDescription = stringResource(UiR.string.common_sync_pending_changes),
                                count = pendingSyncCount
                            )
                        }

                        // A FAB on phone; on tablet it would sit inside the feeds pane and cover rows.
                        if (isExpanded) {
                            Box {
                                FilledIconButton(
                                    onClick = { showAddMenu = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = stringResource(UiR.string.common_add)
                                    )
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
                                contentDescription = stringResource(UiR.string.common_settings)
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
                    AppCreateFab(contentDescription = stringResource(UiR.string.common_add)) { expanded, dismiss ->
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
                    // Room for the FAB, or it covers the last folder.
                    bottomPadding = PaddingValues(bottom = 88.dp),
                    error = error,
                    onDismissError = onDismissError,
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
            title = { Text(stringResource(R.string.news_delete_folder)) },
            text = {
                Text(stringResource(R.string.news_will_be_removed_its_feeds_are_kept_outside, folder.name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFolder(folder.id)
                        folderToDelete = null
                    }
                ) {
                    Text(stringResource(UiR.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) {
                    Text(stringResource(UiR.string.common_cancel))
                }
            }
        )
    }

    // Rename feed. The title belongs to the client: the server keeps whatever is set and does not
    // overwrite it with the RSS one.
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

    // Move feed to another folder (or take it out to the root).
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

    // Unsubscribe from a feed.
    feedToDelete?.let { feed ->
        AlertDialog(
            onDismissRequest = { feedToDelete = null },
            title = { Text(stringResource(R.string.news_unsubscribe_question)) },
            text = {
                Text(
                    stringResource(R.string.news_and_its_articles_will_be_removed_from_the, feed.title)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFeed(feed.id)
                        feedToDelete = null
                    }
                ) {
                    Text(stringResource(R.string.news_unsubscribe), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { feedToDelete = null }) {
                    Text(stringResource(UiR.string.common_cancel))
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
        title = { Text(stringResource(R.string.news_rename_feed)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.news_feed_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title.trim()) },
                enabled = title.isNotBlank() && title.trim() != initialTitle
            ) {
                Text(stringResource(UiR.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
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
    // `folderId == 0L` is the root in the News API; it is shown as "No folder".
    val currentFolderId = feed.folderId?.takeIf { it != 0L }
    var selected by remember { mutableStateOf(currentFolderId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.news_move_feed)) },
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
                // With no folders the only option would be the one it already has, so just say so.
                if (folders.isEmpty()) {
                    Text(stringResource(R.string.news_you_dont_have_any_folders_yet_create_one))
                } else {
                    Column(modifier = Modifier.selectableGroup()) {
                        MoveFeedOption(
                            label = stringResource(UiR.string.common_no_folder),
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
                enabled = folders.isNotEmpty() && selected != currentFolderId
            ) {
                Text(stringResource(UiR.string.common_move))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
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
        title = { Text(stringResource(R.string.news_add_feed)) },
        text = {
            Column {
                OutlinedTextField(
                    value = feedUrl,
                    onValueChange = { feedUrl = it },
                    label = { Text(stringResource(R.string.news_feed_url)) },
                    placeholder = { Text("https://example.com/feed.xml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (folders.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Box {
                        OutlinedTextField(
                            value = folders.find { it.id == selectedFolderId }?.name ?: stringResource(UiR.string.common_no_folder),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.news_folder_optional)) },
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
                                text = { Text(stringResource(UiR.string.common_no_folder)) },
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
                Text(stringResource(UiR.string.common_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(UiR.string.common_cancel))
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
        title = { Text(stringResource(R.string.news_add_folder)) },
        text = {
            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text(stringResource(R.string.news_folder_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(folderName) },
                enabled = folderName.isNotBlank()
            ) {
                Text(stringResource(UiR.string.common_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(UiR.string.common_cancel))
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
        title = { Text(stringResource(R.string.news_rename_folder)) },
        text = {
            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text(stringResource(UiR.string.common_folder_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(folderName.trim()) },
                enabled = folderName.isNotBlank() && folderName.trim() != initialName
            ) {
                Text(stringResource(UiR.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}

/** The two entries of News' "+" menu, shared by the top bar button (tablet) and the FAB (phone). */
@Composable
private fun ColumnScope.NewsAddMenuItems(
    onNewFeed: () -> Unit,
    onNewFolder: () -> Unit,
) {
    AppDropdownMenuItem(
        text = stringResource(R.string.news_new_feed),
        icon = Icons.Outlined.RssFeed,
        accent = AppMenuAccent.Orange,
        onClick = onNewFeed
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_new_folder),
        icon = Icons.Outlined.CreateNewFolder,
        accent = AppMenuAccent.Blue,
        onClick = onNewFolder
    )
}
