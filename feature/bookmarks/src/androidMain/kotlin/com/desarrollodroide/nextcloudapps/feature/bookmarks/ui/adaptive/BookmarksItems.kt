package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkGridCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.FolderCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.folderCards
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.StayAtTop
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/**
 * The cards of the folders and behind them the bookmarks, in a list or in a grid.
 *
 * @param room the one the bars take, above and below.
 * @param onScroll says where the list is each time it moves.
 */
@Composable
internal fun BookmarksItems(
    state: BookmarksUiState,
    actions: BookmarksListActions,
    room: PaddingValues,
    onScroll: (ListPosition) -> Unit
) {
    // Without a list there is nothing that has gone by, and nobody left to say it.
    DisposableEffect(Unit) { onDispose { onScroll(ListPosition.Top) } }

    val padding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = room.calculateTopPadding() + 16.dp,
        bottom = room.calculateBottomPadding() + 80.dp // room for the FAB
    )
    PullToRefresh(isRefreshing = state.isRefreshing, onRefresh = actions.onRefresh, room = room) {
        when (state.viewMode) {
            BookmarkViewMode.LIST -> BookmarksList(state, actions, padding, onScroll)
            BookmarkViewMode.GRID -> BookmarksGrid(state, actions, padding, onScroll)
        }
    }
}

@Composable
private fun BookmarksList(
    state: BookmarksUiState,
    actions: BookmarksListActions,
    contentPadding: PaddingValues,
    onScroll: (ListPosition) -> Unit
) {
    val listState = rememberSaveable(state.whatIsListed, saver = LazyListState.Saver) { LazyListState() }
    StayAtTop(listState, state.firstKey)
    LaunchedEffect(listState) {
        snapshotFlow { ListPosition(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
            .collect { onScroll(it) }
    }
    OnNewEvent(state.scrollToTopEvent) { listState.animateScrollToItem(0) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.folderCards, key = { "folder_${it.id}" }) { folder ->
            FolderCard(folder = folder, onClick = { actions.onFolderClick(folder) })
        }
        items(state.bookmarks, key = { it.id }) { bookmark -> BookmarkItem(bookmark, state, actions) }
    }
}

@Composable
private fun BookmarksGrid(
    state: BookmarksUiState,
    actions: BookmarksListActions,
    contentPadding: PaddingValues,
    onScroll: (ListPosition) -> Unit
) {
    val gridState = rememberSaveable(state.whatIsListed, saver = LazyGridState.Saver) { LazyGridState() }
    StayAtTop(gridState, state.firstKey)
    LaunchedEffect(gridState) {
        snapshotFlow { ListPosition(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset) }
            .collect { onScroll(it) }
    }
    OnNewEvent(state.scrollToTopEvent) { gridState.animateScrollToItem(0) }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 160.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.folderCards, key = { "folder_${it.id}" }) { folder ->
            FolderCard(folder = folder, onClick = { actions.onFolderClick(folder) })
        }
        items(state.bookmarks, key = { it.id }) { bookmark -> BookmarkItem(bookmark, state, actions) }
    }
}

/** The same bookmark with the same things in the list and in the grid. */
@Composable
private fun BookmarkItem(bookmark: Bookmark, state: BookmarksUiState, actions: BookmarksListActions) {
    val isSelected = bookmark.id in state.selectedBookmarks
    val isPending = bookmark.id in state.pendingBookmarkIds
    val inTrash = state.activeFilter == BookmarkFilter.TRASH
    val onToggle = { actions.selection.onToggle(bookmark.id) }
    val onClick = if (state.isBulkMode) onToggle else ({ actions.onBookmarkClick(bookmark) })

    when (state.viewMode) {
        BookmarkViewMode.LIST -> BookmarkCard(
            bookmark = bookmark,
            onClick = onClick,
            onActionClick = actions.onBookmarkAction,
            isSelected = isSelected,
            isBulkMode = state.isBulkMode,
            onLongClick = onToggle,
            inTrash = inTrash,
            // Same action as the chips above: it toggles the tag in the filter.
            onTagClick = actions.onTagClick,
            isPending = isPending
        )
        BookmarkViewMode.GRID -> BookmarkGridCard(
            bookmark = bookmark,
            onClick = onClick,
            onActionClick = actions.onBookmarkAction,
            isSelected = isSelected,
            isBulkMode = state.isBulkMode,
            onLongClick = onToggle,
            inTrash = inTrash,
            isPending = isPending
        )
    }
}

/**
 * The scroll goes back to the top whenever this changes (filter, folder, tag or search): the old offset would land on a
 * random spot of the new list.
 */
private val BookmarksUiState.whatIsListed: List<Any?>
    get() = listOf(activeFilter, selectedFolder?.id, selectedTags, searchQuery)

private val BookmarksUiState.firstKey: Int?
    get() = folderCards.firstOrNull()?.id ?: bookmarks.firstOrNull()?.id

/** A new bookmark takes the list to its top, once: coming back to this pane must not. */
@Composable
private fun OnNewEvent(event: Int, action: suspend () -> Unit) {
    var handledEvent by rememberSaveable { mutableIntStateOf(event) }
    LaunchedEffect(event) {
        val isNew = event > handledEvent
        handledEvent = event
        if (isNew) action()
    }
}
