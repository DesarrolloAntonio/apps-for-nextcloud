package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class BookmarkDomainTest {

    @Test
    fun `the domain goes without the scheme nor the path`() {
        assertEquals("example.com", domainOf("https://www.example.com/a/page?b=c"))
        assertEquals("docs.example.com", domainOf("http://docs.example.com"))
    }

    @Test
    fun `there is always a letter for the icon`() {
        assertEquals("E", domainInitial("https://www.example.com"))
        assertEquals("B", domainInitial("https://"))
    }
}
