package com.desarrollodroide.nextcloudapps.feature.notes.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive.NotesAdaptiveScreen
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel

/**
 * Android implementation of NotesScreen.
 * Uses NotesAdaptiveScreen which automatically adapts:
 * - On tablets: Shows sidebar + notes list + editor side by side
 * - On phones: Shows full-screen navigation (handled by Material 3 Adaptive)
 */
@Composable
actual fun NotesScreen(
    viewModel: NotesViewModel,
    onBackClick: () -> Unit
) {
    NotesAdaptiveScreen(
        viewModel = viewModel,
        onBackClick = onBackClick
    )
}
