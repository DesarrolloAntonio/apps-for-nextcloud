package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.LabelOff
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteFilterKey
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NotesSyncButtons
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteCounts
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.countNotes
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.isShowing
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.SectionLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.SidebarItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done in the sidebar of Notes. */
data class NotesSidebarActions(
    val onAllNotesClick: () -> Unit,
    val onFavoritesClick: () -> Unit,
    /** An empty name is the notes without a category. */
    val onCategoryClick: (String) -> Unit,
    val onNewNote: () -> Unit,
    val onRefresh: () -> Unit,
    val onSyncClick: () -> Unit,
    val onConflictsClick: () -> Unit,
    val onToggleListStyle: () -> Unit,
)

/** The filters of the notes: beside the list on a tablet, and the entry screen in the Sidebar style of the phone. */
@Composable
fun NotesSidebarPaneContent(
    state: NotesUiState,
    actions: NotesSidebarActions,
    isExpanded: Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // On a tablet each pane blurs ITS OWN content, so the two bars would have different tones, with a visible seam in
    // the middle of the header. The sidebar has hardly any content to pass underneath, so its blur is the one turned
    // off.
    val blur = rememberBackdropBlurState(enabled = !isExpanded)
    // Not an `AppPane`: it ends above the navigation bar, and here the rows pass under it.
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackdropBlurTopBar(blur) { NotesSidebarBar(state, actions, isExpanded, onBackClick) } },
        floatingActionButton = {
            if (!isExpanded) AppCreateFab(stringResource(R.string.notes_new_note), onClick = actions.onNewNote)
        }
    ) { insets ->
        val top = insets.calculateTopPadding()
        val room = PaddingValues(top = if (blur.isSupported) top else 0.dp)
        PullToRefresh(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            room = room,
            modifier = Modifier.padding(top = if (blur.isSupported) 0.dp else top).backdropBlurSource(blur)
        ) {
            NoteFilters(state, actions, room)
        }
    }
}

@Composable
private fun NotesSidebarBar(
    state: NotesUiState,
    actions: NotesSidebarActions,
    isExpanded: Boolean,
    onBackClick: () -> Unit
) {
    AppPaneBar(
        title = stringResource(UiR.string.common_notes),
        onBackClick = onBackClick,
        actions = {
            // A tablet always has the sidebar: the style is only for the phone.
            if (!isExpanded) {
                TopBarButton(
                    icon = Icons.Default.ViewAgenda,
                    contentDescription = stringResource(R.string.notes_switch_to_compact_view),
                    onClick = actions.onToggleListStyle
                )
            }
            // Offline-first: global sync/conflict indicators live on the home/sidebar
            // (always visible on tablet, uncrowded), not buried in a category's list.
            NotesSyncButtons(state.pendingSyncCount, state.conflictCount, actions.onSyncClick, actions.onConflictsClick)
            // There is no "new category" here, on purpose: a Notes category is not an object, it is born when its name
            // is assigned to a note (see `CategoryDialog`), so an empty one is not even representable. In Bookmarks the
            // folders are real objects and can be empty, which is why its sidebar does carry a "+".
        }
    )
}

@Composable
private fun NoteFilters(state: NotesUiState, actions: NotesSidebarActions, room: PaddingValues) {
    val counts = remember(state.allNotes) { countNotes(state.allNotes) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = room.calculateTopPadding() + 16.dp,
            bottom = 16.dp
        ),
        // Tight spacing so connected-group cards visually touch.
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        quickFilters(state, counts, actions)
        categories(state, counts, actions)
        item { Spacer(modifier = Modifier.height(32.dp)) }
    }
}

private fun LazyListScope.quickFilters(state: NotesUiState, counts: NoteCounts, actions: NotesSidebarActions) {
    item { SectionLabel(stringResource(UiR.string.common_quick_access)) }
    item(key = NoteFilterKey.ALL) {
        SidebarItem(
            icon = Icons.AutoMirrored.Filled.Notes,
            label = stringResource(R.string.notes_all_notes_title_case),
            selected = state.isShowing(null),
            onClick = actions.onAllNotesClick,
            position = ListGroupPosition.Top,
            count = counts.all.takeIf { it > 0 }
        )
    }
    item(key = NoteFilterKey.FAVORITES) {
        SidebarItem(
            icon = if (state.showFavoritesOnly) Icons.Default.Star else Icons.Outlined.StarBorder,
            label = stringResource(R.string.notes_favorites),
            selected = state.showFavoritesOnly,
            onClick = actions.onFavoritesClick,
            position = ListGroupPosition.Bottom,
            count = counts.favorites.takeIf { it > 0 }
        )
    }
}

/**
 * One row for each category, and "Uncategorized" for the notes that have none, which could only be reached through
 * "All Notes" otherwise. Also when NO note has a category: it is then the only row.
 */
private fun LazyListScope.categories(state: NotesUiState, counts: NoteCounts, actions: NotesSidebarActions) {
    val hasUncategorized = counts.uncategorized > 0
    val rowCount = state.categories.size + if (hasUncategorized) 1 else 0
    if (rowCount == 0) return

    item {
        Spacer(modifier = Modifier.height(16.dp))
        SectionLabel(stringResource(R.string.notes_categories))
    }
    itemsIndexed(state.categories, key = { _, category -> NoteFilterKey.of(category) }) { index, category ->
        SidebarItem(
            icon = Icons.AutoMirrored.Filled.Label,
            label = category,
            selected = state.isShowing(category),
            onClick = { actions.onCategoryClick(category) },
            position = positionOf(index, rowCount),
            count = counts.byCategory[category]
        )
    }
    if (hasUncategorized) {
        item(key = NoteFilterKey.UNCATEGORIZED) {
            SidebarItem(
                icon = Icons.AutoMirrored.Filled.LabelOff,
                label = stringResource(R.string.notes_uncategorized),
                selected = state.isShowing(""),
                onClick = { actions.onCategoryClick("") },
                position = positionOf(rowCount - 1, rowCount),
                count = counts.uncategorized
            )
        }
    }
}

private fun positionOf(index: Int, rowCount: Int): ListGroupPosition = when {
    rowCount == 1 -> ListGroupPosition.Single
    index == 0 -> ListGroupPosition.Top
    index == rowCount - 1 -> ListGroupPosition.Bottom
    else -> ListGroupPosition.Middle
}

// region Previews

@Composable
private fun PanePreview(state: NotesUiState, isExpanded: Boolean = false) {
    AppTheme {
        NotesSidebarPaneContent(
            state = state,
            actions = NotesSidebarActions({}, {}, {}, {}, {}, {}, {}, {}),
            isExpanded = isExpanded,
            onBackClick = {}
        )
    }
}

@ThemePreviews
@Composable
private fun NotesSidebarPreview() = PanePreview(previewState)

/** Loading and failing look the same: that is told by the list. */
@ThemePreviews
@Composable
private fun NotesSidebarWithoutNotesPreview() = PanePreview(NotesUiState())

@Preview(device = TABLET)
@Composable
private fun NotesSidebarTabletPreview() =
    PanePreview(previewState.copy(selectedCategory = "Work", conflictCount = 1), isExpanded = true)

// endregion
