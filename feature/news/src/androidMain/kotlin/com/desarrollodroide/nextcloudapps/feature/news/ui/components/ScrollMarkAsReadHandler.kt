package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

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

/**
 * Which articles have been on screen and are now above it.
 *
 * Being above is not enough: the ones that a sync puts at the top, or the ones of a list that opens halfway, have never
 * been seen.
 */
internal class ScrolledPastArticles {

    private val seen = mutableSetOf<Long>()

    /** @return the unread articles that have just been left behind. */
    fun onViewport(items: List<NewsItem>, visibleIds: List<Long>, isScrolling: Boolean): List<Long> {
        seen += visibleIds
        val first = visibleIds.firstOrNull()
        if (isScrolling || first == null) return emptyList()
        val past = items.takeWhile { it.id != first }
        // Not the first one: the list has changed and the viewport is still the one of the previous one.
        if (past.size == items.size) return emptyList()
        val read = past.filter { it.unread && it.id in seen }.map { it.id }
        // Marked as unread by hand afterwards, it stays that way until it is seen again.
        seen -= read.toSet()
        return read
    }
}
