package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.runtime.saveable.rememberSaveable
import android.os.Parcel
import androidx.activity.compose.BackHandler
import android.os.Parcelable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteEditor
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.CategoryDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.NoteConflictSheet
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.notes.R
import kotlinx.coroutines.launch

/**
 * Represents the content shown in the detail pane.
 * Must be Parcelable to work with NavigableListDetailPaneScaffold's state saving.
 */
sealed class NotesDetailPaneContent : Parcelable {

    data class NotesList(
        val category: String? = null
    ) : NotesDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(0) // Type indicator for NotesList
            parcel.writeString(category)
        }

        override fun describeContents(): Int = 0
    }

    data class NoteDetail(
        val noteId: Int
    ) : NotesDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(1) // Type indicator for NoteDetail
            parcel.writeInt(noteId)
        }

        override fun describeContents(): Int = 0
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<NotesDetailPaneContent> =
            object : Parcelable.Creator<NotesDetailPaneContent> {
                override fun createFromParcel(parcel: Parcel): NotesDetailPaneContent {
                    return when (parcel.readInt()) {
                        0 -> {
                            val category = parcel.readString()
                            NotesList(category)
                        }
                        1 -> {
                            val noteId = parcel.readInt()
                            NoteDetail(noteId)
                        }
                        else -> throw IllegalArgumentException(
                            "Unknown NotesDetailPaneContent type"
                        )
                    }
                }

                override fun newArray(size: Int): Array<NotesDetailPaneContent?> =
                    arrayOfNulls(size)
            }
    }
}

