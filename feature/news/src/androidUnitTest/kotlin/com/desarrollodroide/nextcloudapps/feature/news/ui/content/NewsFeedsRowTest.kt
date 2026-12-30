package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.testNewsFeed
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.testNewsFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The rows of the list of feeds: search, title, Unread, Starred, title, folders, title and loose feeds. */
class NewsFeedsRowTest {

    private val inFirst = testNewsFeed(id = 10, folderId = 1)
    private val inSecond = testNewsFeed(id = 11, folderId = 2)
    private val loose = testNewsFeed(id = 12, folderId = null)
    private val inZero = testNewsFeed(id = 13, folderId = 0)
    private val state = NewsUiState(
        folders = listOf(testNewsFolder(id = 1), testNewsFolder(id = 2)),
        feeds = listOf(loose, inSecond, inZero, inFirst)
    )

    @Test
    fun `a feed inside a folder is in the row of the folder`() {
        assertEquals(5, state.rowOf(inFirst))
        assertEquals(6, state.rowOf(inSecond))
    }

    @Test
    fun `the loose feeds go after the folders and their title`() {
        assertEquals(8, state.rowOf(loose))
        assertEquals(9, state.rowOf(inZero))
        assertEquals(5, state.copy(folders = emptyList()).rowOf(loose))
    }

    @Test
    fun `the notice pushes every row down`() {
        val offline = state.copy(showingSavedArticles = true)

        assertEquals(6, offline.rowOf(inFirst))
        assertEquals(9, offline.rowOf(loose))
    }

    @Test
    fun `a feed that is gone has no row`() {
        assertNull(state.rowOf(testNewsFeed(id = 99)))
    }
}
