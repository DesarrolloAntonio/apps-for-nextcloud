package com.desarrollodroide.nextcloudapps.feature.bookmarks.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** [parseSharedLink]: what arrives when a link is shared from another app. */
class SharedLinkTest {

    @Test
    fun given_chromeShare_urlInTextAndTitleInSubject() {
        // Chrome sends the bare URL in EXTRA_TEXT and the page title in EXTRA_SUBJECT.
        val link = parseSharedLink(text = "https://kotlinlang.org/docs/", subject = "Kotlin Docs")

        assertEquals(SharedLink("https://kotlinlang.org/docs/", "Kotlin Docs"), link)
    }

    @Test
    fun given_textWithTitleAndUrl_titleComesFromTheRestOfTheText() {
        val link = parseSharedLink(text = "A very good article https://example.com/a?x=1", subject = null)

        assertEquals(SharedLink("https://example.com/a?x=1", "A very good article"), link)
    }

    @Test
    fun given_urlFollowedByPunctuation_punctuationIsNotPartOfTheUrl() {
        val link = parseSharedLink(text = "Look at this: (https://example.com/page).", subject = null)

        assertEquals("https://example.com/page", link?.url)
    }

    @Test
    fun given_subjectPresent_itWinsOverTheSurroundingText() {
        val link = parseSharedLink(text = "Look at this https://example.com", subject = "  Title  ")

        assertEquals("Title", link?.title)
    }

    @Test
    fun given_onlyUrl_titleIsNull() {
        assertNull(parseSharedLink(text = "https://example.com", subject = null)?.title)
    }

    @Test
    fun given_textWithoutUrl_returnsNull() {
        assertNull(parseSharedLink(text = "just text, no link", subject = "something"))
        assertNull(parseSharedLink(text = null, subject = null))
    }
}
