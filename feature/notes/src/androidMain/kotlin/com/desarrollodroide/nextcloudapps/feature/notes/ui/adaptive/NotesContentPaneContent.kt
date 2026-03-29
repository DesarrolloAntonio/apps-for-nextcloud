package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.EmptyNotesContent
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.EmptyNotesReason
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteCard
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.model.notes.Note

/**
 * Content pane for the notes adaptive layout.
 * Shows the notes list with search bar and filtering.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesContentPaneContent(
    notes: List<Note>,
    selectedNote: Note?,
    searchQuery: String,
    selectedCategory: String?,
    showFavoritesOnly: Boolean,
    isLoading: Boolean,
    error: String?,
    categories: List<String>,
    isExpanded: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onNoteClick: (Note) -> Unit,
    onFavoriteClick: (Note) -> Unit,
    onDeleteClick: (Note) -> Unit,
    onCategoryClick: (Note) -> Unit,
    onNewNote: () -> Unit,
    onRefresh: () -> Unit,
    onBackClick: (() -> Unit)? = null
) {
    var showSearch by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (showSearch) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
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
                                if (selectedCategory != null) {
                                    append(" - $selectedCategory")
                                }
                                if (showFavoritesOnly) {
                                    append(" - Favorites")
                                }
                            }
                        )
                    }
                },
                navigationIcon = {
                    if (onBackClick != null) {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (showSearch) {
                            onSearchQueryChange("")
                        }
                        showSearch = !showSearch
                    }) {
                        Icon(
                            imageVector = if (showSearch) Icons.Default.Close
                            else Icons.Default.Search,
                            contentDescription = if (showSearch) "Close search" else "Search"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewNote) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "New note"
                )
            }
        }
    ) { paddingValues ->
        val pullToRefreshState = rememberPullToRefreshState()

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            state = pullToRefreshState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                error != null && notes.isEmpty() -> {
                    ErrorContent(
                        error = error,
                        onRetry = onRefresh
                    )
                }
                notes.isEmpty() && !isLoading -> {
                    val reason = when {
                        searchQuery.isNotBlank() -> EmptyNotesReason.NO_SEARCH_RESULTS
                        showFavoritesOnly -> EmptyNotesReason.NO_FAVORITES
                        selectedCategory != null -> EmptyNotesReason.NO_CATEGORY_NOTES
                        else -> EmptyNotesReason.NO_NOTES
                    }
                    EmptyNotesContent(
                        reason = reason,
                        categoryName = selectedCategory ?: "",
                        onCreateNote = onNewNote
                    )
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
                            items = notes,
                            key = { it.id }
                        ) { note ->
                            NoteCard(
                                note = note,
                                isSelected = selectedNote?.id == note.id,
                                onClick = { onNoteClick(note) },
                                onFavoriteClick = { onFavoriteClick(note) },
                                onEditClick = { onNoteClick(note) },
                                onDeleteClick = { onDeleteClick(note) },
                                onCategoryClick = { onCategoryClick(note) }
                            )
                        }
                    }
                }
            }
        }
    }
}
