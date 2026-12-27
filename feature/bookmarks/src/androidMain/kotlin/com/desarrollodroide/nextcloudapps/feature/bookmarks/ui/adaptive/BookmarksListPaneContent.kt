package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BulkEditingBar
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.EmptyBookmarksContent
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.rememberNotices
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.folderCards
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.tagsToFilterBy
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done in the list of bookmarks. */
data class BookmarksListActions(
    val onQueryChange: (String) -> Unit,
    val onSortChange: (BookmarkSortBy) -> Unit,
    val onViewModeChange: (BookmarkViewMode) -> Unit,
    val onRefresh: () -> Unit,
    val onNewBookmark: () -> Unit,
    val onBookmarkClick: (Bookmark) -> Unit,
    val onBookmarkAction: (BookmarkAction) -> Unit,
    val onTagClick: (String) -> Unit,
    /** Opens it or, in the trash, where a folder cannot be looked into, brings it back. */
    val onFolderClick: (Folder) -> Unit,
    /** Up one folder. False if there is none above, and the list has to be left. */
    val onUp: () -> Boolean,
    val onEmptyTrash: () -> Unit,
    val onNoticeShown: () -> Unit,
    val selection: BookmarkSelectionActions
)

/** What can be done with the bookmarks that are ticked. */
data class BookmarkSelectionActions(
    /** With the first one the selection starts. */
    val onToggle: (Int) -> Unit,
    val onSelectAll: () -> Unit,
    val onClear: () -> Unit,
    val onDelete: () -> Unit,
    val onMove: () -> Unit,
    val onAddTags: () -> Unit
)

/** The bookmarks of a view, a folder or a tag, as a list or as a grid. On a tablet it is the pane on the right. */
@Composable
fun BookmarksListPaneContent(
    state: BookmarksUiState,
    actions: BookmarksListActions,
    /** The arrow when there is no folder to go up to. Null where there is nothing to go back to. */
    onBackClick: (() -> Unit)?,
    /** The same for the system back, which always has somewhere to go. */
    onSystemBack: () -> Unit
) {
    var addButton by remember { mutableStateOf(AddButtonVisibility()) }
    // Saveable, like the other dialogs: turning the device recreates the Activity, and the question would vanish.
    var asksToEmptyTrash by rememberSaveable { mutableStateOf(false) }

    // While selecting, back ends the selection. Otherwise it does the same as the arrow: up one folder and, if there is
    // none above, it leaves. It is composed inside the scaffold to have priority over its own back, which would change
    // the pane without the ViewModel knowing, and on a tablet it would leave it empty.
    BackHandler {
        when {
            state.isBulkMode -> actions.selection.onClear()
            !actions.onUp() -> onSystemBack()
        }
    }

    AppPane(
        bar = { BookmarksBar(state, actions, onBackClick, onEmptyTrash = { asksToEmptyTrash = true }) },
        snackbar = rememberNotices(state.snackbarMessage, actions.onNoticeShown),
        floatingButton = {
            NewBookmarkButton(state, isInTheWay = !addButton.isVisible, onClick = actions.onNewBookmark)
        }
    ) { room ->
        val error = state.error
        when {
            state.isLoading && state.bookmarks.isEmpty() -> LoadingContent(Modifier.padding(room))
            error != null -> ErrorContent(error.asString(), actions.onRefresh, Modifier.padding(room))
            // Only when there are no folders either: `Shared with you` has no bookmarks, only cards of folders.
            state.bookmarks.isEmpty() && state.folderCards.isEmpty() -> EmptyBookmarksContent(
                onCreateBookmark = actions.onNewBookmark,
                activeFilter = state.activeFilter,
                searchQuery = state.searchQuery,
                modifier = Modifier.padding(room)
            )
            else -> BookmarksItems(state, actions, room, onScroll = { addButton = addButton.at(it) })
        }
    }

    if (asksToEmptyTrash) {
        EmptyTrashDialog(
            onDismiss = { asksToEmptyTrash = false },
            onConfirm = {
                asksToEmptyTrash = false
                actions.onEmptyTrash()
            }
        )
    }
}