/**
 * Adaptive screen for Notes that provides a list-detail layout on tablets.
 * - Left pane: Sidebar with categories
 * - Right pane: Notes list, or note editor when a note is selected
 *
 * On phones/compact screens, Material 3 Adaptive automatically handles
 * full-screen navigation.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun NotesAdaptiveScreen(
    viewModel: NotesViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val windowAdaptiveInfo = currentWindowAdaptiveInfo()

    // EXPANDED (840dp): only a tablet in landscape or a desktop show two panes; a tablet in portrait (~800dp) stays
    // in one.
    val isExpanded = windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
    )

    // The default directive is what is wanted: one pane in compact and two in expanded (sidebar + list, with the
    // editor pushed on top of the list, like iOS's `NotesSplitView`).
    val directive = calculatePaneScaffoldDirective(windowAdaptiveInfo)

    val navigator = rememberListDetailPaneScaffoldNavigator<NotesDetailPaneContent>(
        scaffoldDirective = directive
    )
    val scope = rememberCoroutineScope()

    // Go back only once the save has worked. `saveNote()` launches a coroutine and returns right away: navigating
    // from the button would leave the editor even if the save fails.
    //
    // The ViewModel only sets `isEditing = false` when it works, so that transition is the reliable "saved" signal.
    // Otherwise the editor stays open with what was typed.
    var awaitingSaveResult by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.isEditing) {
        if (awaitingSaveResult && !uiState.isEditing) {
            awaitingSaveResult = false
            // `PopLatest`, for the same reason as in `closeEditor`.
            navigator.navigateBack(BackNavigationBehavior.PopLatest)
        }
    }
    // The navigator restores its destination after a process death, but the ViewModel comes back with
    // `isEditing = false`: without this the editor pane would be restored without an editor.
    //
    // Once per composition (`remember` and not `rememberSaveable`: after a process death it has to be `false` again)
    // and only if nothing is being edited, so as not to fight with the back navigation that a save triggers.
    var hasRestoredEditor by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.allNotes) {
        if (hasRestoredEditor) return@LaunchedEffect
        if (uiState.isEditing) {
            hasRestoredEditor = true
            return@LaunchedEffect
        }
        val restored = navigator.currentDestination?.contentKey as? NotesDetailPaneContent.NoteDetail
            ?: return@LaunchedEffect
        // Wait for Room to have emitted: with an empty list we cannot yet know whether the note
        // exists, and giving it up for lost here would close the editor of a note that does exist.
        if (uiState.allNotes.isEmpty()) return@LaunchedEffect
        hasRestoredEditor = true
        val note = uiState.allNotes.firstOrNull { it.id == restored.noteId }
        if (note != null) {
            viewModel.startEditing(note)
        } else {
            // The note no longer exists (deleted elsewhere), or it was a new one (`noteId = -1`) whose draft died
            // with the process. Back to the list.
            navigator.navigateBack(BackNavigationBehavior.PopLatest)
        }
    }

    // When the ViewModel closes the editor because the note was deleted on the server, the scaffold has to leave the
    // NoteDetail destination too, or the pane would stay empty. Only on the editing → not editing transition (the
    // restoration above already goes back when the note does not exist) and never after a save, which
    // `awaitingSaveResult` handles.
    var wasEditing by remember { mutableStateOf(uiState.isEditing) }
    LaunchedEffect(uiState.isEditing, uiState.allNotes) {
        val justClosed = wasEditing && !uiState.isEditing
        wasEditing = uiState.isEditing
        if (!justClosed || awaitingSaveResult) return@LaunchedEffect
        // And only when THIS closed it: our own delete already navigates in `onConfirm`.
        if (uiState.snackbarMessage != UiMessage.NOTE_DELETED_ON_SERVER.text()) return@LaunchedEffect
        if (navigator.currentDestination?.contentKey !is NotesDetailPaneContent.NoteDetail) return@LaunchedEffect
        navigator.navigateBack(BackNavigationBehavior.PopLatest)
    }

    // On tablet the detail pane ALWAYS starts on the notes list, never on an editor.
    // Without this the detail comes out empty until you tap something in the sidebar.
    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            // With a single pane that destination is redundant (in Compact style the detail pane is the EDITOR), and
            // leaving it set would draw "Select a note" full screen on top of the list.
            if (navigator.currentDestination?.contentKey is NotesDetailPaneContent.NotesList) {
                navigator.navigateBack(BackNavigationBehavior.PopLatest)
            }
            return@LaunchedEffect
        }
        if (navigator.currentDestination?.contentKey == null) {
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Detail,
                NotesDetailPaneContent.NotesList()
            )
        }
    }

    // The SnackbarHost lives here and not in a pane: a phone composes one pane at a time, so with the editor open a
    // host in the list pane does not exist. The reason why a save failed would only show up later, back on the list.
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message.asString(resources))
            viewModel.clearSnackbar()
        }
    }

    // Dialog state
    var noteToDelete by remember { mutableStateOf<Note?>(null) }
    var showConflicts by remember { mutableStateOf(false) }

    // Close the conflict tray once every conflict has been resolved.
    LaunchedEffect(uiState.conflictCount) {
        if (uiState.conflictCount == 0) showConflicts = false
    }
    // From the editor it changes the draft; from the list, the note, without opening it.
    var showEditorCategories by rememberSaveable { mutableStateOf(false) }
    var noteToCategorize by remember { mutableStateOf<Note?>(null) }

    // "Notes view style": on a phone the user picks Compact (one screen, with the categories as chips) or Sidebar
    // (categories screen → list), and it is saved in the settings. A tablet always has the sidebar, so the setting
    // only applies when NOT expanded.
    val useCompactStyle = !isExpanded && uiState.listStyle == NotesListStyle.COMPACT

    // Flip the persisted style (phone only). The toggle lives in the Notes top bar, on
    // whichever screen is the entry point for the current style.
    val onToggleListStyle: () -> Unit = {
        viewModel.setNotesListStyle(
            if (uiState.listStyle == NotesListStyle.COMPACT) NotesListStyle.SIDEBAR
            else NotesListStyle.COMPACT
        )
    }
    // Where the editor lives. On a tablet and in Compact it goes in `Detail`.
    //
    // In the phone Sidebar style it has to be `Extra`: with a single pane in view, navigating to `Detail` while
    // already in `Detail` does not stack, it REPLACES, and the editor's back would skip the list and land on the
    // sidebar. With distinct roles (List → Detail → Extra) each step is a real history entry.
    val editorInDetail = isExpanded || useCompactStyle
    val editorRole = if (editorInDetail) {
        ListDetailPaneScaffoldRole.Detail
    } else {
        ListDetailPaneScaffoldRole.Extra
    }

    // Starts a blank note and opens the editor. Shared by the "+" and the button of the empty state.
    val startNewNote: () -> Unit = {
        viewModel.startNewNote()
        scope.launch {
            navigator.navigateTo(
                editorRole,
                NotesDetailPaneContent.NoteDetail(noteId = -1)
            )
        }
    }

    // Leaves the editor saving. The bar arrow and the system back share it, so that both do the same.
    val closeEditor: () -> Unit = {
        awaitingSaveResult = false
        viewModel.closeEditorSaving()
        // `PopLatest`: the default `navigateBack()` is `PopUntilScaffoldValueChange`, and with two panes the list and
        // the editor have the same scaffold value. It would find nothing to pop and empty the history, leaving the
        // pane without a destination when the window goes back to a single pane.
        scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) }
    }

    // The editor. `editorRole` says which pane it goes in.
    val editorPane: @Composable () -> Unit = {
        if (uiState.isEditing) {
            // Without this the scaffold takes the system back and leaves without telling the ViewModel, which is the
            // one that saves.
            BackHandler { closeEditor() }
            // `editingNoteId` says what is being edited, and not `selectedNote`, which is the row highlighted in the
            // list: tapping a category or the favorites filter clears it, and the editor of an existing note would
            // turn into a "New Note" without its star and trash buttons.
            val editedNote = uiState.editingNoteId?.let { id ->
                uiState.allNotes.firstOrNull { it.id == id }
            }
            key(uiState.editorSession) { NoteEditor(
                title = uiState.editTitle,
                content = uiState.editContent,
                textVersion = uiState.editorTextVersion,
                category = uiState.editCategory,
                modified = editedNote?.modified ?: 0L,
                isFavorite = editedNote?.favorite ?: false,
                isNewNote = uiState.editingNoteId == null,
                readOnly = editedNote?.readonly == true,
                onTitleChange = viewModel::updateEditTitle,
                onContentChange = viewModel::updateEditContent,
                onCategoryClick = { showEditorCategories = true },
                onSave = {
                    // The way back is triggered by the LaunchedEffect above, and ONLY if the
                    // save finishes well.
                    awaitingSaveResult = true
                    viewModel.saveNote()
                },
                // The back arrow SAVES (`closeEditorSaving`), it does not discard. See the KDoc of
                // `NoteEditor.onClose`.
                onClose = closeEditor,
                onToggleFavorite = editedNote?.let { note ->
                    { viewModel.toggleFavorite(note) }
                },
                onDelete = editedNote?.let { note ->
                    { noteToDelete = note }
                },
                // The editor is always pushed, also on a tablet, so there is always somewhere to go back to.
            ) }
        } else {
            // Safety net for getting here without an editor (the state arrives a frame late, the note was deleted
            // from another device): a blank pane is indistinguishable from a broken app.
            EmptyNotesDetailPane()
        }
    }

    // The notes list, reused by the List pane (the entry screen in Compact, with chips) and by the Detail pane (no
    // chips: the sidebar filters instead).
    val notesListPane: @Composable (showChips: Boolean, backHandler: (() -> Unit)?) -> Unit =
        { showChips, backHandler ->
            NotesListPaneContent(
                notes = uiState.notes,
                conflictNoteIds = remember(uiState.conflicts) {
                    uiState.conflicts.map { it.id }.toSet()
                },
                pendingNoteIds = uiState.pendingNoteIds,
                searchQuery = uiState.searchQuery,
                selectedCategory = uiState.selectedCategory,
                showFavoritesOnly = uiState.showFavoritesOnly,
                isLoading = uiState.isLoading,
                isRefreshing = uiState.isRefreshing,
                error = uiState.error?.asString(),
                categories = uiState.categories,
                sortBy = uiState.sortBy,
                viewMode = uiState.viewMode,
                isExpanded = isExpanded,
                onSearchQueryChange = viewModel::updateSearchQuery,
                onSortByChange = viewModel::updateSortBy,
                onViewModeChange = viewModel::updateViewMode,
                onNoteClick = { note ->
                    viewModel.startEditing(note)
                    scope.launch {
                        navigator.navigateTo(
                            editorRole,
                            NotesDetailPaneContent.NoteDetail(note.id)
                        )
                    }
                },
                onFavoriteClick = { viewModel.toggleFavorite(it) },
                onDeleteClick = { noteToDelete = it },
                onCategoryClick = { noteToCategorize = it },
                onNewNote = startNewNote,
                onRefresh = { viewModel.refresh() },
                onBackClick = backHandler,
                showCategoryChips = showChips,
                uncategorizedCount = uiState.allNotes.count { it.category.isBlank() },
                onSelectCategory = { viewModel.selectCategory(it) },
                onToggleFavorites = { viewModel.toggleFavoritesFilter() },
                pendingSyncCount = uiState.pendingSyncCount,
                conflictCount = uiState.conflictCount,
                onSyncClick = { viewModel.loadNotes() },
                onConflictsClick = { showConflicts = true },
                // In Compact this list is the entry screen → offer the "switch to Sidebar"
                // toggle. Null in the tablet Detail pane (showChips = false) so it hides.
                onToggleListStyle = if (showChips) onToggleListStyle else null
            )
        }

    Box(modifier = Modifier.fillMaxSize()) {
    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopLatest,
        listPane = {
            AnimatedPane {
                if (useCompactStyle) {
                    // Compact (phone / single-pane): the notes list + chips IS the entry
                    // screen. Back exits Notes to Home; there is no separate categories pane.
                    notesListPane(true, onBackClick)
                } else {
                    NotesSidebarPaneContent(
                        categories = uiState.categories,
                        selectedCategory = uiState.selectedCategory,
                        showFavoritesOnly = uiState.showFavoritesOnly,
                        notes = uiState.allNotes,
                        isExpanded = isExpanded,
                        // Tapping a filter with the editor open replaces the editor with the list. Without closing
                        // it, the ViewModel would be left with `isEditing = true` and the draft of a screen that is
                        // no longer there. It closes SAVING, like the back.
                        onAllNotesClick = {
                            if (uiState.isEditing) viewModel.closeEditorSaving()
                            viewModel.selectCategory(null)
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    NotesDetailPaneContent.NotesList()
                                )
                            }
                        },
                        onFavoritesClick = {
                            if (uiState.isEditing) viewModel.closeEditorSaving()
                            viewModel.showFavorites(true)
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    NotesDetailPaneContent.NotesList()
                                )
                            }
                        },
                        onCategoryClick = { category ->
                            if (uiState.isEditing) viewModel.closeEditorSaving()
                            viewModel.selectCategory(category)
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    NotesDetailPaneContent.NotesList(category = category)
                                )
                            }
                        },
                        onNewNote = startNewNote,
                        onBackClick = onBackClick,
                        pendingSyncCount = uiState.pendingSyncCount,
                        conflictCount = uiState.conflictCount,
                        onSyncClick = { viewModel.loadNotes() },
                        onConflictsClick = { showConflicts = true },
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = { viewModel.refresh() },
                        // Phone Sidebar entry → offer "switch to Compact". Hidden on tablet
                        // (the setting is phone-only; tablet always goes in two panes)
                        onToggleListStyle = if (!isExpanded) onToggleListStyle else null
                    )
                }
            }
        },
        detailPane = {
            AnimatedPane {
                if (useCompactStyle) {
                    // Compact: the editor lives here (one hop from the list).
                    editorPane()
                } else {
                    // On a tablet this pane is the list or the editor, depending on where the scaffold navigated:
                    // that is how the editor gets pushed on top of the list, like in the `NavigationStack` that iOS
                    // puts in the `detail` of its split view. Not on the phone, where the editor goes in `Extra` (see
                    // `editorRole`).
                    val onDetail = isExpanded &&
                        navigator.currentDestination?.contentKey is NotesDetailPaneContent.NoteDetail
                    if (onDetail) {
                        editorPane()
                    } else {
                        // The list filtered by the sidebar (no chips). On tablet the two
                        // panes coexist, so there is no back; on the phone there is.
                        val backToCategories = {
                            viewModel.selectCategory(null)
                            scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) }
                            Unit
                        }
                        // The gesture has to clear the filter too, like the arrow.
                        if (!isExpanded) BackHandler(onBack = backToCategories)
                        notesListPane(false, backToCategories.takeIf { !isExpanded })
                    }
                }
            }
        },
        extraPane = {
            AnimatedPane {
                // Only the phone Sidebar style: there the editor needs its own role so that
                // back returns to the category list and not to the sidebar.
                if (!editorInDetail) editorPane()
            }
        }
    )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Dialogs
    noteToDelete?.let { note ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.notes_delete_note_question),
            // Not "permanently": Nextcloud sends the note to the Files trash, and from there it can be recovered.
            text = stringResource(
                R.string.notes_will_be_moved_to_the_servers_trash,
                note.title.ifBlank { stringResource(R.string.notes_untitled) }
            ),
            onDismiss = { noteToDelete = null },
            onConfirm = {
                // Deleting the open note closes the editor in the ViewModel, and the scaffold has to leave the
                // NoteDetail destination too, or its pane would stay empty. When another one is deleted from the
                // list, nothing has to move.
                val closedTheEditor = uiState.editingNoteId == note.id
                viewModel.deleteNote(note.id)
                noteToDelete = null
                if (closedTheEditor) scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) }
            },
            textMaxLines = 3
        )
    }

    if (showEditorCategories) {
        CategoryDialog(
            currentCategory = uiState.editCategory,
            existingCategories = uiState.categories,
            onCategorySelected = { category ->
                viewModel.updateEditCategory(category)
                showEditorCategories = false
            },
            onDismiss = { showEditorCategories = false }
        )
    }

    noteToCategorize?.let { note ->
        CategoryDialog(
            currentCategory = note.category,
            existingCategories = uiState.categories,
            onCategorySelected = { category ->
                viewModel.setCategory(note, category)
                noteToCategorize = null
            },
            onDismiss = { noteToCategorize = null }
        )
    }

    // Conflict resolution tray
    if (showConflicts && uiState.conflicts.isNotEmpty()) {
        NoteConflictSheet(
            conflicts = uiState.conflicts,
            onResolve = viewModel::resolveConflict,
            resolvingId = uiState.resolvingConflictId,
            resolveError = uiState.resolveConflictError?.asString(),
            onDismiss = { showConflicts = false }
        )
    }
}
