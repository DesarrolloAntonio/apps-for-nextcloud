package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyDetailPane

@Composable
internal fun EmptyBookmarksDetailPane() {
    EmptyDetailPane(
        icon = Icons.Outlined.Bookmarks,
        title = "Select a filter or folder",
        message = "Choose from the sidebar to browse your bookmarks"
    )
}