@Composable
private fun LoadingContent(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

// region The bar

/** What there is above the list: the name of the view or, while selecting, what to do with the selection. */
@Composable
private fun BookmarksBar(
    state: BookmarksUiState,
    actions: BookmarksListActions,
    onBackClick: (() -> Unit)?,
    onEmptyTrash: () -> Unit
) {
    Column {
        // FIRST on purpose: the automatic focus on entry lands here instead of on the search field, so the
        // keyboard does not open by itself.
        FocusSink()
        if (state.isBulkMode) {
            BulkEditingBar(
                selectedCount = state.selectedBookmarks.size,
                actions = actions.selection,
                allowsEditing = state.activeFilter != BookmarkFilter.TRASH
            )
        } else {
            ViewBar(state, actions, onBackClick, onEmptyTrash)
            AppSearchField(
                value = state.searchQuery,
                onValueChange = actions.onQueryChange,
                placeholder = stringResource(R.string.bookmarks_search_bookmarks),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
            )
            val tags = remember(state.activeFilter, state.selectedFolder, state.bookmarks, state.tags) {
                state.tagsToFilterBy
            }
            if (tags.isNotEmpty()) TagChips(tags, state.selectedTags, actions.onTagClick)
        }
    }
}

/** Not an `AppPaneBar`: the way to the folder would not look the same under the name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewBar(
    state: BookmarksUiState,
    actions: BookmarksListActions,
    onBackClick: (() -> Unit)?,
    onEmptyTrash: () -> Unit
) {
    TopAppBar(
        title = { ViewName(state) },
        navigationIcon = { UpButton(state, actions.onUp, onBackClick) },
        actions = {
            PendingButton(state.pendingSyncCount, onClick = actions.onRefresh)
            val hasSomething = state.bookmarks.isNotEmpty() || state.currentFolderChildren.isNotEmpty()
            if (state.activeFilter == BookmarkFilter.TRASH && hasSomething) EmptyTrashButton(onEmptyTrash)
            ViewModeButton(state.viewMode, actions.onViewModeChange)
            // Only where the order really applies. In Recent, Frequently clicked and the views that come straight from
            // the server the menu would open and the list would not change.
            if (state.activeFilter.supportsSorting) SortButton(state.sortBy, actions.onSortChange)
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    )
}

@Composable
private fun ViewName(state: BookmarksUiState) {
    Column {
        Text(
            text = state.selectedFolder?.title ?: stringResource(state.activeFilter.title),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        // The way to the folder, only when it is inside another one.
        if (state.folderStack.isNotEmpty()) {
            Text(
                text = state.folderStack.joinToString(" > ") { it.title },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
        }
    }
}

/** Each view has its own: with "Bookmarks" in all of them there would be no way to tell which one is open. */
@get:StringRes
private val BookmarkFilter.title: Int
    get() = when (this) {
        BookmarkFilter.ALL -> UiR.string.common_bookmarks
        BookmarkFilter.ROOT -> UiR.string.common_no_folder
        BookmarkFilter.RECENT -> R.string.bookmarks_recent
        BookmarkFilter.FREQUENTLY_CLICKED -> R.string.bookmarks_frequently_clicked_title_case
        BookmarkFilter.SHARED_WITH_YOU -> R.string.bookmarks_shared_with_you_title_case
        BookmarkFilter.ARCHIVED -> R.string.bookmarks_archived
        BookmarkFilter.DUPLICATED -> R.string.bookmarks_duplicated
        BookmarkFilter.BROKEN_LINKS -> R.string.bookmarks_broken_links_title_case
        BookmarkFilter.UNTAGGED -> R.string.bookmarks_untagged
        BookmarkFilter.TRASH -> R.string.bookmarks_trash
    }

/**
 * Goes up the folders and, when there is none above, does [onBackClick], which is null on tablets because the two panes
 * are in view. It is only there if it has somewhere to go.
 */
@Composable
private fun UpButton(state: BookmarksUiState, onUp: () -> Boolean, onBackClick: (() -> Unit)?) {
    if (state.folderStack.isEmpty() && onBackClick == null) return
    TopBarButton(
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = stringResource(UiR.string.common_back),
        onClick = { if (!onUp()) onBackClick?.invoke() }
    )
}

/**
 * The changes made offline: pressing uploads them now and refreshes. Bookmarks have no conflicts, so there is no
 * separate warning, unlike in Notes.
 */
@Composable
private fun PendingButton(count: Int, onClick: () -> Unit) {
    if (count == 0) return
    TopBarButton(
        icon = Icons.Default.Sync,
        contentDescription = stringResource(UiR.string.common_sync_pending_changes),
        onClick = onClick,
        modifier = Modifier.padding(end = 4.dp),
        count = count
    )
}

@Composable
private fun EmptyTrashButton(onClick: () -> Unit) {
    val description = stringResource(R.string.bookmarks_empty_trash_permanently)
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        // The description goes on the button so that TalkBack announces "Empty trash, button" even if the inner
        // Icon's description is not merged.
        modifier = Modifier.testTag("bm_empty_trash").semantics {
            contentDescription = description
            role = Role.Button
        }
    ) {
        Icon(imageVector = Icons.Default.DeleteSweep, contentDescription = null)
    }
}

