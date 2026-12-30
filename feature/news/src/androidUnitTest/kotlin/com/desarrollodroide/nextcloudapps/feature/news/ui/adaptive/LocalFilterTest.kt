package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.runtime.mutableStateOf
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.testNewsFeed
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.testNewsItem
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalFilterTest {

    private val before = NewsUiState(
        selectedFeed = testNewsFeed(),
        items = listOf(testNewsItem(id = 2, starred = true), testNewsItem(id = 1, starred = true))
    )
    private val after = before.copy(
        items = listOf(testNewsItem(id = 2, unread = false, starred = false), testNewsItem(id = 1, starred = true))
    )

    private fun localFilter(filter: NewsFilter) = LocalFilter(mutableStateOf(filter), mutableStateOf(emptySet()))

    private fun LocalFilter.ids(state: NewsUiState) = state.listedItems(filter, keptIds).map { it.id }

    @Test
    fun `what is read stays until the next refresh`() {
        val unread = localFilter(NewsFilter.UNREAD)
        unread.keepUnread(before)
        unread.keepUnread(after)
        assertEquals(listOf(2L, 1L), unread.ids(after))

        unread.forgetRead(after)
        assertEquals(listOf(1L), unread.ids(after))
        // And what is read from then on stays too.
        val allRead = after.copy(items = after.items.map { it.copy(unread = false) })
        assertEquals(listOf(1L), unread.ids(allRead))
    }

    @Test
    fun `an article leaves Starred with its star`() {
        val starred = localFilter(NewsFilter.STARRED)
        starred.keepUnread(before)
        assertEquals(listOf(2L, 1L), starred.ids(before))
        assertEquals(listOf(1L), starred.ids(after))
    }
}
