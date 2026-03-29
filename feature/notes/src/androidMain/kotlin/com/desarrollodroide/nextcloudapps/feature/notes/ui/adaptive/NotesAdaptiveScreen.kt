package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import android.os.Parcel
import android.os.Parcelable
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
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

    val navigator = rememberListDetailPaneScaffoldNavigator<NotesDetailPaneContent>(
        scaffoldDirective = calculatePaneScaffoldDirective(windowAdaptiveInfo)
    )
    val scope = rememberCoroutineScope()

    val isExpanded = windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND
    )

    // Load data on first composition
    LaunchedEffect(Unit) {
        viewModel.loadNotes()
    }

    // Auto-navigate to detail pane on tablets when data is loaded
    LaunchedEffect(isExpanded, uiState.isLoading) {
        if (isExpanded &&
            navigator.currentDestination?.contentKey == null &&
            !uiState.isLoading
        ) {
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Detail,
                NotesDetailPaneContent.NotesList()
            )
        }
    }

    // Dialog state
    var noteToDelete by remember { mutableStateOf<Note?>(null) }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopLatest,
        listPane = {
            AnimatedPane {
                NotesSidebarPaneContent(
                    categories = uiState.categories,
                    selectedCategory = uiState.selectedCategory,
                    showFavoritesOnly = uiState.showFavoritesOnly,
                    notes = uiState.notes,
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
                    onBackClick = if (!isExpanded) {
                        {
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    NotesDetailPaneContent.NotesList()
                                )
                            }
                            Unit
                        }
                    } else {
                        null
                    }
                )
            }
        },
        detailPane = {
            AnimatedPane {
                when (val content = navigator.currentDestination?.contentKey) {
                    is NotesDetailPaneContent.NotesList -> {
                        if (uiState.isEditing) {
                            NoteEditor(
                                title = uiState.editTitle,
                                content = uiState.editContent,
                                category = uiState.editCategory,
                                isFavorite = uiState.selectedNote?.favorite ?: false,
                                isNewNote = uiState.selectedNote == null,
                                onTitleChange = viewModel::updateEditTitle,
                                onContentChange = viewModel::updateEditContent,
                                onCategoryClick = { viewModel.showCategoryDialog(true) },
                                onSave = viewModel::saveNote,
                                onCancel = viewModel::cancelEditing,
                                onToggleFavorite = uiState.selectedNote?.let { note ->
                                    { viewModel.toggleFavorite(note) }
                                },
                                onDelete = uiState.selectedNote?.let { note ->
                                    { noteToDelete = note }
                                }
                            )
                        } else {
                            NotesContentPaneContent(
                                notes = uiState.notes,
                                selectedNote = uiState.selectedNote,
                                searchQuery = uiState.searchQuery,
                                selectedCategory = uiState.selectedCategory,
                                showFavoritesOnly = uiState.showFavoritesOnly,
                                isLoading = uiState.isLoading,
                                error = uiState.error,
                                categories = uiState.categories,
                                isExpanded = isExpanded,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onNoteClick = { note ->
                                    viewModel.startEditing(note)
                                },
                                onFavoriteClick = { viewModel.toggleFavorite(it) },
                                onDeleteClick = { noteToDelete = it },
                                onCategoryClick = { note ->
                                    viewModel.selectNote(note)
                                    viewModel.showCategoryDialog(true)
                                },
                                onNewNote = { viewModel.startNewNote() },
                                onRefresh = { viewModel.loadNotes() },
                                onBackClick = if (isExpanded) null else {
                                    {
                                        viewModel.selectCategory(null)
                                        scope.launch { navigator.navigateBack() }
                                    }
                                }
                            )
                        }
                    }
                    null -> {
                        if (isExpanded) {
                            EmptyNotesDetailPane()
                        }
                    }
                    else -> {
                        if (isExpanded) {
                            EmptyNotesDetailPane()
                        }
                    }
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
                viewModel.showCategoryDialog(false)
            },
            onDismiss = { viewModel.showCategoryDialog(false) }
        )
    }
}
