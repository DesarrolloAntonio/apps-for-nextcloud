package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.PreviewBookmarks
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text

// The panes of Bookmarks, in the states that are hard to see in the app.

private val listActions = BookmarksListActions(
    onQueryChange = {},
    onSortChange = {},
    onViewModeChange = {},
    onRefresh = {},
    onNewBookmark = {},
    onBookmarkClick = {},
    onBookmarkAction = {},
    onTagClick = {},
    onFolderClick = {},
    onUp = { false },
    onEmptyTrash = {},
    onNoticeShown = {},
    selection = BookmarkSelectionActions(
        onToggle = {},
        onSelectAll = {},
        onClear = {},
        onDelete = {},
        onMove = {},
        onAddTags = {}
    )
)

private val sidebarActions = BookmarksSidebarActions(
    onFilterClick = {},
    onNewBookmark = {},
    onNewFolder = {},
    onRefresh = {},
    onNoticeShown = {},
    folder = FolderActions(
        onClick = {},
        onDetails = {},
        onSelect = {},
        onShare = {},
        onRename = {},
        onMove = {},
        onDelete = {}
    ),
    folderSelection = FolderSelectionActions(onMove = {}, onDelete = {}, onClear = {}),
    tag = TagActions(onClick = {}, onRename = {}, onDelete = {})
)

private val filled = BookmarksUiState(
    bookmarks = PreviewBookmarks.all,
    folders = PreviewBookmarks.folders,
    tags = listOf("admin", "cli", "docs", "nextcloud", "recipes", "servers"),
    totalBookmarkCount = 3,
    folderCounts = mapOf(-1 to 1, 1 to 1, 2 to 1),
    tagCounts = mapOf("admin" to 1, "recipes" to 1),
    pendingSyncCount = 1,
    pendingBookmarkIds = setOf(3)
)

@Composable
private fun ListPreview(state: BookmarksUiState) {
    AppTheme { BookmarksListPaneContent(state, listActions, onBackClick = {}, onSystemBack = {}) }
}

@Composable
private fun SidebarPreview(state: BookmarksUiState, isExpanded: Boolean = false) {
    AppTheme { BookmarksSidebarPaneContent(state, sidebarActions, isExpanded = isExpanded, onBackClick = {}) }
}

@ThemePreviews
@Composable
private fun ListFilledPreview() = ListPreview(filled.copy(selectedTags = setOf("cli")))

@ThemePreviews
@Composable
private fun GridFilledPreview() = ListPreview(filled.copy(viewMode = BookmarkViewMode.GRID))

@ThemePreviews
@Composable
private fun ListInSubfolderPreview() = ListPreview(
    filled.copy(
        selectedFolder = filled.folders.first().children?.first(),
        folderStack = filled.folders.take(1),
        currentFolderChildren = filled.folders.takeLast(1)
    )
)

@ThemePreviews
@Composable
private fun ListSelectingPreview() = ListPreview(filled.copy(isBulkMode = true, selectedBookmarks = setOf(1, 2)))

@ThemePreviews
@Composable
private fun ListInTrashPreview() = ListPreview(filled.copy(activeFilter = BookmarkFilter.TRASH))

@ThemePreviews
@Composable
private fun ListEmptyPreview() = ListPreview(BookmarksUiState())

@ThemePreviews
@Composable
private fun ListErrorPreview() = ListPreview(BookmarksUiState(error = UiMessage.NOT_SIGNED_IN.text()))

@ThemePreviews
@Composable
private fun ListLoadingPreview() = ListPreview(BookmarksUiState(isLoading = true))

@ThemePreviews
@Composable
private fun SidebarFilledPreview() = SidebarPreview(filled)

@ThemePreviews
@Composable
private fun SidebarSelectingPreview() =
    SidebarPreview(filled.copy(isFolderSelectionMode = true, selectedFolders = setOf(1)), isExpanded = true)

// A new account, and also what is seen while the first download is on its way.
@ThemePreviews
@Composable
private fun SidebarEmptyPreview() = SidebarPreview(BookmarksUiState())
