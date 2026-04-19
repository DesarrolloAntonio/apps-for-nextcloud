package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/**
 * Platform-specific entry point for the Bookmarks screen.
 *
 * - **Android** (phones and tablets): `BookmarksAdaptiveScreen` (Material 3
 *   NavigableListDetailPaneScaffold).
 * - **iOS**: stub only. The real iOS UI is SwiftUI (`iosApp/Features/Bookmarks/Views/`);
 *   this `expect` exists so the shared framework compiles for iOS, but is never
 *   invoked at runtime.
 */
@Composable
expect fun BookmarksScreen(
    viewModel: BookmarksViewModel,
    onBookmarkClick: (Bookmark) -> Unit,
    onBackClick: () -> Unit
)
