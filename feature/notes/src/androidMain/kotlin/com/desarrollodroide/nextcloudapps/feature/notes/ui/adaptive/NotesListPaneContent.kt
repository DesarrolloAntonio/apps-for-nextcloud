package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.EmptyNotesContent
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteCategoryChips
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteGridCard
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NotesSyncButtons
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.SwipeableNoteCard
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteSortBy
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteViewMode
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.emptyReason
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.StayAtTop
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done in the list of notes. */
data class NotesListActions(
    val onQueryChange: (String) -> Unit,
    val onSortChange: (NoteSortBy) -> Unit,
    val onViewModeChange: (NoteViewMode) -> Unit,
    /** With the chips. Null is all the notes and an empty name, the ones without a category. */
    val onCategoryChange: (String?) -> Unit,
    val onToggleFavorites: () -> Unit,
    val onNoteClick: (Note) -> Unit,
    val onToggleFavorite: (Note) -> Unit,
    val onChangeCategory: (Note) -> Unit,
    val onDeleteNote: (Note) -> Unit,
    val onNewNote: () -> Unit,
    val onRefresh: () -> Unit,
    val onSyncClick: () -> Unit,
    val onConflictsClick: () -> Unit,
    val onToggleListStyle: () -> Unit,
)

/**
 * The list of notes, with what the filter lets through.
 *
 * It has no snackbar: on a phone this pane does not exist while the editor is open, so it lives above the panes.
 */
@Composable
fun NotesListPaneContent(
    state: NotesUiState,
    actions: NotesListActions,
    isExpanded: Boolean,
    /** Null on a tablet: the sidebar is in view, and there is nowhere to go back to. */
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /**
     * In the Compact style of the phone this is the entry screen: the categories go as horizontal chips under the
     * search, like on iOS, and the bar has what the sidebar has in the others.
     */
    showCategoryChips: Boolean = false,
) {
    AppPane(
        bar = { NotesListBar(state, actions, isExpanded, showCategoryChips, onBackClick) },
        modifier = modifier,
        isUnderSystemBar = true,
        // On a phone every screen that shows notes has the FAB, also the list of a category: `startNewNote()` takes
        // `selectedCategory`, so the note is born inside the category you are looking at. On a tablet there is no FAB:
        // the "+" is in the bar.
        floatingButton = {
            if (!isExpanded) AppCreateFab(stringResource(R.string.notes_new_note), onClick = actions.onNewNote)
        }
    ) { room ->
        val error = state.error
        when {
            state.isLoading && state.notes.isEmpty() -> LoadingNotes(room)
            error != null && state.notes.isEmpty() ->
                ErrorContent(error.asString(), actions.onRefresh, Modifier.padding(room))
            else -> PullToRefresh(state.isRefreshing, actions.onRefresh, room) {
                if (state.notes.isEmpty()) EmptyNotes(state, actions, room) else NotesItems(state, actions, room)
            }
        }
    }
}

@Composable
private fun NotesListBar(
    state: NotesUiState,
    actions: NotesListActions,
    isExpanded: Boolean,
    isEntryScreen: Boolean,
    onBackClick: (() -> Unit)?
) {
    AppPaneBar(
        title = notesTitle(state, isExpanded),
        onBackClick = onBackClick,
        actions = {
            if (isEntryScreen) {
                TopBarButton(
                    icon = Icons.AutoMirrored.Filled.ViewSidebar,
                    contentDescription = stringResource(R.string.notes_switch_to_sidebar_view),
                    onClick = actions.onToggleListStyle
                )
            }
            ViewModeButton(state.viewMode, actions.onViewModeChange)
            SortButton(state.sortBy, actions.onSortChange)
            // Compact style has no sidebar, so the sync and conflict indicators go here, like on iOS.
            if (isEntryScreen) {
                NotesSyncButtons(
                    state.pendingSyncCount, state.conflictCount, actions.onSyncClick, actions.onConflictsClick
                )
            }
            if (isExpanded) NewNoteButton(actions.onNewNote)
        },
        below = {
            AppSearchField(
                value = state.searchQuery,
                onValueChange = actions.onQueryChange,
                placeholder = stringResource(R.string.notes_search_notes_hint),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
            )
            if (isEntryScreen) {
                NoteCategoryChips(
                    state, actions.onCategoryChange, actions.onToggleFavorites, Modifier.padding(bottom = 8.dp)
                )
            }
        }
    )
}

@Composable
private fun notesTitle(state: NotesUiState, isExpanded: Boolean): String {
    val category = state.selectedCategory
    return when {
        state.showFavoritesOnly -> stringResource(R.string.notes_favorites)
        category == "" -> stringResource(R.string.notes_uncategorized)
        category != null -> category
        // On a tablet the sidebar is in view and already says "Notes". This pane is the content of the chosen filter,
        // so it is named like the filter, the same as on iOS.
        isExpanded -> stringResource(R.string.notes_all_notes)
        else -> stringResource(UiR.string.common_notes)
    }
}

@Composable
private fun ViewModeButton(viewMode: NoteViewMode, onChange: (NoteViewMode) -> Unit) {
    val isGrid = viewMode == NoteViewMode.GRID
    TopBarButton(
        icon = if (isGrid) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
        contentDescription = stringResource(R.string.notes_toggle_view),
        onClick = { onChange(if (isGrid) NoteViewMode.LIST else NoteViewMode.GRID) }
    )
}

