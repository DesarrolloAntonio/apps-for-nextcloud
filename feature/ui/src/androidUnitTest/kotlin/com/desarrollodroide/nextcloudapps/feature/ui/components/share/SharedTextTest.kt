package com.desarrollodroide.nextcloudapps.feature.ui.components.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** [parseSharedText] y [SharedText.suggestedTitle]: el título de una nota o tarjeta compartida. */
class SharedTextTest {

    @Test
    fun given_selectedTextWithoutUrl_titleIsTheFirstLine() {
        val shared = parseSharedText(text = "Comprar pan\nY leche", subject = null)!!

        assertNull(shared.url)
        assertEquals("Comprar pan", shared.suggestedTitle())
        assertEquals("Comprar pan\nY leche", shared.text)
    }

    @Test
    fun given_chromeShare_titleIsTheSubject() {
        val shared = parseSharedText(text = "https://example.com/a", subject = "Página de ejemplo")!!

        assertEquals("https://example.com/a", shared.url)
        assertEquals("Página de ejemplo", shared.suggestedTitle())
    }

    @Test
    fun given_onlyUrl_titleFallsBackToTheUrl() {
        assertEquals("https://example.com", parseSharedText("https://example.com", null)!!.suggestedTitle())
    }

    @Test
    fun given_longText_titleIsCutToTheLimit() {
        val shared = parseSharedText(text = "x".repeat(300), subject = null)!!

        assertEquals(255, shared.suggestedTitle().length)
    }

    @Test
    fun given_blankText_returnsNull() {
        assertNull(parseSharedText(text = "   ", subject = "algo"))
        assertNull(parseSharedText(text = null, subject = null))
    }

    @Test
    fun given_safariShare_trackingParamsAreRemovedFromUrlAndText() {
        val raw = "https://www.google.com/search?q=minoxidil&client=safari&utm_campaign=safari_share_1"
        val shared = parseSharedText(text = "Mira $raw", subject = null)!!

        assertEquals("https://www.google.com/search?q=minoxidil&client=safari", shared.url)
        assertEquals("Mira https://www.google.com/search?q=minoxidil&client=safari", shared.text)
        assertEquals("Mira", shared.textWithoutUrl)
    }

    @Test
    fun given_onlyTrackingParams_queryDisappearsAndFragmentStays() {
        assertEquals("https://x.com/a#b", withoutTracking("https://x.com/a?utm_source=t&fbclid=1#b"))
    }

    @Test
    fun given_urlWithoutTracking_itIsUnchanged() {
        val url = "https://x.com/a?id=3&UTMX=1"
        assertEquals(url, withoutTracking(url))
        assertEquals("https://x.com/", withoutTracking("https://x.com/"))
    }
}
