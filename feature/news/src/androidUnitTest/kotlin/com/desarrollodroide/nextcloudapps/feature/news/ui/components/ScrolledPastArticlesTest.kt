package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import kotlin.test.Test
import kotlin.test.assertEquals

class ScrolledPastArticlesTest {

    private val scrolledPast = ScrolledPastArticles()
    private val items = (1L..10L).map(::article)

    private fun article(id: Long, unread: Boolean = true) = NewsItem(
        id = id, guid = "$id", guidHash = "$id", url = null, title = "$id", author = null, pubDate = null, body = null,
        enclosureMime = null, enclosureLink = null, mediaThumbnail = null, mediaDescription = null, feedId = 1,
        unread = unread, starred = false, lastModified = 0, fingerprint = null, rtl = false
    )

    @Test
    fun `what has been on screen and is now above is read when the scroll stops`() {
        scrolledPast.onViewport(items, listOf(1, 2, 3), isScrolling = false)

        assertEquals(emptyList(), scrolledPast.onViewport(items, listOf(3, 4, 5), isScrolling = true))
        assertEquals(listOf(1L, 2L), scrolledPast.onViewport(items, listOf(3, 4, 5), isScrolling = false))
    }

    @Test
    fun `a list that opens halfway does not mark what is above`() {
        assertEquals(emptyList(), scrolledPast.onViewport(items, listOf(6, 7, 8), isScrolling = false))
    }

    @Test
    fun `the articles that a sync puts at the top are not marked`() {
        scrolledPast.onViewport(items, listOf(1, 2, 3), isScrolling = false)
        val withNews = listOf(article(20), article(21)) + items

        assertEquals(emptyList(), scrolledPast.onViewport(withNews, listOf(1, 2, 3), isScrolling = false))
        assertEquals(listOf(1L), scrolledPast.onViewport(withNews, listOf(2, 3, 4), isScrolling = false))
    }

    @Test
    fun `marked as unread by hand - it stays that way`() {
        scrolledPast.onViewport(items, listOf(1, 2), isScrolling = false)
        assertEquals(listOf(1L), scrolledPast.onViewport(items, listOf(2, 3), isScrolling = false))

        assertEquals(listOf(2L), scrolledPast.onViewport(items, listOf(3, 4), isScrolling = false))
    }

    @Test
    fun `the viewport of the previous list marks nothing in the new one`() {
        scrolledPast.onViewport(items, listOf(1, 2, 3), isScrolling = false)

        assertEquals(emptyList(), scrolledPast.onViewport(listOf(article(1), article(2)), listOf(50), isScrolling = false))
    }
}
