package com.desarrollodroide.nextcloudapps.feature.notes.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel

/**
 * `actual` vacío a propósito: **en iOS esta pantalla no se pinta nunca**.
 *
 * La app de iOS es SwiftUI de arriba abajo — `NextcloudAppsApp` monta `RootView()`, no el
 * `ComposeUIViewController` —, así que Notes en iOS vive en `iosApp/Features/Notes` y este árbol de
 * Compose no llega a la pantalla. El `actual` sigue existiendo sólo porque `notesNavGraph` vive en
 * `commonMain` y el `expect` lo exige.
 *
 * Aquí vivía una copia entera de la pantalla (`NotesListScreen` + `NotesSidebar`, ~500 líneas) que
 * nadie ejecutaba. No era gratis: se le arreglaban bugs a la versión de Android y a ésta no, y
 * llegó a divergir — el diálogo de categoría de la copia muerta perdía la categoría elegida porque
 * llamaba a `startEditing` y a `updateEditCategory` en el mismo callback, justo lo que
 * `NotesAdaptiveScreen` ya había corregido.
 */
@Composable
actual fun NotesScreen(
    viewModel: NotesViewModel,
    onBackClick: () -> Unit
) {
    // Sin UI: ver el KDoc.
}
