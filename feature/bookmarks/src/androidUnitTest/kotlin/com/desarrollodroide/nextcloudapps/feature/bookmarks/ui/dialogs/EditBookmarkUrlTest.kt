package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The URL that comes out of the edit dialog.
 *
 * The use case requires a scheme (`^(https?|ftp|file)://`). The dialog used to send whatever the
 * user had typed: "example.com" went out and was rejected, the dialog had already closed — the
 * typed text lost — and the list was replaced by a full-screen error.
 */
class EditBookmarkUrlTest {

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
    fun `invalid input is rejected in the dialog and not in the use case`() {
        // The negative counterpart: without it, "it is completed" would pass with code that accepted
        // anything, and we would be back to the full-screen error.
        assertNull(normalizeUrl(""))
        assertNull(normalizeUrl("   "))
        assertNull(normalizeUrl("https://"))
        assertNull(normalizeUrl("https:///path-only"))
    }

    @Test
    fun `an address with spaces inside is not valid`() {
        // "qa example" used to pass as "https://qa example", the server rejected it with 400 and the
        // change stayed pending forever ("1 change couldn't sync yet — will retry") with the app
        // showing a URL the server never had.
        assertNull(normalizeUrl("qa example"))
        assertNull(normalizeUrl("https://qa example.com"))
        assertNull(normalizeUrl("example.com/a b"))
    }
}
