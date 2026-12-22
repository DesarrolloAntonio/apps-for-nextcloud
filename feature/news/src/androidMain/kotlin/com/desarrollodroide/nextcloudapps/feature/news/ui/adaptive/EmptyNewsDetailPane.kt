package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyDetailPane

@Composable
internal fun EmptyNewsDetailPane() {
    EmptyDetailPane(
        icon = Icons.Default.RssFeed,
        title = "Select a feed or article",
        message = "Choose from the list to view articles here",
        modifier = Modifier.background(MaterialTheme.colorScheme.background)
    )
}
