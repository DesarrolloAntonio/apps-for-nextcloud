package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import android.content.ClipData
import android.content.Intent
import android.os.Parcel
import android.os.Parcelable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Represents the content shown in the detail pane.
 * Must be Parcelable to work with NavigableListDetailPaneScaffold's state saving.
 */
sealed class BookmarksDetailPaneContent : Parcelable {

    data class BookmarksList(
        val folderId: Int? = null,
        val filter: String = "ALL"
    ) : BookmarksDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(0) // Type indicator
            parcel.writeInt(folderId ?: -1)
            parcel.writeString(filter)
        }

        override fun describeContents(): Int = 0
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<BookmarksDetailPaneContent> =
            object : Parcelable.Creator<BookmarksDetailPaneContent> {
                override fun createFromParcel(parcel: Parcel): BookmarksDetailPaneContent {
                    return when (parcel.readInt()) {
                        0 -> {
                            val folderId = parcel.readInt().let { if (it == -1) null else it }
                            val filter = parcel.readString() ?: "ALL"
                            BookmarksList(folderId, filter)
                        }
                        else -> throw IllegalArgumentException("Unknown BookmarksDetailPaneContent type")
                    }
                }

                override fun newArray(size: Int): Array<BookmarksDetailPaneContent?> = arrayOfNulls(size)
            }
    }
}

