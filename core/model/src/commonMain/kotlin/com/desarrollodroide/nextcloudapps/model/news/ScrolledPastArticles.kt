package com.desarrollodroide.nextcloudapps.model.news

/**
 * Which articles have been on screen and are now above it.
 *
 * Being above is not enough: the ones that a sync puts at the top, or the ones of a list that opens halfway, have never
 * been seen.
 */
class ScrolledPastArticles {

    private val seen = mutableSetOf<Long>()

    /**
     * @param visibleIds what is on screen, from top to bottom.
     * @return the unread articles that have just been left behind.
     */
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
