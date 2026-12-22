package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyDetailPane
import com.desarrollodroide.nextcloudapps.news.R

@Composable
internal fun EmptyNewsDetailPane() {
    EmptyDetailPane(
        icon = Icons.Default.RssFeed,
        title = stringResource(R.string.news_select_a_feed_or_article),
        message = stringResource(R.string.news_choose_from_the_list_to_view_articles_here),
        modifier = Modifier.background(MaterialTheme.colorScheme.background)
    )
}
