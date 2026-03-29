package com.desarrollodroide.nextcloudapps.feature.notes.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel

/**
 * Platform-specific composable for the Notes screen.
 * On Android tablets: Uses NavigableListDetailPaneScaffold for adaptive layout
 * On phones and other platforms: Uses the traditional NotesListScreen
 */
@Composable
expect fun NotesScreen(
    viewModel: NotesViewModel,
    onBackClick: () -> Unit
)
