package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.rememberNotices
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.SectionLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.SidebarItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.connectedListItemShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done in the sidebar of Bookmarks. */
data class BookmarksSidebarActions(
    val onFilterClick: (BookmarkFilter) -> Unit,
    val onNewBookmark: () -> Unit,
    val onNewFolder: () -> Unit,
    val onRefresh: () -> Unit,
    val onNoticeShown: () -> Unit,
    val folder: FolderActions,
    val folderSelection: FolderSelectionActions,
    val tag: TagActions
)

/** What can be done with the folders that are ticked. */
data class FolderSelectionActions(
    val onMove: () -> Unit,
    val onDelete: () -> Unit,
    val onClear: () -> Unit
)

/** What can be done with a tag. */
data class TagActions(
    val onClick: (String) -> Unit,
    val onRename: (String) -> Unit,
    val onDelete: (String) -> Unit
)

/** The views, the folders and the tags of Bookmarks. On a phone it is the first screen. */
@Composable
fun BookmarksSidebarPaneContent(
    state: BookmarksUiState,
    actions: BookmarksSidebarActions,
    /** On a tablet, with the list beside it. */
    isExpanded: Boolean,
    onBackClick: () -> Unit
) {
    val blur = rememberBackdropBlurState()
    // On tablets the list tells the notices, since it is in view at the same time. On phones they are needed here too:
    // "Couldn't sync" would only be told after entering a list, too late to make sense.
    val notices = rememberNotices(state.snackbarMessage.takeIf { !isExpanded }, actions.onNoticeShown)

    // Not an `AppPane`: its content ends above the navigation bar, and this list goes on under it.
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(notices) },
        topBar = {
            BackdropBlurTopBar(state = blur) {
                AppPaneBar(
                    title = stringResource(UiR.string.common_bookmarks),
                    onBackClick = onBackClick,
                    // A FAB on phones; on tablets it would cover the ⋮ of a folder.
                    actions = { if (isExpanded) AddButton(actions) }
                )
            }
        },
        floatingActionButton = { if (!isExpanded) AddFab(actions) }
    ) { insets ->
        val top = insets.calculateTopPadding()
        val room = PaddingValues(top = if (blur.isSupported) top else 0.dp)
        PullToRefresh(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            room = room,
            modifier = Modifier
                .padding(top = if (blur.isSupported) 0.dp else top)
                .backdropBlurSource(blur)
        ) {
            // The tag search is a `TextField` inside the list. When coming back from a tag, the `LazyColumn` restores
            // its position with the field already visible, and the pane's initial focus would go to it: the keyboard
            // would pop up and the list would jump. Tapping the field still focuses it normally.
            FocusSink()

            SidebarList(
                state = state,
                actions = actions,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = room.calculateTopPadding() + 16.dp,
                    bottom = if (isExpanded) 16.dp else 88.dp // room for the FAB
                )
            )
        }
    }
}

@Composable
private fun SidebarList(state: BookmarksUiState, actions: BookmarksSidebarActions, contentPadding: PaddingValues) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        // Tight spacing so connected-group cards visually touch.
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        item { SectionLabel(stringResource(UiR.string.common_quick_access)) }
        itemsIndexed(QUICK_ACCESS) { index, view ->
            ViewRow(view, state, positionOf(index, QUICK_ACCESS.size), onClick = actions.onFilterClick)
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            if (state.isFolderSelectionMode) {
                FolderSelectionBar(state.selectedFolders.size, actions.folderSelection)
            } else {
                SectionLabel(stringResource(UiR.string.common_folders))
            }
        }
        // First of the group, and always there: an account with no folders can still have bookmarks out of them.
        val groupSize = state.folders.size + 1
        item { ViewRow(NO_FOLDER, state, positionOf(0, groupSize), onClick = actions.onFilterClick) }
        itemsIndexed(state.folders, key = { _, folder -> "folder_${folder.id}" }) { index, folder ->
            FolderTreeItem(
                folder = folder,
                state = state,
                actions = actions.folder,
                shape = connectedListItemShape(positionOf(index + 1, groupSize))
            )
        }

        if (state.tags.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(16.dp))
                SectionLabel(stringResource(UiR.string.common_tags))
            }
            item { Tags(state, actions.tag) }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }
}

private fun positionOf(index: Int, size: Int): ListGroupPosition = when {
    size == 1 -> ListGroupPosition.Single
    index == 0 -> ListGroupPosition.Top
    index == size - 1 -> ListGroupPosition.Bottom
    else -> ListGroupPosition.Middle
}

// region Views

/** A row that opens a view of the bookmarks. */
private class SidebarView(
    val filter: BookmarkFilter,
    val icon: ImageVector,
    @param:StringRes val label: Int,
    val testTag: String
)

private val QUICK_ACCESS = listOf(
    SidebarView(BookmarkFilter.ALL, Icons.Default.Bookmark, R.string.bookmarks_all_bookmarks, "bm_filter_all"),
    SidebarView(BookmarkFilter.RECENT, Icons.Default.AccessTime, R.string.bookmarks_recent, "bm_filter_recent"),
    SidebarView(
        BookmarkFilter.FREQUENTLY_CLICKED,
        Icons.AutoMirrored.Filled.TrendingUp,
        R.string.bookmarks_frequently_clicked,
        "bm_filter_frequent"
    ),
    SidebarView(
        BookmarkFilter.SHARED_WITH_YOU,
        Icons.Default.Share,
        R.string.bookmarks_shared_with_you,
        "bm_filter_shared"
    ),
    SidebarView(BookmarkFilter.ARCHIVED, Icons.Default.Archive, R.string.bookmarks_archived, "bm_filter_archived"),
    SidebarView(
        BookmarkFilter.DUPLICATED,
        Icons.Default.ContentCopy,
        R.string.bookmarks_duplicated,
        "bm_filter_duplicated"
    ),
    SidebarView(
        BookmarkFilter.UNTAGGED,
        Icons.AutoMirrored.Filled.Label,
        R.string.bookmarks_untagged,
        "bm_filter_untagged"
    ),
    SidebarView(
        BookmarkFilter.BROKEN_LINKS,
        Icons.Default.LinkOff,
        R.string.bookmarks_broken_links,
        "bm_filter_broken"
    ),
    SidebarView(BookmarkFilter.TRASH, Icons.Default.Delete, R.string.bookmarks_trash, "bm_filter_trash")
)

