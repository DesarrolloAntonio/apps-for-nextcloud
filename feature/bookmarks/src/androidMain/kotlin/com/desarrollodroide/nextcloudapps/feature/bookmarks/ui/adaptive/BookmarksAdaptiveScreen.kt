package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksPlace
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.canOpen
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.place
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.MissingAppContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberAppMissing
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch

/** What the detail pane can have. Which bookmarks it shows is known by the ViewModel. */
private enum class DetailPane { BOOKMARKS }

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

    val checkAgain = viewModel::refreshBookmarks
    val isChecking = uiState.isLoading || uiState.isRefreshing
    if (rememberAppMissing(uiState.isAppMissing, isChecking, checkAgain)) {
        MissingAppContent(
            appName = stringResource(UiR.string.common_bookmarks),
            storeId = "bookmarks",
            icon = Icons.Filled.Bookmark,
            accent = ExpressiveAccent.Sky,
            isChecking = isChecking,
            onCheckAgain = checkAgain,
            onBackClick = onBackClick
        )
        return
    }
    val windowAdaptiveInfo = currentWindowAdaptiveInfo()
    val navigator = rememberListDetailPaneScaffoldNavigator<DetailPane>(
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
            navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, DetailPane.BOOKMARKS)
        }
    }

    KeepPlace(viewModel, uiState, isListOpen = navigator.currentDestination?.contentKey != null)

    // Saveable, because rotating recreates the Activity and an open dialog would vanish.
    var dialog by rememberSaveable { mutableStateOf<BookmarksDialog?>(null) }

    val openList: () -> Unit = {
        // Only if it is not open already: every tap on a folder would add another entry to go back through.
        if (navigator.currentDestination?.contentKey == null) {
            scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, DetailPane.BOOKMARKS) }
        }
    }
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
                    state = uiState,
                    actions = sidebarActions(viewModel, onOpenList = openList, onOpenDialog = { dialog = it }),
                    isExpanded = isExpanded,
                    onBackClick = onBackClick
                )
            }
        },
        detailPane = {
            AnimatedPane {
                when (navigator.currentDestination?.contentKey) {
                    DetailPane.BOOKMARKS -> BookmarksListPaneContent(
                        state = uiState,
                        actions = listActions(viewModel, onOpenUrl = onBookmarkClick, onOpenDialog = { dialog = it }),
                        // With the two panes on screen there is no sidebar to go back to.
                        onBackClick = backToSidebar.takeIf { !isExpanded },
                        onSystemBack = if (isExpanded) onBackClick else backToSidebar
                    )
                    null -> if (isExpanded) EmptyBookmarksDetailPane()
                }
            }
        }
    )

    BookmarksDialogs(
        state = uiState,
        viewModel = viewModel,
        dialog = dialog,
        onDialogChange = { dialog = it },
        onOpenUrl = onBookmarkClick
    )
}

@Composable
private fun sidebarActions(
    viewModel: BookmarksViewModel,
    onOpenList: () -> Unit,
    onOpenDialog: (BookmarksDialog) -> Unit
) = BookmarksSidebarActions(
    onFilterClick = { filter ->
        viewModel.selectFilter(filter)
        onOpenList()
    },
    onNewBookmark = { onOpenDialog(BookmarksDialog.New) },
    onNewFolder = viewModel::showCreateFolderDialog,
    onRefresh = viewModel::refreshBookmarks,
    onNoticeShown = viewModel::clearSnackbar,
    folder = FolderActions(
        onClick = { folder ->
            // From the sidebar this is a jump, not a descent.
            viewModel.jumpToFolder(folder)
            onOpenList()
        },
        onDetails = viewModel::showFolderDetails,
        onSelect = { viewModel.toggleFolderSelection(it.id) },
        onShare = viewModel::showShareFolder,
        onRename = viewModel::showEditFolder,
        onMove = viewModel::showMoveFolderPicker,
        onDelete = viewModel::showDeleteFolder
    ),
    folderSelection = FolderSelectionActions(
        onMove = { onOpenDialog(BookmarksDialog.MoveFolders) },
        onDelete = { onOpenDialog(BookmarksDialog.DeleteFolders) },
        onClear = viewModel::clearFolderSelection
    ),
    tag = TagActions(
        onClick = { tag ->
            // A sidebar row enters ONE tag, so it replaces the selection. `toggleTag` would pile them up;
            // it is for the chips inside the list, which are multi-select.
            viewModel.selectTag(tag)
            onOpenList()
        },
        onRename = viewModel::showEditTag,
        onDelete = { onOpenDialog(BookmarksDialog.DeleteTag(it)) }
    )
)

