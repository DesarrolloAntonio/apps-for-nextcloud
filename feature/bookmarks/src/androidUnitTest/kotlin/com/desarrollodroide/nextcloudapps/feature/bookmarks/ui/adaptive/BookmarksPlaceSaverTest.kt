package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.runtime.saveable.SaverScope
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksPlace
import java.io.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals

class BookmarksPlaceSaverTest {

    @Test
    fun `what is saved is what comes back`() {
        val places = listOf(
            BookmarksPlace(),
            BookmarksPlace(BookmarkFilter.SHARED_WITH_YOU, folderIds = listOf(3, -5), tags = setOf("a,b", "c"))
        )

        for (place in places) {
            // As in the real one, only what fits in a Bundle.
            val saved = with(BookmarksPlaceSaver) { SaverScope { it is Serializable }.save(place) }
            assertEquals(place, BookmarksPlaceSaver.restore(saved!!))
        }
    }
}
