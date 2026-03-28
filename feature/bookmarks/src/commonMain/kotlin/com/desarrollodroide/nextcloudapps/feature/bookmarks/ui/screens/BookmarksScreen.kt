package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/**
 * Platform-specific composable for the Bookmarks screen.
 * On Android tablets: Uses NavigableListDetailPaneScaffold for adaptive layout
 * On phones and other platforms: Uses the traditional BookmarksListScreen
 */
@Composable
expect fun BookmarksScreen(
    viewModel: BookmarksViewModel,
    onBookmarkClick: (Bookmark) -> Unit,
    onBackClick: () -> Unit
)