/** The menu hangs from the row of buttons and not from this one: there is no box around the two. */
@Composable
private fun SortButton(sortBy: NoteSortBy, onChange: (NoteSortBy) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    TopBarButton(
        icon = Icons.AutoMirrored.Filled.Sort,
        contentDescription = stringResource(UiR.string.common_sort),
        onClick = { isOpen = true }
    )
    AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
        NoteSortBy.entries.forEach { option ->
            AppDropdownMenuSelectableItem(
                text = stringResource(option.label),
                selected = option == sortBy,
                onClick = {
                    onChange(option)
                    isOpen = false
                }
            )
        }
    }
}

private val NoteSortBy.label: Int
    get() = when (this) {
        NoteSortBy.LAST_MODIFIED -> UiR.string.common_last_modified
        NoteSortBy.TITLE_ASC -> R.string.notes_title_a_z
        NoteSortBy.TITLE_DESC -> R.string.notes_title_z_a
    }

/**
 * The "+" of a tablet (a phone has the FAB). It goes last in this bar and not in the sidebar because this is the
 * closest point to the editor: from the far left, the change happens where nobody is looking. Besides, creating belongs
 * to the list, not to the filter.
 */
@Composable
private fun NewNoteButton(onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Icon(imageVector = Icons.Default.Add, contentDescription = stringResource(R.string.notes_new_note))
    }
}

@Composable
private fun LoadingNotes(room: PaddingValues) {
    Box(modifier = Modifier.fillMaxSize().padding(room), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

/** In a list although it is a single thing: without something that scrolls there is nothing to pull. */
@Composable
private fun EmptyNotes(state: NotesUiState, actions: NotesListActions, room: PaddingValues) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Box(modifier = Modifier.fillParentMaxSize().padding(room), contentAlignment = Alignment.Center) {
                EmptyNotesContent(
                    reason = state.emptyReason,
                    // The ones without a category have an empty name.
                    categoryName = state.selectedCategory.orEmpty()
                        .ifEmpty { stringResource(R.string.notes_uncategorized) },
                    onCreateNote = actions.onNewNote
                )
            }
        }
    }
}

@Composable
private fun NotesItems(state: NotesUiState, actions: NotesListActions, room: PaddingValues) {
    val firstId = state.notes.firstOrNull()?.id
    val spacing = Arrangement.spacedBy(12.dp)
    // Below, the FAB does not cover the last note.
    val padding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = room.calculateTopPadding() + 16.dp,
        bottom = room.calculateBottomPadding() + 80.dp
    )

    if (state.viewMode == NoteViewMode.GRID) {
        val gridState = rememberLazyGridState()
        StayAtTop(gridState, firstId)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            horizontalArrangement = spacing,
            verticalArrangement = spacing
        ) {
            items(items = state.notes, key = { it.id }) { note ->
                NoteGridCard(
                    note = note,
                    onClick = { actions.onNoteClick(note) },
                    onFavoriteClick = { actions.onToggleFavorite(note) }
                )
            }
        }
    } else {
        val conflictIds = remember(state.conflicts) { state.conflicts.map { it.id }.toSet() }
        val listState = rememberLazyListState()
        StayAtTop(listState, firstId)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = spacing
        ) {
            items(items = state.notes, key = { it.id }) { note ->
                SwipeableNoteCard(
                    note = note,
                    hasConflict = note.id in conflictIds,
                    hasPendingSync = note.id in state.pendingNoteIds,
                    onClick = { actions.onNoteClick(note) },
                    onFavoriteClick = { actions.onToggleFavorite(note) },
                    onEditClick = { actions.onNoteClick(note) },
                    onDeleteClick = { actions.onDeleteNote(note) },
                    onCategoryClick = { actions.onChangeCategory(note) }
                )
            }
        }
    }
}

// region Previews

@Composable
private fun PanePreview(state: NotesUiState, isExpanded: Boolean = false) {
    AppTheme {
        NotesListPaneContent(
            state = state,
            actions = NotesListActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
            isExpanded = isExpanded,
            onBackClick = if (isExpanded) null else ({}),
            showCategoryChips = !isExpanded
        )
    }
}

@ThemePreviews
@Composable
private fun NotesListPreview() = PanePreview(previewState)

@ThemePreviews
@Composable
private fun NotesGridPreview() = PanePreview(previewState.copy(viewMode = NoteViewMode.GRID))

@ThemePreviews
@Composable
private fun NoNotesPreview() = PanePreview(NotesUiState())

@ThemePreviews
@Composable
private fun LoadingNotesPreview() = PanePreview(NotesUiState(isLoading = true))

/** Without anything saved on the device. With it, the list stays and a message warns. */
@ThemePreviews
@Composable
private fun NotesErrorPreview() = PanePreview(NotesUiState(error = UiMessage.NOTES_NOT_LOADED.text()))

/** No FAB: the "+" lives in the bar. */
@Preview(device = TABLET)
@Composable
private fun NotesListTabletPreview() = PanePreview(previewState, isExpanded = true)

// endregion