@Composable
private fun listActions(
    viewModel: BookmarksViewModel,
    onOpenUrl: (Bookmark) -> Unit,
    onOpenDialog: (BookmarksDialog) -> Unit
) = BookmarksListActions(
    onQueryChange = viewModel::updateSearchQuery,
    onSortChange = viewModel::changeSortBy,
    onViewModeChange = viewModel::changeViewMode,
    onRefresh = viewModel::refreshBookmarks,
    onNewBookmark = { onOpenDialog(BookmarksDialog.New) },
    onBookmarkClick = { bookmark ->
        viewModel.clickBookmark(bookmark)
        onOpenUrl(bookmark)
    },
    onBookmarkAction = bookmarkActionHandler(viewModel, onOpenUrl, onOpenDialog),
    onTagClick = viewModel::toggleTag,
    onFolderClick = { folder ->
        if (viewModel.uiState.value.activeFilter == BookmarkFilter.TRASH) {
            viewModel.restoreTrashedFolder(folder)
        } else {
            viewModel.navigateToFolder(folder)
        }
    },
    onUp = viewModel::navigateUp,
    onEmptyTrash = viewModel::emptyTrash,
    onNoticeShown = viewModel::clearSnackbar,
    selection = BookmarkSelectionActions(
        onToggle = viewModel::toggleBookmarkSelection,
        onSelectAll = viewModel::selectAllBookmarks,
        onClear = viewModel::clearSelection,
        onDelete = { onOpenDialog(BookmarksDialog.DeleteSelection) },
        onMove = { onOpenDialog(BookmarksDialog.MoveSelection) },
        onAddTags = { onOpenDialog(BookmarksDialog.TagSelection) }
    )
)

/** What each entry of the menu of a bookmark does. */
@Composable
private fun bookmarkActionHandler(
    viewModel: BookmarksViewModel,
    onOpenUrl: (Bookmark) -> Unit,
    onOpenDialog: (BookmarksDialog) -> Unit
): (BookmarkAction) -> Unit {
    val context = LocalContext.current
    val copyText = rememberCopyText()
    return { action ->
        when (action) {
            is BookmarkAction.Details -> viewModel.selectBookmark(action.bookmark)
            is BookmarkAction.OpenInBrowser -> onOpenUrl(action.bookmark)
            is BookmarkAction.CopyUrl -> copyText(action.bookmark.url)
            is BookmarkAction.Share -> context.shareLink(action.bookmark)
            is BookmarkAction.Edit -> onOpenDialog(BookmarksDialog.Edit(action.bookmark.id))
            is BookmarkAction.MoveToFolder -> onOpenDialog(BookmarksDialog.Move(action.bookmark.id))
            is BookmarkAction.Delete -> onOpenDialog(BookmarksDialog.Delete(action.bookmark.id))
            is BookmarkAction.Restore -> viewModel.restoreBookmark(action.bookmark)
            is BookmarkAction.DeletePermanently -> onOpenDialog(BookmarksDialog.DeleteForever(action.bookmark.id))
        }
    }
}

private fun Context.shareLink(bookmark: Bookmark) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, bookmark.url)
        putExtra(Intent.EXTRA_SUBJECT, bookmark.title)
        type = "text/plain"
    }
    startActivity(Intent.createChooser(sendIntent, null))
}

/** Puts a text on the clipboard. */
@Composable
internal fun rememberCopyText(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return { text ->
        val clip = ClipData.newPlainText("plain text", text)
        scope.launch { clipboard.setClipEntry(clip.toClipEntry()) }
    }
}

/**
 * The scaffold remembers that the list was open when the system kills the app, and the ViewModel starts from scratch:
 * the list would come back with all the bookmarks. Where the user was is saved here, and opened again as soon as it can
 * be.
 */
@Composable
private fun KeepPlace(viewModel: BookmarksViewModel, state: BookmarksUiState, isListOpen: Boolean) {
    var saved by rememberSaveable(stateSaver = BookmarksPlaceSaver) { mutableStateOf(BookmarksPlace()) }
    var isRestored by remember { mutableStateOf(false) }
    LaunchedEffect(state.place, state.currentUserId, state.folders) {
        if (!isRestored) {
            // Not saved again until then, or it would be the place of a ViewModel that has just started.
            if (!state.canOpen(saved)) return@LaunchedEffect
            isRestored = true
            if (isListOpen) viewModel.restorePlace(saved)
        }
        saved = viewModel.uiState.value.place
    }
}

internal val BookmarksPlaceSaver = listSaver<BookmarksPlace, List<String>>(
    save = { place -> listOf(listOf(place.filter.name), place.folderIds.map(Int::toString), place.tags.toList()) },
    restore = { (filter, folderIds, tags) ->
        BookmarksPlace(BookmarkFilter.valueOf(filter.single()), folderIds.map(String::toInt), tags.toSet())
    }
)
