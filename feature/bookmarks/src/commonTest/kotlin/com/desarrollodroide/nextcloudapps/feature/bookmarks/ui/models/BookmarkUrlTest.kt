package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The URL that comes out of the forms to create and edit a bookmark.
 *
 * The use case requires a scheme (`^(https?|ftp|file)://`). If "example.com" were sent as is, it would be rejected with
 * the form already closed and what was typed lost.
 */
class BookmarkUrlTest {

    @Test
    fun `without a scheme it is completed with https as when creating`() {
        assertEquals("https://example.com", normalizeUrl("example.com"))
        assertEquals("https://example.com/x?y=1", normalizeUrl("  example.com/x?y=1  "))
    }

    @Test
    fun `an existing scheme is respected`() {
        assertEquals("http://example.com", normalizeUrl("http://example.com"))
        assertEquals("https://example.com", normalizeUrl("https://example.com"))
        assertEquals("ftp://files.example.com", normalizeUrl("ftp://files.example.com"))
    }

    @Test
    fun `invalid input is rejected in the form and not in the use case`() {
        // The negative counterpart: without it, the test above would pass with code that accepted anything.
        assertNull(normalizeUrl(""))
        assertNull(normalizeUrl("   "))
        assertNull(normalizeUrl("https://"))
        assertNull(normalizeUrl("https:///path-only"))
    }

    @Test
    fun `an address with spaces inside is not valid`() {
        // The server rejects "https://qa example" with 400: the change would stay pending forever, with the app showing
        // a URL the server does not have.
        assertNull(normalizeUrl("qa example"))
        assertNull(normalizeUrl("https://qa example.com"))
        assertNull(normalizeUrl("example.com/a b"))
    }
}
