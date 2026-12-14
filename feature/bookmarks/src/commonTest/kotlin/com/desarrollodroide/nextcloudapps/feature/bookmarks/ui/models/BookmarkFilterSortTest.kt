package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Where it makes sense to offer the sort picker.
 */
class BookmarkFilterSortTest {

    @Test
    fun `views whose order is really applied offer it`() {
        listOf(
            BookmarkFilter.ALL,
            BookmarkFilter.ROOT,
            BookmarkFilter.ARCHIVED,
            BookmarkFilter.UNTAGGED
        ).forEach { assertTrue(it.supportsSorting, "$it should offer sorting") }
    }

    @Test
    fun `fixed-order views and the ones straight from the server do not`() {
        // The negative counterpart: without it, "they offer it" would pass with a constant `true`,
        // which is exactly how it used to be — the menu opened on Recent and the list did not change.
        listOf(
            BookmarkFilter.RECENT,
            BookmarkFilter.FREQUENTLY_CLICKED,
            BookmarkFilter.SHARED_WITH_YOU,
            BookmarkFilter.DUPLICATED,
            BookmarkFilter.BROKEN_LINKS,
            BookmarkFilter.TRASH
        ).forEach { assertFalse(it.supportsSorting, "$it does not apply the chosen order") }
    }

    @Test
    fun `no filter is forgotten`() {
        // If a new filter is added tomorrow, this test forces a decision on which side it falls.
        assertEquals(10, BookmarkFilter.entries.size)
    }
}