/** Its icon and its description are of what it will DO, not of how the list is now, as is usual in a toggle. */
@Composable
private fun ViewModeButton(viewMode: BookmarkViewMode, onChange: (BookmarkViewMode) -> Unit) {
    val isGrid = viewMode == BookmarkViewMode.GRID
    TopBarButton(
        icon = if (isGrid) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
        contentDescription = stringResource(
            if (isGrid) R.string.bookmarks_switch_to_list_view else R.string.bookmarks_switch_to_grid_view
        ),
        onClick = { onChange(if (isGrid) BookmarkViewMode.LIST else BookmarkViewMode.GRID) },
        modifier = Modifier.testTag("bm_viewmode_toggle")
    )
}

@Composable
private fun SortButton(sortBy: BookmarkSortBy, onChange: (BookmarkSortBy) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    TopBarButton(
        icon = Icons.AutoMirrored.Filled.Sort,
        contentDescription = stringResource(R.string.bookmarks_sort_options),
        onClick = { isOpen = true },
        modifier = Modifier.testTag("bm_sort_menu")
    )
    AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
        BookmarkSortBy.entries.forEach { option ->
            AppDropdownMenuSelectableItem(
                text = stringResource(option.label),
                selected = option == sortBy,
                onClick = {
                    onChange(option)
                    isOpen = false
                },
                // The tag comes from the enum: if a sort order is added later, it is tagged automatically and no test
                // is left blind.
                modifier = Modifier.testTag("bm_sort_option_" + option.name.lowercase())
            )
        }
    }
}

@get:StringRes
private val BookmarkSortBy.label: Int
    get() = when (this) {
        BookmarkSortBy.LAST_MODIFIED -> UiR.string.common_last_modified
        BookmarkSortBy.TITLE -> R.string.bookmarks_title
        BookmarkSortBy.URL -> R.string.bookmarks_url_label
        BookmarkSortBy.CLICK_COUNT -> R.string.bookmarks_most_visited
        BookmarkSortBy.ADDED -> R.string.bookmarks_date_added
    }

@Composable
private fun TagChips(tags: List<String>, selectedTags: Set<String>, onTagClick: (String) -> Unit) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tags) { tag ->
            val isOn = tag in selectedTags
            // Default colors (`secondaryContainer`) and a checkmark, like the category chips in Notes. With `primary` a
            // selected tag would weigh more on screen than the bookmarks themselves.
            FilterChip(
                selected = isOn,
                onClick = { onTagClick(tag) },
                label = { Text(tag) },
                leadingIcon = if (isOn) {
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

// endregion

/** @param isInTheWay it would cover what is being read. */
@Composable
private fun NewBookmarkButton(state: BookmarksUiState, isInTheWay: Boolean, onClick: () -> Unit) {
    AnimatedVisibility(
        // Not in the trash: the bookmark would be created in the root and would not be visible from here.
        // `EmptyBookmarksContent` follows the same rule in the computed views.
        visible = !isInTheWay && !state.isLoading && state.error == null && !state.isBulkMode &&
            state.activeFilter != BookmarkFilter.TRASH,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it * 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it * 2 })
    ) {
        AppCreateFab(
            modifier = Modifier.testTag("bm_fab_add"),
            contentDescription = stringResource(R.string.bookmarks_add_bookmark),
            onClick = onClick
        )
    }
}

@Composable
private fun EmptyTrashDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookmarks_empty_trash_question)) },
        text = { Text(stringResource(R.string.bookmarks_this_will_permanently_delete_all_items)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.bookmarks_empty_trash), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
        }
    )
}
