package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteEditorActions
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.MissingAppContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberAppMissing
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Notes, in the panes that fit (see [NotesLayout]). On a phone what is opened goes on top; on a tablet the sidebar
 * stays at the left, and the editor takes the place of the list.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun NotesAdaptiveScreen(
    viewModel: NotesViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val checkAgain = { viewModel.refresh() }
    val isChecking = state.isLoading || state.isRefreshing
    if (rememberAppMissing(state.isAppMissing, isChecking, checkAgain)) {
        MissingAppContent(
            appName = stringResource(UiR.string.common_notes),
            storeId = "notes",
            icon = Icons.AutoMirrored.Filled.StickyNote2,
            accent = ExpressiveAccent.Sage,
            isChecking = isChecking,
            onCheckAgain = checkAgain,
            onBackClick = onBackClick
        )
        return
    }
    val panes = rememberNotesPanes(state.listStyle, state.isEditing)
    val overlays = rememberSaveable(saver = NotesOverlays.Saver) { NotesOverlays() }
    val isExpanded = panes.layout == NotesLayout.TWO_PANES

    LaunchedEffect(state.isEditing) { panes.onEditingChange(state.isEditing) }
    LaunchedEffect(state.allNotes) { panes.noteToReopen(state.allNotes)?.let(viewModel::startEditing) }
    LaunchedEffect(isExpanded) { panes.dropList() }

    val listActions = notesListActions(viewModel, panes, overlays)
    val editorPane: @Composable () -> Unit = {
        NoteEditorPaneContent(state, noteEditorActions(viewModel, panes, overlays))
    }
    Box(modifier = Modifier.fillMaxSize()) {
        NavigableListDetailPaneScaffold(
            navigator = panes.navigator,
            defaultBackBehavior = BackNavigationBehavior.PopLatest,
            listPane = {
                AnimatedPane {
                    if (panes.layout == NotesLayout.COMPACT) {
                        NotesListPaneContent(state, listActions, isExpanded, onBackClick, showCategoryChips = true)
                    } else {
                        val actions = notesSidebarActions(viewModel, panes, overlays)
                        NotesSidebarPaneContent(state, actions, isExpanded, onBackClick)
                    }
                }
            },
            detailPane = {
                AnimatedPane {
                    when (panes.layout) {
                        NotesLayout.COMPACT -> editorPane()
                        // The list or the editor, depending on where one has gone: that is how the editor gets pushed
                        // on top of the list, like in the `NavigationStack` that iOS puts in the `detail` of its split
                        // view.
                        NotesLayout.TWO_PANES ->
                            if (panes.isInEditor) editorPane()
                            else NotesListPaneContent(state, listActions, isExpanded, onBackClick = null)
                        NotesLayout.SIDEBAR -> {
                            // The gesture has to clear the filter too, like the arrow.
                            val backToCategories = {
                                viewModel.selectCategory(null)
                                panes.back()
                            }
                            BackHandler(onBack = backToCategories)
                            NotesListPaneContent(state, listActions, isExpanded, backToCategories)
                        }
                    }
                }
            },
            extraPane = {
                AnimatedPane { if (panes.layout == NotesLayout.SIDEBAR) editorPane() }
            }
        )
        NotesSnackbar(state.snackbarMessage, viewModel::clearSnackbar, Modifier.align(Alignment.BottomCenter))
    }
    NotesDialogs(state, viewModel, overlays, onOpenNoteDeleted = panes::closeEditor)
}

/**
 * It lives above the panes and not in one of them: a phone composes one pane at a time, so with the editor open a host
 * in the list does not exist. The reason why a save failed would only show up later, back on the list.
 */
@Composable
private fun NotesSnackbar(message: UiText?, onShown: () -> Unit, modifier: Modifier = Modifier) {
    val hostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(message) {
        message?.let {
            hostState.showSnackbar(it.asString(resources))
            onShown()
        }
    }
    SnackbarHost(hostState = hostState, modifier = modifier)
}

@Composable
private fun notesListActions(viewModel: NotesViewModel, panes: NotesPanes, overlays: NotesOverlays) = NotesListActions(
    onQueryChange = viewModel::updateSearchQuery,
    onSortChange = viewModel::updateSortBy,
    onViewModeChange = viewModel::updateViewMode,
    onCategoryChange = viewModel::selectCategory,
    onToggleFavorites = viewModel::toggleFavoritesFilter,
    onNoteClick = { note ->
        viewModel.startEditing(note)
        panes.openEditor(note.id)
    },
    onToggleFavorite = viewModel::toggleFavorite,
    onChangeCategory = { overlays.categorizedNoteId = it.id },
    onDeleteNote = { overlays.deletedNoteId = it.id },
    onNewNote = { startNewNote(viewModel, panes) },
    onRefresh = viewModel::refresh,
    onSyncClick = viewModel::loadNotes,
    onConflictsClick = { overlays.areConflictsOpen = true },
    onToggleListStyle = viewModel::toggleListStyle
)

@Composable
private fun notesSidebarActions(viewModel: NotesViewModel, panes: NotesPanes, overlays: NotesOverlays) =
    NotesSidebarActions(
        onAllNotesClick = {
            viewModel.closeEditorBehindFilter()
            viewModel.selectCategory(null)
            panes.showList()
        },
        onFavoritesClick = {
            viewModel.closeEditorBehindFilter()
            viewModel.showFavorites(true)
            panes.showList()
        },
        onCategoryClick = { category ->
            viewModel.closeEditorBehindFilter()
            viewModel.selectCategory(category)
            panes.showList(category)
        },
        onNewNote = { startNewNote(viewModel, panes) },
        onRefresh = viewModel::refresh,
        onSyncClick = viewModel::loadNotes,
        onConflictsClick = { overlays.areConflictsOpen = true },
        onToggleListStyle = viewModel::toggleListStyle
    )

@Composable
private fun noteEditorActions(viewModel: NotesViewModel, panes: NotesPanes, overlays: NotesOverlays) =
    NoteEditorActions(
        onTitleChange = viewModel::updateEditTitle,
        onContentChange = viewModel::updateEditContent,
        onCategoryClick = { overlays.isDraftCategoryOpen = true },
        onToggleFavorite = viewModel::toggleFavorite,
        onDelete = { overlays.deletedNoteId = it.id },
        // It does not go back here: `saveNote()` launches a coroutine and returns right away, so the editor would be
        // left even if the save fails. The pane goes when the ViewModel closes the note
        // (`NotesPanes.onEditingChange`), and otherwise the editor stays with what was typed.
        onSave = viewModel::saveNote,
        // The arrow of the bar and the system back share it, so that both do the same.
        onClose = {
            viewModel.closeEditorSaving()
            panes.closeEditor()
        }
    )

private fun startNewNote(viewModel: NotesViewModel, panes: NotesPanes) {
    viewModel.startNewNote()
    panes.openEditor(noteId = null)
}

/**
 * Tapping a filter with the editor open replaces the editor with the list. Without closing it, the ViewModel would be
 * left with `isEditing = true` and the draft of a screen that is no longer there. It closes SAVING, like the back.
 */
private fun NotesViewModel.closeEditorBehindFilter() {
    if (uiState.value.isEditing) closeEditorSaving()
}

/** The style of the phone. The button is in the bar of the entry screen, whichever it is in each style. */
private fun NotesViewModel.toggleListStyle() = setNotesListStyle(
    if (uiState.value.listStyle == NotesListStyle.COMPACT) NotesListStyle.SIDEBAR else NotesListStyle.COMPACT
)
