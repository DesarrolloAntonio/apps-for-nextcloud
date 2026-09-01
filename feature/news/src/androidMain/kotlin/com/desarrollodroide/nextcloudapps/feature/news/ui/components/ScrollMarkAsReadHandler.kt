package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

/**
 * Detects when scroll stops and marks articles above viewport as read.
 * Only processes articles that haven't been processed yet.
 *
 * This follows the same pattern as ReadYou's FlowPage scroll detection:
 * - Triggers when `isScrollInProgress` becomes false
 * - Collects all unread items above the first visible item
 * - Calls onMarkAsRead with the item IDs to mark
 *
 * The actual debouncing and API batching is handled by NewsReadStateDiffHolder,
 * so this handler can call onMarkAsRead immediately without worrying about
 * excessive API calls.
 *
 * @param listState The LazyListState to observe for scroll events
 * @param items The current list of items being displayed
 * @param enabled Whether scroll-to-mark-as-read is enabled
 * @param onMarkAsRead Callback to mark items as read (called with item IDs)
 */
@Composable
fun ScrollMarkAsReadHandler(
    listState: LazyListState,
    items: List<NewsItem>,
    enabled: Boolean,
    onMarkAsRead: (List<Long>) -> Unit
) {
    if (!enabled) return

    // Track the last processed first-visible item ID to avoid re-processing
    var lastProcessedFirstVisibleId by remember { mutableStateOf<Long?>(null) }

    // Reset when items change significantly (e.g., filter change, feed change)
    LaunchedEffect(items.firstOrNull()?.id) {
        lastProcessedFirstVisibleId = null
    }

    // Detect scroll stop - same pattern as ReadYou
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) {
            // Scroll has stopped - check what we need to mark as read
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            val firstVisibleIndex = visibleItems.firstOrNull()?.index ?: return@LaunchedEffect

            // Get the first visible item
            val firstVisibleItem = items.getOrNull(firstVisibleIndex) ?: return@LaunchedEffect

            // Skip if we already processed up to this point
            if (firstVisibleItem.id == lastProcessedFirstVisibleId) return@LaunchedEffect

            // Collect all unread items ABOVE the first visible item
            val itemsToMark = items
                .take(firstVisibleIndex)
                .filter { it.unread }
                .map { it.id }

            if (itemsToMark.isNotEmpty()) {
                onMarkAsRead(itemsToMark)
            }

            // Update last processed position
            lastProcessedFirstVisibleId = firstVisibleItem.id
        }
    }
}
