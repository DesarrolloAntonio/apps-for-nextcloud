package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import kotlin.test.Test
import kotlin.test.assertTrue

class ArticleDateTest {

    @Test
    fun `the month is abbreviated in mixed case`() {
        // 2024-01-15T12:00:00Z: mid-month, so the month and year are the same in every time zone.
        val formatted = formatArticleDate(1_705_320_000)

        assertTrue(" Jan 2024 at " in formatted, "was: $formatted")
    }
}
