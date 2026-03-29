package com.desarrollodroide.nextcloudapps.feature.notes.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel

/**
 * iOS implementation of NotesScreen.
 * Uses the traditional NotesListScreen with full-screen navigation.
 * iOS adaptive layouts should be handled by SwiftUI native code if needed.
 */
@Composable
actual fun NotesScreen(
    viewModel: NotesViewModel,
    onBackClick: () -> Unit
) {
    NotesListScreen(
        viewModel = viewModel,
        onBackClick = onBackClick
    )
}
