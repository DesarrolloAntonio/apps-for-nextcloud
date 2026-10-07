package com.desarrollodroide.nextcloudapps.feature.bookmarks.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** [parseSharedLink]: lo que llega al compartir un enlace desde otra app. */
class SharedLinkTest {

    @Test
    fun given_chromeShare_urlInTextAndTitleInSubject() {
        // Chrome manda la URL sola en EXTRA_TEXT y el título de la página en EXTRA_SUBJECT.
        val link = parseSharedLink(text = "https://kotlinlang.org/docs/", subject = "Kotlin Docs")

        assertEquals(SharedLink("https://kotlinlang.org/docs/", "Kotlin Docs"), link)
    }

    @Test
    fun given_textWithTitleAndUrl_titleComesFromTheRestOfTheText() {
        val link = parseSharedLink(text = "Un artículo muy bueno https://example.com/a?x=1", subject = null)

        assertEquals(SharedLink("https://example.com/a?x=1", "Un artículo muy bueno"), link)
    }

    @Test
    fun given_urlFollowedByPunctuation_punctuationIsNotPartOfTheUrl() {
        val link = parseSharedLink(text = "Mira esto: (https://example.com/page).", subject = null)

        assertEquals("https://example.com/page", link?.url)
    }

    @Test
    fun given_subjectPresent_itWinsOverTheSurroundingText() {
        val link = parseSharedLink(text = "Mira esto https://example.com", subject = "  Título  ")

        assertEquals("Título", link?.title)
    }

    @Test
    fun given_onlyUrl_titleIsNull() {
        assertNull(parseSharedLink(text = "https://example.com", subject = null)?.title)
    }

    @Test
    fun given_textWithoutUrl_returnsNull() {
        assertNull(parseSharedLink(text = "sólo texto, sin enlace", subject = "algo"))
        assertNull(parseSharedLink(text = null, subject = null))
    }
}
