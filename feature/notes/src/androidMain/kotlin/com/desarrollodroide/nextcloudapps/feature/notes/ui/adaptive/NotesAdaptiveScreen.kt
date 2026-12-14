package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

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
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteEditor
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.CategoryDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.DeleteNoteDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.NoteConflictSheet
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.model.notes.Note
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

    // EXPANDED (840dp): only tablet landscape / desktop go multi-pane; tablet
    // portrait (~800dp) stays single-pane (no 3-pane layout, no auto-jump to detail).
    val isExpanded = windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
    )

    // TWO panes on tablet (sidebar + list), with the editor PUSHED on top of
    // the list, the same as iOS's `NotesSplitView`.
    //
    // This used to force `maxHorizontalPartitions = 3` to imitate a three-column split view
    // that no longer exists on iOS: it was removed there because on a portrait iPad three
    // columns do not fit in 820 pt and the system hid the sidebar on its own. The rest of the
    // app (Deck, News, Bookmarks) always had two, so Notes was the only one that differed on
    // both platforms. Without the override, `calculatePaneScaffoldDirective` already gives 2 partitions in
    // expanded and 1 in compact, which is exactly what is wanted.
    val directive = calculatePaneScaffoldDirective(windowAdaptiveInfo)

    val navigator = rememberListDetailPaneScaffoldNavigator<NotesDetailPaneContent>(
        scaffoldDirective = directive
    )
    val scope = rememberCoroutineScope()

    // The first note is NOT preselected anymore when entering on a tablet.
    //
    // That existed because with three columns the third (the editor) stayed blank right
    // after entering, and an empty pane looks like a broken app. With two columns there is no third: the detail
    // IS the list, and the editor only appears when you pick a note, like on iOS, where the
    // split view's `detail` starts on `NotesListView` without opening anything.
    //
    // This makes "on category change, jump to the first note" pointless:
    // there is no editor to reposition, changing category simply changes the list.

    // Do not navigate back until saving has finished SUCCESSFULLY.
    //
    // `saveNote()` launches a coroutine and returns right away, so `navigateBack()` used to be called
    // blindly: if saving failed (read-only note, empty title, server down) the user was already
    // out of the editor and the draft was lost. The error was only written to
    // `snackbarMessage`, which also was not drawn on Android at the time: it was lost silently.
    //
    // The VM only sets `isEditing = false` in the success branch, so that transition is the reliable
    // "saved" signal. On the error path `isEditing` stays true and the editor stays
    // open with what was typed, which is exactly what is wanted.
    var awaitingSaveResult by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.isEditing) {
        if (awaitingSaveResult && !uiState.isEditing) {
            awaitingSaveResult = false
            // The editor is also pushed on tablet, so saving always goes back
            // (before, on expanded it stayed fixed in the third column and there was nowhere to go back to).
            // `PopLatest`, for the same reason as in `closeEditor`.
            navigator.navigateBack(BackNavigationBehavior.PopLatest)
        }
    }
    // The scaffold stores its destination, the ViewModel does not.
    //
    // `NotesDetailPaneContent.NoteDetail` is Parcelable and the navigator restores it as is after
    // a process death (Android kills the app as soon as it goes to the background with low RAM).
    // The ViewModel, on the other hand, comes back from zero with `isEditing = false`, so the user landed
    // on the editor pane WITHOUT an editor: a blank pane that could only be left with the back button.
    // The `noteId` was stored there all along; simply nobody read it.
    //
    // It is done once per composition (`remember`, NOT `rememberSaveable`: after process death
    // it has to be `false` again or it would restore nothing) and only if NOT editing,
    // so as not to fight with the back navigation that a successful save triggers.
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
            // The note no longer exists (deleted elsewhere), or it was a new unsaved note
            // (`noteId = -1`) whose draft died with the process. Back to the list.
            // Also on tablet, where the editor is no longer a fixed column.
            navigator.navigateBack()
        }
    }

    // If the ViewModel closes the editor because the note was deleted on the server,
    // the scaffold stayed on the NoteDetail destination (empty pane). Go back to the list. Our own
    // delete already navigates in `onConfirm`, so by then the destination is no longer NoteDetail.
    // Only on the editing → not editing transition (the restoration above already goes back by itself
    // when the note does not exist, and we do not want two "backs"), and never after a save (that is
    // handled by `awaitingSaveResult`).
    var wasEditing by remember { mutableStateOf(uiState.isEditing) }
    LaunchedEffect(uiState.isEditing, uiState.allNotes) {
        val justClosed = wasEditing && !uiState.isEditing
        wasEditing = uiState.isEditing
        if (!justClosed || awaitingSaveResult) return@LaunchedEffect
        // And only when THIS closed it: our own delete already navigates in `onConfirm`.
        if (uiState.snackbarMessage != NotesViewModel.NOTE_DELETED_ON_SERVER) return@LaunchedEffect
        val openDetail = navigator.currentDestination?.contentKey as? NotesDetailPaneContent.NoteDetail
            ?: return@LaunchedEffect
        if (openDetail.noteId > 0 && uiState.allNotes.isNotEmpty() &&
            uiState.allNotes.none { it.id == openDetail.noteId }
        ) {
            navigator.navigateBack(BackNavigationBehavior.PopLatest)
        }
    }

    // On tablet the detail pane ALWAYS starts on the notes list, never on an editor.
    // Without this the detail comes out empty until you tap something in the sidebar.
    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            // When going back to a pane that destination is redundant (in Compact style the detail pane
            // is the EDITOR), and leaving it set drew "Select a note" full screen
            // on top of the list.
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

    // The SnackbarHost lives HERE, not inside a pane.
    //
    // It used to be only in `NotesContentPaneContent`, that is, in the LIST pane. On the phone the
    // scaffold composes one pane at a time, so with the editor open that host does not exist: the
    // messages from `saveNote` on its error branch (exactly the ones that motivated `errorMessage`, the
    // "423 Locked") were not drawn. And since nobody called
    // `onSnackbarShown`, the message stayed in the state and popped up LATER, when going back to the
    // list, detached from what caused it.
    //
    // Saving fails leaving `isEditing = true` on purpose, so the user
    // stayed in the editor looking at a screen that said absolutely nothing.
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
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
    // The category dialog is shared by two triggers: from the editor it only
    // stages the category (persisted later by the editor's Save), from the list
    // it must save immediately — this flag records which flow opened it.
    var saveCategoryOnPick by remember { mutableStateOf(false) }

    // "Notes view style": on phone the user picks Compact (chips list, one screen) vs
    // Sidebar (categories screen → list); persisted in settings (uiState.listStyle,
    // default Compact). Tablet always uses the 3-pane sidebar layout, so the setting only
    // applies when NOT expanded. In Compact the editor lives in the Detail pane (one hop
    // from the list); on tablet it is pushed on top of the list.
    val useCompactStyle = !isExpanded && uiState.listStyle == NotesListStyle.COMPACT

    // Flip the persisted style (phone only). The toggle lives in the Notes top bar, on
    // whichever screen is the entry point for the current style.
    val onToggleListStyle: () -> Unit = {
        viewModel.setNotesListStyle(
            if (uiState.listStyle == NotesListStyle.COMPACT) NotesListStyle.SIDEBAR
            else NotesListStyle.COMPACT
        )
    }
    // Where the editor lives.
    //
    // On tablet (two panes in view) and in Compact it goes in `Detail`. In the phone SIDEBAR
    // style it has to stay in `Extra`, and this is not a whim: with a single pane in view,
    // navigating to `Detail` while ALREADY in `Detail` does not stack, it REPLACES. The result was
    // that the editor's back skipped the category list and landed on the sidebar.
    // With distinct roles (List → Detail → Extra) each step is a real history entry.
    val editorInDetail = isExpanded || useCompactStyle
    val editorRole = if (editorInDetail) {
        ListDetailPaneScaffoldRole.Detail
    } else {
        ListDetailPaneScaffoldRole.Extra
    }

    // Shared "new note" action — used by the top-bar button (Boards-style) and the
    // empty-state CTA. Starts a blank note and opens the editor pane.
    val startNewNote: () -> Unit = {
        viewModel.startNewNote()
        scope.launch {
            navigator.navigateTo(
                editorRole,
                NotesDetailPaneContent.NoteDetail(noteId = -1)
            )
        }
    }

    // Leave the editor saving. Shared by the bar arrow and the system back, which
    // used to do different things: the arrow called `cancelEditing()` (threw the draft away) and the
    // gesture was captured by the scaffold without telling the ViewModel (it kept it). One single path.
    val closeEditor: () -> Unit = {
        awaitingSaveResult = false
        viewModel.closeEditorSaving()
        // `PopLatest`. The default `navigateBack()` is `PopUntilScaffoldValueChange` and
        // with two panes the list and the editor are worth the same, so it found nothing to pop and
        // emptied the history, leaving the pane without a destination when going back to a pane.
        scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) }
    }

    // The editor content. Always in the detail pane.
    val editorPane: @Composable () -> Unit = {
        if (uiState.isEditing) {
            // The system back has to save just like the arrow; otherwise the same gesture
            // does one thing or another depending on where you do it.
            BackHandler { closeEditor() }
            // Who is being edited is told by `editingNoteId`, not
            // `selectedNote`. `selectedNote` is also "which row is highlighted in the list", and
            // selectCategory/toggleFavoritesFilter set it to null: normal clicks on the tablet,
            // where the sidebar is in view AT THE SAME TIME as the editor. With that, the editor of
            // an existing note started announcing itself as "New Note" and **lost the star and
            // trash buttons** mid-typing. Saving already branched correctly; what
            // was missing was for the screen to tell the same story.
            val editedNote = uiState.editingNoteId?.let { id ->
                uiState.allNotes.firstOrNull { it.id == id }
            }
            NoteEditor(
                title = uiState.editTitle,
                content = uiState.editContent,
                category = uiState.editCategory,
                modified = editedNote?.modified ?: 0L,
                isFavorite = editedNote?.favorite ?: false,
                isNewNote = uiState.editingNoteId == null,
                readOnly = editedNote?.readonly == true,
                onTitleChange = viewModel::updateEditTitle,
                onContentChange = viewModel::updateEditContent,
                onCategoryClick = {
                    saveCategoryOnPick = false
                    viewModel.showCategoryDialog(true)
                },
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
                // The editor is always pushed, also on tablet, so there is always somewhere
                // to go back to. Before, on expanded it was a fixed column and the arrow was unnecessary.
                showBackButton = true
            )
        } else {
            // Safety net: if for whatever reason we get here without an editor (the state
            // arrives a frame late, the note was deleted from another device, a restoration that
            // did not add up) the empty state is drawn. This branch used to not exist outside tablet and the
            // pane stayed literally blank, which is indistinguishable from a broken app.
            EmptyNotesDetailPane()
        }
    }

    // The notes list itself, reused by the List pane (Compact entry screen, with chips)
    // and the Detail pane (tablet 3-pane, no chips — the sidebar filters instead).
    val notesListPane: @Composable (showChips: Boolean, backHandler: (() -> Unit)?) -> Unit =
        { showChips, backHandler ->
            NotesContentPaneContent(
                notes = uiState.notes,
                conflictNoteIds = remember(uiState.conflicts) {
                    uiState.conflicts.map { it.id }.toSet()
                },
                pendingNoteIds = uiState.pendingNoteIds,
                selectedNote = uiState.selectedNote,
                searchQuery = uiState.searchQuery,
                selectedCategory = uiState.selectedCategory,
                showFavoritesOnly = uiState.showFavoritesOnly,
                isLoading = uiState.isLoading,
                isRefreshing = uiState.isRefreshing,
                error = uiState.error,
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
                onCategoryClick = { note ->
                    // Stage the note for editing so the picked category is
                    // persisted via saveNote (selectNote alone discarded it).
                    viewModel.startEditing(note)
                    saveCategoryOnPick = true
                    viewModel.showCategoryDialog(true)
                },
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
                        // Tapping a filter with the editor open REPLACES the detail pane with
                        // the list (with two panes, not three: the editor does not stay
                        // beside it). If the editor is not closed, the ViewModel is left with
                        // `isEditing = true` and a draft hanging from a screen that is no longer there.
                        // It is closed SAVING, like the back.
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
                            viewModel.toggleFavoritesFilter()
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
                    // On TABLET this pane is the list OR the editor, depending on where the
                    // scaffold navigated: that is what makes the editor get pushed on top of the
                    // list instead of taking a third column, the twin of the `NavigationStack`
                    // that iOS puts in the `detail` of its split view. Not on the phone, where the
                    // editor goes in `Extra` (see `editorRole`).
                    val onDetail = isExpanded &&
                        navigator.currentDestination?.contentKey is NotesDetailPaneContent.NoteDetail
                    if (onDetail) {
                        editorPane()
                    } else {
                        // The list filtered by the sidebar (no chips). On tablet the two
                        // panes coexist, so there is no back; on the phone there is.
                        notesListPane(false, if (isExpanded) null else {
                            {
                                viewModel.selectCategory(null)
                                scope.launch { navigator.navigateBack() }
                            }
                        })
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
        DeleteNoteDialog(
            noteTitle = note.title,
            onConfirm = {
                // Deleting from INSIDE the editor closes the editor in the ViewModel, but the scaffold
                // stayed planted on the NoteDetail destination: the empty pane of the safety net was left,
                // indistinguishable from a broken app, and you had to press back
                // by hand. It only goes back if what was deleted was what was open: from the list of the
                // tablet ANOTHER note is deleted and nothing has to move there.
                val closedTheEditor = uiState.editingNoteId == note.id
                viewModel.deleteNote(note.id)
                noteToDelete = null
                if (closedTheEditor) scope.launch { navigator.navigateBack() }
            },
            onDismiss = { noteToDelete = null }
        )
    }

    if (uiState.showCategoryDialog) {
        CategoryDialog(
            currentCategory = uiState.editCategory,
            existingCategories = uiState.categories,
            onCategorySelected = { category ->
                viewModel.updateEditCategory(category)
                if (saveCategoryOnPick) {
                    viewModel.saveNote()
                }
                viewModel.showCategoryDialog(false)
            },
            onDismiss = { viewModel.showCategoryDialog(false) }
        )
    }

    // Conflict resolution tray
    if (showConflicts && uiState.conflicts.isNotEmpty()) {
        NoteConflictSheet(
            conflicts = uiState.conflicts,
            onResolve = viewModel::resolveConflict,
            resolvingId = uiState.resolvingConflictId,
            resolveError = uiState.resolveConflictError,
            onDismiss = { showConflicts = false }
        )
    }
}
