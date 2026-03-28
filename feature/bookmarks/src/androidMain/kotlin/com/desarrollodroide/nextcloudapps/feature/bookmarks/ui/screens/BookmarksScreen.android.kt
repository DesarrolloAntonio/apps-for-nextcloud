package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive.BookmarksAdaptiveScreen
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/**
 * Android implementation of BookmarksScreen.
 * Uses BookmarksAdaptiveScreen which automatically adapts:
 * - On tablets: Shows list-detail layout with sidebar and bookmarks side by side
 * - On phones: Shows full-screen navigation (handled by Material 3 Adaptive)
 */
@Composable
actual fun BookmarksScreen(
    viewModel: BookmarksViewModel,
    onBookmarkClick: (Bookmark) -> Unit,
    onBackClick: () -> Unit
) {
    BookmarksAdaptiveScreen(
        viewModel = viewModel,
        onBookmarkClick = onBookmarkClick,
        onBackClick = onBackClick
    )
}
