package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.news.ScrolledPastArticles

/**
 * Marks as read the articles that the user has scrolled past, when the scroll stops.
 *
 * The writes are grouped by `NewsReadStateDiffHolder`, so [onMarkAsRead] can be called right away.
 */
@Composable
fun ScrollMarkAsReadHandler(
    listState: LazyListState,
    items: List<NewsItem>,
    enabled: Boolean,
    onMarkAsRead: (List<Long>) -> Unit
) {
    if (!enabled) return
    val currentItems by rememberUpdatedState(items)
    val currentOnMarkAsRead by rememberUpdatedState(onMarkAsRead)

    LaunchedEffect(listState) {
        val scrolledPast = ScrolledPastArticles()
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Long } to listState.isScrollInProgress
        }.collect { (visibleIds, isScrolling) ->
            val read = scrolledPast.onViewport(currentItems, visibleIds, isScrolling)
            if (read.isNotEmpty()) currentOnMarkAsRead(read)
        }
    }
}
