package com.desarrollodroide.nextcloudapps.feature.news.ui.models

import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.testNewsItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArticlePreviewTest {

    private fun thumbnail(body: String?) = ArticlePreview(testNewsItem(body = body)).thumbnailUrl

    // MARK: - The image

    @Test
    fun `the image that the feed gives goes first`() {
        val item = testNewsItem(body = """<img src="https://example.org/body.jpg">""")
            .copy(enclosureLink = "https://example.org/attached.jpg", enclosureMime = "image/jpeg")

        assertEquals("https://example.org/attached.jpg", ArticlePreview(item).thumbnailUrl)
        assertEquals(
            "https://example.org/media.jpg",
            ArticlePreview(item.copy(mediaThumbnail = "https://example.org/media.jpg")).thumbnailUrl
        )
        assertEquals("https://example.org/attached.jpg", ArticlePreview(item.copy(mediaThumbnail = " ")).thumbnailUrl)
    }

    @Test
    fun `an attachment that is not an image is not one`() {
        val podcast = testNewsItem(body = null)
            .copy(enclosureLink = "https://example.org/episode.mp3", enclosureMime = "audio/mpeg")

        assertNull(ArticlePreview(podcast).thumbnailUrl)
    }

    @Test
    fun `a photo of a Pixel is not a tracker`() {
        val photo = "https://example.org/pixel-9-review.jpg"

        assertEquals(photo, thumbnail("""<p>Text</p><img class="wide" src="$photo">"""))
    }

    @Test
    fun `after a tracker comes the first image to see`() {
        val body = """<img src="https://pixel.wp.com/g.gif?a=1"><img src='https://example.org/a.jpg'>""" +
            """<img src="https://example.org/b.jpg">"""

        assertEquals("https://example.org/a.jpg", thumbnail(body))
    }

    @Test
    fun `with only trackers or no text there is no image`() {
        assertNull(thumbnail("""<img src="https://example.org/1x1.gif"><img src="data:image/gif;base64,R0lGOD">"""))
        assertNull(thumbnail("<p>Just text</p>"))
        assertNull(thumbnail(null))
    }

    // MARK: - The summary

    @Test
    fun `the paragraphs of the summary do not stick together`() {
        val item = testNewsItem(body = "<p>One.</p><p>Two\n\n &amp; three</p>")

        assertEquals("One. Two & three", ArticlePreview(item).summary(maxLength = 100))
        assertEquals("One.", ArticlePreview(item).summary(maxLength = 4))
        assertEquals("", ArticlePreview(testNewsItem(body = null)).summary(maxLength = 100))
    }

    // MARK: - An article that is only a link

    @Test
    fun `an article without prose is its link`() {
        val body = """<p>Article URL: <a href="https://example.org/a">https://example.org/a</a></p>""" +
            """<p>Comments URL: <a href="https://news.example/1">https://news.example/1</a></p>""" +
            "<p>Points: 120</p><p># Comments: 43</p>"

        val item = testNewsItem(url = "https://example.org/a", body = body)
        assertEquals("https://example.org/a", ArticlePreview(item).linkUrl)
        assertEquals("https://example.org/a", ArticlePreview(item.copy(body = null)).linkUrl)
    }

    @Test
    fun `with something to read or without an address it is not a link`() {
        assertNull(ArticlePreview(testNewsItem(body = "<p>A sentence that says something.</p>")).linkUrl)
        assertNull(ArticlePreview(testNewsItem(url = null, body = "Points: 3")).linkUrl)
        assertNull(ArticlePreview(testNewsItem(url = "", body = "Points: 3")).linkUrl)
    }
}
