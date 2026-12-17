package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import kotlin.test.Test
import kotlin.test.assertEquals

class BookmarkTagsTest {

    @Test
    fun `saving without touching the tags leaves them as they were`() {
        val tags = listOf("a,b", "c", "one, two, three", "a")

        assertEquals(tags, parseTags(joinTags(tags), known = tags))
    }

    @Test
    fun `a tag added to one that has a comma does not split it`() {
        assertEquals(listOf("a,b", "new", "other"), parseTags("a,b, new,other", known = listOf("a,b")))
    }

    @Test
    fun `a comma in what is new separates two tags`() {
        assertEquals(listOf("x", "y"), parseTags(" x ,, y,x ", known = listOf("a,b")))
    }

    @Test
    fun `part of a known tag is not the tag`() {
        assertEquals(listOf("a", "c"), parseTags("a, c", known = listOf("a,b")))
    }
}
