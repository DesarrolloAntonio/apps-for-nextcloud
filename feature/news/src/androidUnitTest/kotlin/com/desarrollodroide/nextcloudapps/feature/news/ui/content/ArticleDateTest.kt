package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArticleDateTest {

    private val deviceLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    // 2024-01-15T12:00:00Z: mid-month, so the month and year are the same in every time zone.
    private fun date(locale: Locale): String {
        Locale.setDefault(locale)
        return assertNotNull(articleDateAndTime(1_705_320_000)).first
    }

    @Test
    fun `the month is abbreviated in the language of the device`() {
        assertTrue(date(Locale.US).endsWith(" Jan 2024"))
        assertTrue(date(Locale.forLanguageTag("es")).endsWith(" ene 2024"))
    }

    @Test
    fun `a date out of range gives no text`() {
        assertNull(articleDateAndTime(Long.MAX_VALUE))
    }
}
