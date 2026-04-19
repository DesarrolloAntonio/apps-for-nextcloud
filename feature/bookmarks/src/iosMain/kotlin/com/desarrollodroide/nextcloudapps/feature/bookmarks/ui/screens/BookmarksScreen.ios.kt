package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/**
 * iOS stub — the Bookmarks UI on iOS is implemented in SwiftUI
 * (`iosApp/Features/Bookmarks/Views/`), not Compose. This `actual` exists only to
 * satisfy the `expect fun BookmarksScreen` declaration so the shared framework
 * compiles for the iOS target; it is never invoked at runtime.
 */
@Composable
actual fun BookmarksScreen(
    viewModel: BookmarksViewModel,
    onBookmarkClick: (Bookmark) -> Unit,
    onBackClick: () -> Unit
) {
    // Intentionally empty — see KDoc above.
}
