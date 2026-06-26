package com.desarrollodroide.nextcloudapps.feature.notes.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.*
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.CategoryDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.DeleteNoteDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.NoteConflictSheet
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.model.notes.Note
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesListScreen(
    viewModel: NotesViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showSearch by remember { mutableStateOf(false) }
    var noteToDelete by remember { mutableStateOf<Note?>(null) }
    var noteForCategory by remember { mutableStateOf<Note?>(null) }
    var showConflicts by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Close the conflict tray once every conflict has been resolved.
    LaunchedEffect(uiState.conflictCount) {
        if (uiState.conflictCount == 0) showConflicts = false
    }

    // Drawer for categories on phone
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    // Show snackbar messages
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    // If editing, show editor full screen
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

        // Category dialog while editing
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

        // Delete dialog while editing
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
        return
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Notes",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                NotesSidebar(
                    categories = uiState.categories,
                    selectedCategory = uiState.selectedCategory,
                    showFavoritesOnly = uiState.showFavoritesOnly,
                    notes = uiState.allNotes,
                    onAllNotesClick = {
                        viewModel.selectCategory(null)
                        scope.launch {
                            drawerState.close()
                        }
                    },
                    onFavoritesClick = {
                        viewModel.toggleFavoritesFilter()
                        scope.launch {
                            drawerState.close()
                        }
                    },
                    onCategoryClick = { category ->
                        viewModel.selectCategory(category)
                        scope.launch {
                            drawerState.close()
                        }
                    }
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        if (showSearch) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = viewModel::updateSearchQuery,
                                placeholder = { Text("Search notes...") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor =
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                    unfocusedBorderColor =
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)
                                )
                            )
                        } else {
                            Text(
                                buildString {
                                    append("Notes")
                                    if (uiState.selectedCategory != null) {
                                        append(" - ${uiState.selectedCategory}")
                                    }
                                    if (uiState.showFavoritesOnly) {
                                        append(" - Favorites")
                                    }
                                }
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    },
                    actions = {
                        // Pending offline changes: tap to drain them now (no need to leave and
                        // re-enter Notes). Mirrors the Deck/News pending indicator.
                        if (uiState.pendingSyncCount > 0) {
                            BadgedBox(
                                badge = { Badge { Text(uiState.pendingSyncCount.toString()) } }
                            ) {
                                IconButton(onClick = { viewModel.loadNotes() }) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = "Sync pending changes"
                                    )
                                }
                            }
                        }
                        if (uiState.conflictCount > 0) {
                            BadgedBox(
                                badge = { Badge { Text(uiState.conflictCount.toString()) } }
                            ) {
                                IconButton(onClick = { showConflicts = true }) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Sync conflicts"
                                    )
                                }
                            }
                        }
                        IconButton(onClick = {
                            if (showSearch) {
                                viewModel.updateSearchQuery("")
                            }
                            showSearch = !showSearch
                        }) {
                            Icon(
                                imageVector = if (showSearch) {
                                    Icons.Default.Close
                                } else {
                                    Icons.Default.Search
                                },
                                contentDescription = if (showSearch) "Close search" else "Search"
                            )
                        }
                        IconButton(onClick = {
                            scope.launch {
                                drawerState.open()
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = "Categories"
                            )
                        }
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { viewModel.startNewNote() }
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "New note"
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { paddingValues ->
            val pullToRefreshState = rememberPullToRefreshState()

            PullToRefreshBox(
                isRefreshing = uiState.isLoading,
                onRefresh = { viewModel.loadNotes() },
                state = pullToRefreshState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when {
                    uiState.error != null && uiState.notes.isEmpty() -> {
                        ErrorContent(
                            error = uiState.error ?: "Unknown error",
                            onRetry = { viewModel.loadNotes() }
                        )
                    }
                    uiState.notes.isEmpty() && !uiState.isLoading -> {
                        val reason = when {
                            uiState.searchQuery.isNotBlank() ->
                                EmptyNotesReason.NO_SEARCH_RESULTS
                            uiState.showFavoritesOnly ->
                                EmptyNotesReason.NO_FAVORITES
                            uiState.selectedCategory != null ->
                                EmptyNotesReason.NO_CATEGORY_NOTES
                            else ->
                                EmptyNotesReason.NO_NOTES
                        }
                        // EmptyNotesContent must live inside a scrollable container or the
                        // surrounding PullToRefreshBox can't detect the pull gesture (a static
                        // Box generates no nested-scroll events). A single full-size LazyColumn
                        // item keeps it centered while making pull-to-refresh work when empty.
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            item {
                                Box(
                                    modifier = Modifier.fillParentMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmptyNotesContent(
                                        reason = reason,
                                        categoryName = uiState.selectedCategory ?: "",
                                        onCreateNote = { viewModel.startNewNote() }
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                horizontal = 16.dp,
                                vertical = 8.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = uiState.notes,
                                key = { it.id }
                            ) { note ->
                                NoteCard(
                                    note = note,
                                    isSelected = uiState.selectedNote?.id == note.id,
                                    onClick = { viewModel.startEditing(note) },
                                    onFavoriteClick = { viewModel.toggleFavorite(note) },
                                    onEditClick = { viewModel.startEditing(note) },
                                    onDeleteClick = { noteToDelete = note },
                                    onCategoryClick = { noteForCategory = note }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete confirmation dialog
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

    // Category change dialog for existing note
    noteForCategory?.let { note ->
        CategoryDialog(
            currentCategory = note.category,
            existingCategories = uiState.categories,
            onCategorySelected = { category ->
                viewModel.startEditing(note)
                viewModel.updateEditCategory(category)
                viewModel.saveNote()
                noteForCategory = null
            },
            onDismiss = { noteForCategory = null }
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
