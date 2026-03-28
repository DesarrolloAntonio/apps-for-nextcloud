package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/**
 * iOS implementation of BookmarksScreen.
 * Uses the traditional BookmarksListScreen with full-screen navigation.
 * iOS adaptive layouts should be handled by SwiftUI native code if needed.
 */
@Composable
actual fun BookmarksScreen(
    viewModel: BookmarksViewModel,
    onBookmarkClick: (Bookmark) -> Unit,
    onBackClick: () -> Unit
) {
    BookmarksListScreen(
        viewModel = viewModel,
        onBookmarkClick = onBookmarkClick,
        onBackClick = onBackClick
    )
}
