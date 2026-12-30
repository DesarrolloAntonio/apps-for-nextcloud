package com.desarrollodroide.nextcloudapps.feature.news.ui.models

import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.testNewsFeed
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.testNewsFolder
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.testNewsItem
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NewsListTest {

    private val tech = testNewsFolder(id = 1, name = "Tech")
    private val art = testNewsFolder(id = 2, name = "Art")
    private val inTech = testNewsFeed(id = 10, title = "In Tech", folderId = 1)
    private val inArt = testNewsFeed(id = 20, title = "In Art", folderId = 2)
    private val loose = testNewsFeed(id = 30, title = "A loose one", folderId = null)

    private val feedState = NewsUiState(selectedFeed = inTech)
    private val folderState = NewsUiState(selectedFolder = tech)

    private fun NewsUiState.ids(filter: NewsFilter, kept: Set<Long> = emptySet()) =
        listedItems(filter, kept).map(NewsItem::id)

    /** What is on the device can still be used, whatever happens to the server. */
    @Test
    fun `the app is missing only when there is nothing to read`() {
        val state = NewsUiState(error = UiMessage.APP_NOT_ON_SERVER.text())

        assertTrue(state.isAppMissing)
        assertFalse(state.copy(feeds = listOf(loose)).isAppMissing)
        assertFalse(state.copy(items = listOf(testNewsItem(id = 1))).isAppMissing)
        assertFalse(state.copy(error = UiMessage.NEWS_NOT_SYNCED.text()).isAppMissing)
    }

    // MARK: - The sidebar

    @Test
    fun `the feeds go folder by folder and then the loose ones`() {
        val state = NewsUiState(folders = listOf(tech, art), feeds = listOf(loose, inArt, inTech))

        assertEquals(listOf(inTech, inArt, loose), state.feedsInSidebarOrder)
    }

    @Test
    fun `inside a folder the feeds keep the order they have in the sidebar`() {
        // The database puts the capital letters first, and the sidebar draws what it gives.
        val upper = testNewsFeed(id = 11, title = "Zebra", folderId = 1)
        val lower = testNewsFeed(id = 12, title = "apple", folderId = 1)
        val state = NewsUiState(folders = listOf(tech), feeds = listOf(upper, lower))

        assertEquals(listOf(upper, lower), state.feedsInSidebarOrder)
    }

    @Test
    fun `a feed in folder 0 is as loose as one without a folder`() {
        val inZero = loose.copy(id = 31, folderId = 0)
        val state = NewsUiState(folders = listOf(tech), feeds = listOf(inTech, loose, inZero))

        assertEquals(listOf(loose, inZero), state.looseFeeds)
        assertEquals(listOf(inTech, loose, inZero), state.feedsInSidebarOrder)
    }

    // MARK: - The arrows of the open feed

    @Test
    fun `the arrows follow the sidebar - from a folder down to the loose feeds`() {
        val state = NewsUiState(folders = listOf(tech), feeds = listOf(loose, inTech))

        assertEquals(loose, state.copy(selectedFeed = inTech).nextFeed)
        assertNull(state.copy(selectedFeed = inTech).previousFeed)
        assertEquals(inTech, state.copy(selectedFeed = loose).previousFeed)
        assertNull(state.copy(selectedFeed = loose).nextFeed)
    }

    @Test
    fun `the arrows skip the feeds with nothing to read`() {
        val read = inArt.copy(unreadCount = 0)
        val state = NewsUiState(folders = listOf(tech, art), feeds = listOf(inTech, read, loose), selectedFeed = inTech)

        assertEquals(loose, state.nextFeed)
    }

    @Test
    fun `the arrows work from a feed that has just been read`() {
        val read = inArt.copy(unreadCount = 0)
        val state = NewsUiState(folders = listOf(tech, art), feeds = listOf(inTech, read, loose), selectedFeed = read)

        assertEquals(inTech, state.previousFeed)
        assertEquals(loose, state.nextFeed)
    }

    @Test
    fun `there are no arrows without an open feed nor from one that is gone`() {
        val state = NewsUiState(folders = listOf(tech), feeds = listOf(inTech, loose))

        assertNull(state.nextFeed)
        assertNull(state.previousFeed)
        assertNull(state.copy(selectedFeed = inArt).nextFeed)
        assertNull(state.copy(selectedFeed = inArt).previousFeed)
    }

    // MARK: - What the list shows

    @Test
    fun `the articles go in the order of the settings`() {
        val items = listOf(
            testNewsItem(id = 1, pubDate = 200),
            testNewsItem(id = 2, pubDate = 300),
            testNewsItem(id = 3, pubDate = null)
        )
        val oldestFirst = NewsSettings(sortOption = NewsSortOption.OLDEST_FIRST)

        assertEquals(listOf(2L, 1L, 3L), feedState.copy(items = items).ids(NewsFilter.ALL))
        assertEquals(listOf(3L, 1L, 2L), feedState.copy(items = items, settings = oldestFirst).ids(NewsFilter.ALL))
    }

    @Test
    fun `inside a feed or a folder the local filter decides`() {
        val items = listOf(
            testNewsItem(id = 3, unread = true),
            testNewsItem(id = 2, unread = false, starred = true),
            testNewsItem(id = 1, unread = false)
        )

        for (state in listOf(feedState, folderState).map { it.copy(items = items) }) {
            assertEquals(listOf(3L, 2L, 1L), state.ids(NewsFilter.ALL))
            assertEquals(listOf(3L), state.ids(NewsFilter.UNREAD))
            assertEquals(listOf(2L), state.ids(NewsFilter.STARRED))
        }
    }

    @Test
    fun `the list of the whole account comes filtered - with what has just been read`() {
        val justRead = testNewsItem(id = 1, unread = false)
        val state = NewsUiState(items = listOf(justRead), currentFilter = NewsFilter.UNREAD)

        // The local filter is the one that the last feed left behind.
        assertEquals(listOf(1L), state.ids(NewsFilter.STARRED))
        assertEquals(NewsFilter.UNREAD, state.activeFilter(localFilter = NewsFilter.STARRED))
        assertEquals(NewsFilter.STARRED, feedState.activeFilter(localFilter = NewsFilter.STARRED))
    }

    // MARK: - What stays although it no longer passes the filter

    @Test
    fun `an article read with the unread filter on stays in the list`() {
        val before = feedState.copy(items = listOf(testNewsItem(id = 2), testNewsItem(id = 1)))
        val kept = before.idsToKeep(NewsFilter.UNREAD, kept = emptySet())
        val after = before.copy(items = listOf(testNewsItem(id = 2, unread = false), testNewsItem(id = 1)))

        assertEquals(listOf(2L, 1L), after.ids(NewsFilter.UNREAD, kept))
        // And it goes on staying after the next change of the list.
        val later = after.idsToKeep(NewsFilter.UNREAD, kept)
        assertEquals(listOf(2L, 1L), after.ids(NewsFilter.UNREAD, later))
    }

    @Test
    fun `what was read before putting the filter does not come in`() {
        val items = listOf(testNewsItem(id = 2, unread = false), testNewsItem(id = 1))
        val state = feedState.copy(items = items)

        assertEquals(listOf(1L), state.ids(NewsFilter.UNREAD, state.idsToKeep(NewsFilter.UNREAD, kept = emptySet())))
    }

    @Test
    fun `starting again with nothing kept takes out what was read`() {
        val state = feedState.copy(items = listOf(testNewsItem(id = 2, unread = false), testNewsItem(id = 1)))

        assertEquals(setOf(1L, 2L), state.idsToKeep(NewsFilter.UNREAD, kept = setOf(2L)))
        assertEquals(setOf(1L), state.idsToKeep(NewsFilter.UNREAD, kept = emptySet()))
    }

    @Test
    fun `what was kept and is gone does not come back`() {
        val state = feedState.copy(items = listOf(testNewsItem(id = 1)))

        assertEquals(listOf(1L), state.ids(NewsFilter.UNREAD, kept = setOf(1L, 99L)))
    }

    @Test
    fun `there is nothing to keep without a local filter`() {
        val items = listOf(testNewsItem(id = 1))

        assertEquals(emptySet(), feedState.copy(items = items).idsToKeep(NewsFilter.ALL, kept = setOf(5L)))
        assertEquals(emptySet(), NewsUiState(items = items).idsToKeep(NewsFilter.UNREAD, kept = setOf(5L)))
    }

    @Test
    fun `the counts are of what is open and do not depend on the filter`() {
        val items = listOf(testNewsItem(id = 1), testNewsItem(id = 2, unread = false, starred = true))
        val account = NewsUiState(items = items, totalUnreadCount = 40, totalStarredCount = 7)

        assertEquals(40 to 7, account.unreadInList to account.starredInList)
        assertEquals(1 to 1, account.copy(selectedFeed = inTech).let { it.unreadInList to it.starredInList })
    }

    // MARK: - Mark all as read, which cannot be undone

    private val articles = listOf(testNewsItem(id = 7), testNewsItem(id = 9, unread = false), testNewsItem(id = 8))

    @Test
    fun `mark all in a feed only touches that feed`() {
        val state = feedState.copy(items = articles)

        assertEquals(MarkAllScope.FEED, state.markAllScope)
        assertEquals(NewsUiAction.MarkFeedRead(inTech.id, newestItemId = 9), state.markAllRead())
    }

    @Test
    fun `mark all in a folder only touches that folder`() {
        val state = folderState.copy(items = articles)

        assertEquals(MarkAllScope.FOLDER, state.markAllScope)
        assertEquals(NewsUiAction.MarkFolderRead(tech.id, newestItemId = 9), state.markAllRead())
    }

    @Test
    fun `mark all in Starred only touches what is unread in the list and never the account`() {
        val state = NewsUiState(items = articles, currentFilter = NewsFilter.STARRED)

        assertEquals(MarkAllScope.STARRED, state.markAllScope)
        assertEquals(NewsUiAction.MarkItemsRead(listOf(7, 8)), state.markAllRead())
    }

    @Test
    fun `mark all while searching only touches what was found - wherever it is`() {
        val places = listOf(
            NewsUiState(),
            NewsUiState(currentFilter = NewsFilter.UNREAD),
            NewsUiState(currentFilter = NewsFilter.STARRED),
            feedState,
            folderState
        )
        for (state in places.map { it.copy(items = articles, searchQuery = "kotlin") }) {
            assertEquals(MarkAllScope.SEARCH, state.markAllScope)
            assertEquals(NewsUiAction.MarkItemsRead(listOf(7, 8)), state.markAllRead())
        }
    }

    @Test
    fun `mark all reaches the whole account only from All and Unread with nothing open`() {
        for (filter in listOf(NewsFilter.ALL, NewsFilter.UNREAD)) {
            val state = NewsUiState(items = articles, currentFilter = filter)

            assertEquals(MarkAllScope.ACCOUNT, state.markAllScope)
            assertEquals(NewsUiAction.MarkAllRead(newestItemId = 9), state.markAllRead())
        }
    }

    @Test
    fun `mark all does nothing without articles`() {
        val states = listOf(NewsUiState(), NewsUiState(currentFilter = NewsFilter.STARRED), feedState, folderState)

        for (state in states) assertNull(state.markAllRead())
    }
}
