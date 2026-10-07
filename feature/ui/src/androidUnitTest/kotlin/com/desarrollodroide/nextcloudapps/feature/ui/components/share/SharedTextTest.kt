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
}