/**
 * Adaptive screen for Bookmarks: a list-detail layout on tablets, one pane at a time on phones.
 *
 * - Left pane: sidebar with filters, folders, and tags
 * - Right pane: bookmarks list/grid with search and tag chips
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun BookmarksAdaptiveScreen(
    viewModel: BookmarksViewModel,
    onBookmarkClick: (Bookmark) -> Unit,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current

    val windowAdaptiveInfo = currentWindowAdaptiveInfo()

    val navigator = rememberListDetailPaneScaffoldNavigator<BookmarksDetailPaneContent>(
        scaffoldDirective = calculatePaneScaffoldDirective(windowAdaptiveInfo)
    )
    val scope = rememberCoroutineScope()

    // EXPANDED (840dp): only tablet landscape / desktop use dual pane; tablet portrait (~800dp) stays single-pane
    // instead of auto-jumping to detail.
    val isExpanded = windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
    )

    // No refresh on entry: the ViewModel's init already runs the full load once. A `LaunchedEffect(Unit)` here would
    // start a second identical one and double every request.

    // Auto-navigate to detail pane on tablets when data is loaded
    LaunchedEffect(isExpanded, uiState.isLoading) {
        if (isExpanded && navigator.currentDestination?.contentKey == null && !uiState.isLoading) {
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Detail,
                BookmarksDetailPaneContent.BookmarksList()
            )
        }
    }

    // Dialog state, shared between panes.
    //
    // `rememberSaveable`, because rotating recreates the Activity and an open dialog would vanish. The dialogs that
    // carry a `Bookmark` or a tag save its identifier, which is what fits in a Bundle.
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    // The four below save the id, and the `Bookmark` is looked up in the ViewModel's list, which survives rotation.
    var editingBookmarkId by rememberSaveable { mutableStateOf<Int?>(null) }
    var bookmarkToDeleteId by rememberSaveable { mutableStateOf<Int?>(null) }
    var bookmarkToPermanentlyDeleteId by rememberSaveable { mutableStateOf<Int?>(null) }
    var bookmarkToMoveId by rememberSaveable { mutableStateOf<Int?>(null) }
    val findById: (Int?) -> Bookmark? = { id ->
        id?.let { searched ->
            uiState.bookmarks.find { it.id == searched } ?: uiState.selectedBookmark?.takeIf { it.id == searched }
        }
    }
    val editingBookmark = findById(editingBookmarkId)
    val bookmarkToDelete = findById(bookmarkToDeleteId)
    val bookmarkToPermanentlyDelete = findById(bookmarkToPermanentlyDeleteId)
    val bookmarkToMove = findById(bookmarkToMoveId)
    var showBulkTagDialog by rememberSaveable { mutableStateOf(false) }
    var showBulkMoveDialog by rememberSaveable { mutableStateOf(false) }
    var showBulkDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var tagToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    var showBulkFolderMoveDialog by rememberSaveable { mutableStateOf(false) }
    var showBulkFolderDeleteConfirm by rememberSaveable { mutableStateOf(false) }

    val backToSidebar: () -> Unit = {
        // So that the filter and the folder are cleared at the same time.
        viewModel.navigateToRoot()
        scope.launch { navigator.navigateBack() }
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopLatest,
        listPane = {
            AnimatedPane {
                BookmarksSidebarPaneContent(
                    folders = uiState.folders,
                    tags = uiState.tags,
                    selectedFolder = uiState.selectedFolder,
                    activeFilter = uiState.activeFilter,
                    selectedTags = uiState.selectedTags,
                    isExpanded = isExpanded,
                    tagCounts = uiState.tagCounts,
                    folderCounts = uiState.folderCounts,
                    totalBookmarkCount = uiState.totalBookmarkCount,
                    onFolderSelected = { folder ->
                        // From the sidebar this is a jump, not a descent.
                        viewModel.jumpToFolder(folder)
                        // Only navigate if not already showing the detail pane — avoids
                        // adding a new backstack entry every time the user taps a folder.
                        if (navigator.currentDestination?.contentKey == null) {
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    BookmarksDetailPaneContent.BookmarksList(
                                        folderId = folder.id,
                                        filter = "ALL"
                                    )
                                )
                            }
                        }
                    },
                    onFilterSelected = { filter ->
                        viewModel.selectFilter(filter)
                        if (navigator.currentDestination?.contentKey == null) {
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    BookmarksDetailPaneContent.BookmarksList(
                                        filter = filter.name
                                    )
                                )
                            }
                        }
                    },
                    onTagToggled = { tag ->
                        // A sidebar row enters ONE tag, so it replaces the selection. `toggleTag` would pile them up;
                        // it is for the chips inside the list, which are multi-select.
                        viewModel.selectTag(tag)
                        if (navigator.currentDestination?.contentKey == null) {
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    BookmarksDetailPaneContent.BookmarksList(
                                        filter = "ALL"
                                    )
                                )
                            }
                        }
                    },
                    onNavigateToRoot = {
                        viewModel.navigateToRoot()
                        if (navigator.currentDestination?.contentKey == null) {
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    BookmarksDetailPaneContent.BookmarksList()
                                )
                            }
                        }
                    },
                    onAddBookmark = { showCreateDialog = true },
                    onCreateFolder = { viewModel.showCreateFolderDialog() },
                    onEditFolder = { viewModel.showEditFolder(it) },
                    onDeleteFolder = { viewModel.showDeleteFolder(it) },
                    onMoveFolder = { viewModel.showMoveFolderPicker(it) },
                    onFolderDetails = { viewModel.showFolderDetails(it) },
                    onSelectFolder = { viewModel.toggleFolderSelection(it.id) },
                    onShareFolder = { viewModel.showShareFolder(it) },
                    selectedFolders = uiState.selectedFolders,
                    isFolderSelectionMode = uiState.isFolderSelectionMode,
                    currentUserId = uiState.currentUserId,
                    writableSharedFolders = uiState.writableSharedFolders,
                    // On tablets the content pane draws the notice, since it is visible at the same time.
                    snackbarMessage = if (isExpanded) null else uiState.snackbarMessage?.asString(),
                    onSnackbarShown = { viewModel.clearSnackbar() },
                    onClearFolderSelection = { viewModel.clearFolderSelection() },
                    onDeleteSelectedFolders = { showBulkFolderDeleteConfirm = true },
                    onMoveSelectedFolders = { showBulkFolderMoveDialog = true },
                    onRenameTag = { viewModel.showEditTag(it) },
                    onDeleteTag = { tagToDelete = it },
                    onBackClick = onBackClick,
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = { viewModel.refreshBookmarks() }
                )
            }
        },
        detailPane = {
            AnimatedPane {
                when (navigator.currentDestination?.contentKey) {
                    is BookmarksDetailPaneContent.BookmarksList -> {
                        BookmarksListPaneContent(
                            bookmarks = uiState.bookmarks,
                            pendingBookmarkIds = uiState.pendingBookmarkIds,
                            currentFolderChildren = uiState.currentFolderChildren,
                            tags = uiState.tags,
                            selectedFolder = uiState.selectedFolder,
                            selectedTags = uiState.selectedTags,
                            folderStack = uiState.folderStack,
                            activeFilter = uiState.activeFilter,
                            searchQuery = uiState.searchQuery,
                            sortBy = uiState.sortBy,
                            viewMode = uiState.viewMode,
                            isLoading = uiState.isLoading,
                            isRefreshing = uiState.isRefreshing,
                            error = uiState.error?.asString(),
                            pendingSyncCount = uiState.pendingSyncCount,
                            isBulkMode = uiState.isBulkMode,
                            selectedBookmarks = uiState.selectedBookmarks,
                            onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                            onSortByChange = { viewModel.changeSortBy(it) },
                            onViewModeChange = { viewModel.changeViewMode(it) },
                            onBookmarkClick = { bookmark ->
                                if (uiState.isBulkMode) {
                                    viewModel.toggleBookmarkSelection(bookmark.id)
                                } else {
                                    viewModel.clickBookmark(bookmark)
                                    onBookmarkClick(bookmark)
                                }
                            },
                            onBookmarkLongClick = { viewModel.toggleBookmarkSelection(it) },
                            onFolderClick = { viewModel.navigateToFolder(it) },
                            onNavigateUp = { viewModel.navigateUp() },
                            onRefresh = { viewModel.refreshBookmarks() },
                            onCreateBookmark = { showCreateDialog = true },
                            onTagToggled = { viewModel.toggleTag(it) },
                            onSelectAll = { viewModel.selectAllBookmarks() },
                            onClearSelection = { viewModel.clearSelection() },
                            onBulkDelete = { showBulkDeleteConfirm = true },
                            onBulkMove = { showBulkMoveDialog = true },
                            onBulkTag = { showBulkTagDialog = true },
                            onBackClick = backToSidebar.takeIf { !isExpanded },
                            // With the two panes on screen there is no sidebar to go back to.
                            onSystemBack = if (isExpanded) onBackClick else backToSidebar,
                            onActionClick = { action ->
                                handleAction(
                                    action = action,
                                    viewModel = viewModel,
                                    clipboard = clipboard,
                                    scope = scope,
                                    context = context,
                                    onEdit = { editingBookmarkId = it.id },
                                    onDelete = { bookmarkToDeleteId = it.id },
                                    onMove = { bookmarkToMoveId = it.id },
                                    onOpenUrl = onBookmarkClick,
                                    onShowDetail = { viewModel.selectBookmark(it) },
                                    onDeletePermanently = { bookmarkToPermanentlyDeleteId = it.id }
                                )
                            },
                            onRestoreFolder = { viewModel.restoreTrashedFolder(it) },
                            onEmptyTrash = { viewModel.emptyTrash() },
                            snackbarMessage = uiState.snackbarMessage?.asString(),
                            onSnackbarShown = { viewModel.clearSnackbar() },
                            scrollToTopEvent = uiState.scrollToTopEvent
                        )
                    }
                    null -> {
                        if (isExpanded) {
                            EmptyBookmarksDetailPane()
                        }
                    }
                }
            }
        }
    )

    // region Dialogs
    BookmarksDialogs(
        uiState = uiState,
        viewModel = viewModel,
        showCreateDialog = showCreateDialog,
        onDismissCreate = { showCreateDialog = false },
        editingBookmark = editingBookmark,
        onDismissEdit = { editingBookmarkId = null },
        bookmarkToDelete = bookmarkToDelete,
        onDismissDelete = { bookmarkToDeleteId = null },
        bookmarkToMove = bookmarkToMove,
        onDismissMove = { bookmarkToMoveId = null },
        tagToDelete = tagToDelete,
        onDismissTagDelete = { tagToDelete = null },
        showBulkDeleteConfirm = showBulkDeleteConfirm,
        onDismissBulkDelete = { showBulkDeleteConfirm = false },
        showBulkMoveDialog = showBulkMoveDialog,
        onDismissBulkMove = { showBulkMoveDialog = false },
        showBulkTagDialog = showBulkTagDialog,
        onDismissBulkTag = { showBulkTagDialog = false },
        showBulkFolderMoveDialog = showBulkFolderMoveDialog,
        onDismissBulkFolderMove = { showBulkFolderMoveDialog = false },
        onRequestDelete = { bookmarkToDeleteId = it.id },
        showBulkFolderDeleteConfirm = showBulkFolderDeleteConfirm,
        onDismissBulkFolderDelete = { showBulkFolderDeleteConfirm = false },
        onBookmarkClick = onBookmarkClick
    )

    // Permanent-delete confirmation (irreversible).
    bookmarkToPermanentlyDelete?.let { bm ->
        AlertDialog(
            onDismissRequest = { bookmarkToPermanentlyDeleteId = null },
            icon = {
                Icon(
                    Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(stringResource(R.string.bookmarks_delete_permanently_question)) },
            text = {
                Text(
                    stringResource(
                        R.string.bookmarks_will_be_permanently_deleted_this_action,
                        bm.title.ifBlank { bm.url }
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.permanentlyDeleteBookmark(bm)
                        bookmarkToPermanentlyDeleteId = null
                    }
                ) {
                    Text(stringResource(UiR.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { bookmarkToPermanentlyDeleteId = null }) {
                    Text(stringResource(UiR.string.common_cancel))
                }
            }
        )
    }
    // endregion
}

private fun handleAction(
    action: BookmarkAction,
    viewModel: BookmarksViewModel,
    clipboard: Clipboard,
    scope: CoroutineScope,
    context: android.content.Context,
    onEdit: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    onMove: (Bookmark) -> Unit,
    onOpenUrl: (Bookmark) -> Unit,
    onShowDetail: (Bookmark) -> Unit,
    onDeletePermanently: (Bookmark) -> Unit
) {
    when (action) {
        is BookmarkAction.Edit -> onEdit(action.bookmark)
        is BookmarkAction.Delete -> onDelete(action.bookmark)
        is BookmarkAction.CopyUrl -> {
            val clip = ClipData.newPlainText("plain text", action.bookmark.url)
            scope.launch { clipboard.setClipEntry(clip.toClipEntry()) }
        }
        is BookmarkAction.Share -> {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_TEXT, action.bookmark.url)
                putExtra(Intent.EXTRA_SUBJECT, action.bookmark.title)
                type = "text/plain"
            }
            context.startActivity(Intent.createChooser(sendIntent, null))
        }
        is BookmarkAction.OpenInBrowser -> onOpenUrl(action.bookmark)
        is BookmarkAction.MoveToFolder -> onMove(action.bookmark)
        is BookmarkAction.Details -> onShowDetail(action.bookmark)
        is BookmarkAction.Restore -> viewModel.restoreBookmark(action.bookmark)
        // Irreversible → confirm first.
        is BookmarkAction.DeletePermanently -> onDeletePermanently(action.bookmark)
    }
}
