package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyDetailPane

@Composable
internal fun EmptyBookmarksDetailPane() {
    EmptyDetailPane(
        icon = Icons.Outlined.Bookmarks,
        title = stringResource(R.string.bookmarks_select_a_filter_or_folder),
        message = stringResource(R.string.bookmarks_choose_from_the_sidebar_to_browse_your)
    )
}
