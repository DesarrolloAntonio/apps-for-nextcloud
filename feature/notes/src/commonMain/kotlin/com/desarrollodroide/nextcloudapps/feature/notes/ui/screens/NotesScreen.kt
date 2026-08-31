package com.desarrollodroide.nextcloudapps.feature.notes.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel

/**
 * Platform-specific composable for the Notes screen.
 *
 * Android: NotesAdaptiveScreen (NavigableListDetailPaneScaffold — 3 paneles en tablet, navegación a
 * pantalla completa en teléfono).
 * iOS: cuerpo vacío. La app de iOS es SwiftUI y no monta Compose; el `actual` existe sólo porque
 * `notesNavGraph` vive en commonMain. Ver NotesScreen.ios.kt.
 */
@Composable
expect fun NotesScreen(
    viewModel: NotesViewModel,
    onBackClick: () -> Unit
)