/** The bookmarks of the root. It goes with the folders, as if it were one of them. */
private val NO_FOLDER =
    SidebarView(BookmarkFilter.ROOT, Icons.Default.FolderOff, UiR.string.common_no_folder, "bm_filter_root")

@Composable
private fun ViewRow(
    view: SidebarView,
    state: BookmarksUiState,
    position: ListGroupPosition,
    onClick: (BookmarkFilter) -> Unit
) {
    SidebarItem(
        icon = view.icon,
        label = stringResource(view.label),
        selected = state.activeFilter == view.filter && state.selectedFolder == null,
        onClick = { onClick(view.filter) },
        position = position,
        modifier = Modifier.testTag(view.testTag),
        count = when (view.filter) {
            BookmarkFilter.ALL -> state.totalBookmarkCount.takeIf { it > 0 }
            // The ones in the root carry the folder id -1 in the Bookmarks API.
            BookmarkFilter.ROOT -> state.folderCounts[-1]
            else -> null
        }
    )
}

// endregion

/** It takes the place of the name of the section while folders are being ticked. */
@Composable
private fun FolderSelectionBar(selectedCount: Int, actions: FolderSelectionActions) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.primaryContainer, shape = MaterialTheme.shapes.medium) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = pluralStringResource(R.plurals.bookmarks_folders_selected_count, selectedCount, selectedCount),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = actions.onMove) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DriveFileMove,
                    contentDescription = stringResource(UiR.string.common_move),
                    tint = colors.onPrimaryContainer
                )
            }
            IconButton(onClick = actions.onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(UiR.string.common_delete),
                    tint = colors.error
                )
            }
            IconButton(onClick = actions.onClear) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(UiR.string.common_cancel),
                    tint = colors.onPrimaryContainer
                )
            }
        }
    }
}

// region Tags

/** All the tags and, when there are more than a few, a field to look for one. */
@Composable
private fun Tags(state: BookmarksUiState, actions: TagActions) {
    var query by remember { mutableStateOf("") }
    if (state.tags.size > TAGS_WITHOUT_SEARCH) {
        AppSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.bookmarks_search_tags),
            modifier = Modifier.padding(bottom = 4.dp)
        )
    }
    val found = if (query.isBlank()) state.tags else state.tags.filter { it.contains(query, ignoreCase = true) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        found.forEachIndexed { index, tag ->
            TagRow(
                tag = tag,
                isSelected = tag in state.selectedTags,
                count = state.tagCounts[tag],
                position = positionOf(index, found.size),
                actions = actions
            )
        }
    }
}

private const val TAGS_WITHOUT_SEARCH = 5

@Composable
private fun TagRow(tag: String, isSelected: Boolean, count: Int?, position: ListGroupPosition, actions: TagActions) {
    SidebarItem(
        icon = Icons.AutoMirrored.Filled.Label,
        label = tag,
        selected = isSelected,
        onClick = { actions.onClick(tag) },
        position = position,
        modifier = Modifier.testTag("bm_tag_row_$tag"),
        count = count?.takeIf { it > 0 },
        trailing = {
            RowMenu(isSelected = isSelected, testTag = "bm_tag_menu_$tag") { close ->
                AppDropdownMenuItem(
                    text = stringResource(UiR.string.common_rename),
                    icon = Icons.Default.Edit,
                    accent = AppMenuAccent.Green,
                    onClick = { close(); actions.onRename(tag) }
                )
                AppDropdownMenuDivider()
                AppDropdownMenuItem(
                    text = stringResource(UiR.string.common_delete),
                    icon = Icons.Default.Delete,
                    isDestructive = true,
                    onClick = { close(); actions.onDelete(tag) }
                )
            }
        }
    )
}

// endregion

// region Adding

@Composable
private fun AddButton(actions: BookmarksSidebarActions) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        TopBarButton(
            icon = Icons.Default.Add,
            contentDescription = stringResource(UiR.string.common_add),
            onClick = { isOpen = true }
        )
        AddMenu(isOpen, actions, onDismiss = { isOpen = false })
    }
}

@Composable
private fun AddFab(actions: BookmarksSidebarActions) {
    AppCreateFab(
        contentDescription = stringResource(UiR.string.common_add),
        modifier = Modifier.testTag("bm_new_folder")
    ) { isOpen, onDismiss -> AddMenu(isOpen, actions, onDismiss) }
}

@Composable
private fun AddMenu(isOpen: Boolean, actions: BookmarksSidebarActions, onDismiss: () -> Unit) {
    AppDropdownMenu(expanded = isOpen, onDismissRequest = onDismiss) {
        AppDropdownMenuItem(
            text = stringResource(R.string.bookmarks_new_bookmark),
            icon = Icons.Default.Bookmark,
            accent = AppMenuAccent.Blue,
            onClick = { onDismiss(); actions.onNewBookmark() }
        )
        AppDropdownMenuItem(
            text = stringResource(UiR.string.common_new_folder),
            icon = Icons.Outlined.CreateNewFolder,
            accent = AppMenuAccent.Orange,
            onClick = { onDismiss(); actions.onNewFolder() }
        )
    }
}

// endregion
