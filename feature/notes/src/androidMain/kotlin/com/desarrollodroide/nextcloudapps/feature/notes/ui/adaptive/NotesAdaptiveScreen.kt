package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import android.os.Parcel
import android.os.Parcelable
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
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteEditor
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.CategoryDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.DeleteNoteDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.NoteConflictSheet
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ClearFocusOnEntry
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

    // 3-pane layout on tablet expanded: sidebar (categories) + list (notes) + extra (editor).
    // maxHorizontalPartitions = 3 matches iOS NavigationSplitView's three-column setup.
    // On compact / phone it stays at 1 partition and panes navigate forward like usual.
    val baseDirective = calculatePaneScaffoldDirective(windowAdaptiveInfo)
    val directive = if (isExpanded) {
        PaneScaffoldDirective(
            maxHorizontalPartitions = 3,
            horizontalPartitionSpacerSize = baseDirective.horizontalPartitionSpacerSize,
            maxVerticalPartitions = baseDirective.maxVerticalPartitions,
            verticalPartitionSpacerSize = baseDirective.verticalPartitionSpacerSize,
            defaultPanePreferredWidth = baseDirective.defaultPanePreferredWidth,
            excludedBounds = baseDirective.excludedBounds
        )
    } else {
        baseDirective
    }

    val navigator = rememberListDetailPaneScaffoldNavigator<NotesDetailPaneContent>(
        scaffoldDirective = directive
    )
    val scope = rememberCoroutineScope()

    // Keyboard guard: panes pre-compose on phones, so a pane-level clear fires
    // while still hidden and the search field grabs focus when the user
    // navigates into the pane. Re-clear on every pane change instead.
    ClearFocusOnEntry(key = navigator.currentDestination)

    // Auto-open on tablet 3-pane (expanded): show the notes list in the Detail
    // pane AND preselect the first note so the editor (Extra) pane isn't empty
    // on entry. One-shot per entry; won't override a real user selection.
    // Single-pane (phone / tablet portrait) stays list-first — no auto-open.
    var hasAutoOpenedNote by remember { mutableStateOf(false) }
    LaunchedEffect(isExpanded, uiState.notes) {
        if (!isExpanded) return@LaunchedEffect
        // Note: do NOT gate on uiState.isLoading — notes come from the Room
        // cache instantly, while isLoading stays true during the background
        // network sync (~2s). Waiting on it delays the auto-select noticeably.
        // Establish the notes-list pane once.
        if (navigator.currentDestination?.contentKey == null) {
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Detail,
                NotesDetailPaneContent.NotesList()
            )
        }
        // Preselect the first note (one-shot) once the list has content.
        if (!hasAutoOpenedNote && uiState.selectedNote == null) {
            uiState.notes.firstOrNull()?.let { firstNote ->
                hasAutoOpenedNote = true
                viewModel.startEditing(firstNote)
                navigator.navigateTo(
                    ListDetailPaneScaffoldRole.Extra,
                    NotesDetailPaneContent.NoteDetail(firstNote.id)
                )
            }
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

    // Shared "new note" action — used by the sidebar top-bar button (Boards-style)
    // and the empty-state CTA. Starts a blank note and opens the editor pane.
    val startNewNote: () -> Unit = {
        viewModel.startNewNote()
        scope.launch {
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Extra,
                NotesDetailPaneContent.NoteDetail(noteId = -1)
            )
        }
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopLatest,
        listPane = {
            AnimatedPane {
                NotesSidebarPaneContent(
                    categories = uiState.categories,
                    selectedCategory = uiState.selectedCategory,
                    showFavoritesOnly = uiState.showFavoritesOnly,
                    notes = uiState.allNotes,
                    isExpanded = isExpanded,
                    onAllNotesClick = {
                        viewModel.selectCategory(null)
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                NotesDetailPaneContent.NotesList()
                            )
                        }
                    },
                    onFavoritesClick = {
                        viewModel.toggleFavoritesFilter()
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                NotesDetailPaneContent.NotesList()
                            )
                        }
                    },
                    onCategoryClick = { category ->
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
                    onRefresh = { viewModel.refresh() }
                )
            }
        },
        detailPane = {
            AnimatedPane {
                NotesContentPaneContent(
                    notes = uiState.notes,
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
                                ListDetailPaneScaffoldRole.Extra,
                                NotesDetailPaneContent.NoteDetail(note.id)
                            )
                        }
                    },
                    onFavoriteClick = { viewModel.toggleFavorite(it) },
                    onDeleteClick = { noteToDelete = it },
                    onCategoryClick = { note ->
                        // Stage the note for editing so the picked category is
                        // persisted via saveNote (selectNote alone discarded it — A8).
                        viewModel.startEditing(note)
                        saveCategoryOnPick = true
                        viewModel.showCategoryDialog(true)
                    },
                    onNewNote = startNewNote,
                    onRefresh = { viewModel.refresh() },
                    onBackClick = if (isExpanded) null else {
                        {
                            viewModel.selectCategory(null)
                            scope.launch { navigator.navigateBack() }
                        }
                    }
                )
            }
        },
        extraPane = {
            AnimatedPane {
                if (uiState.isEditing) {
                    NoteEditor(
                        title = uiState.editTitle,
                        content = uiState.editContent,
                        category = uiState.editCategory,
                        isFavorite = uiState.selectedNote?.favorite ?: false,
                        isNewNote = uiState.selectedNote == null,
                        onTitleChange = viewModel::updateEditTitle,
                        onContentChange = viewModel::updateEditContent,
                        onCategoryClick = {
                            saveCategoryOnPick = false
                            viewModel.showCategoryDialog(true)
                        },
                        onSave = {
                            viewModel.saveNote()
                            // On compact, return to the notes list after saving.
                            // On expanded, the editor stays visible and just exits edit mode.
                            if (!isExpanded) {
                                scope.launch { navigator.navigateBack() }
                            }
                        },
                        onCancel = {
                            viewModel.cancelEditing()
                            if (!isExpanded) {
                                scope.launch { navigator.navigateBack() }
                            }
                        },
                        onToggleFavorite = uiState.selectedNote?.let { note ->
                            { viewModel.toggleFavorite(note) }
                        },
                        onDelete = uiState.selectedNote?.let { note ->
                            { noteToDelete = note }
                        },
                        // In the 3-pane tablet layout the editor is always visible,
                        // so there is nothing to navigate back from.
                        showBackButton = !isExpanded
                    )
                } else if (isExpanded) {
                    EmptyNotesDetailPane()
                }
            }
        }
    )

    // Dialogs
    noteToDelete?.let { note ->
        DeleteNoteDialog(
            noteTitle = note.title,
            onConfirm = {
                viewModel.deleteNote(note.id)
                noteToDelete = null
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

    // Conflict resolution tray (offline-first F2)
    if (showConflicts && uiState.conflicts.isNotEmpty()) {
        NoteConflictSheet(
            conflicts = uiState.conflicts,
            onResolve = viewModel::resolveConflict,
            onDismiss = { showConflicts = false }
        )
    }
}
