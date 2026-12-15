package com.desarrollodroide.nextcloudapps.model.news

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContentImageTest {

    @Test
    fun `an image that only contains the name of a tracker is shown`() {
        listOf(
            "https://static.example.com/photo.jpg",
            "https://example.com/wp-content/google-pixel-9-review.jpg",
            "https://example.com/statistics/chart.png?width=1x1",
            "https://example.com/blank-check.webp",
            "http://example.com/image"
        ).forEach { assertTrue(isContentImage(it), it) }
    }

    @Test
    fun `a tracker is not`() {
        listOf(
            "https://pixel.wp.com/b.gif?host=example.com",
            "https://stats.example.com/a.png",
            "https://example.com/1x1.gif",
            "https://example.com/img/spacer.gif?v=2",
            "https://example.com/pixel",
            "https://feeds.feedburner.com/~r/feed/~4/abc",
            "https://www.facebook.com/tr?id=1",
            "data:image/gif;base64,R0lGOD",
            ""
        ).forEach { assertFalse(isContentImage(it), it) }
    }
}
