package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

@OptIn(ExperimentalTime::class)
class ArticleAgeTest {

    /** How old an article of [published] is at [now]. */
    private fun age(published: String, now: String = "2026-03-20T12:00:00Z") =
        ArticleAge.of(Instant.parse(published).epochSeconds, Instant.parse(now), TimeZone.UTC)

    @Test
    fun `the hours are the ones that have passed and not the ones of the clock`() {
        assertEquals(ArticleAge.Hours(1), age("2026-03-20T10:59:00Z"))
        assertEquals(ArticleAge.Hours(1), age("2026-03-20T10:01:00Z"))
        assertEquals(ArticleAge.Hours(2), age("2026-03-20T10:00:00Z"))
    }

    @Test
    fun `under an hour it says the minutes`() {
        assertEquals(ArticleAge.JustNow, age("2026-03-20T11:59:30Z"))
        assertEquals(ArticleAge.Minutes(1), age("2026-03-20T11:59:00Z"))
        assertEquals(ArticleAge.Minutes(59), age("2026-03-20T11:01:00Z"))
    }

    @Test
    fun `an article with a date to come has just come out`() {
        assertEquals(ArticleAge.JustNow, age("2026-03-20T18:00:00Z"))
        assertEquals(ArticleAge.JustNow, age("2026-03-21T12:00:00Z"))
        assertEquals(ArticleAge.JustNow, age("2027-01-01T00:00:00Z"))
    }

    @Test
    fun `the days are the ones of the calendar`() {
        assertEquals(ArticleAge.Yesterday, age("2026-03-19T23:59:00Z"))
        assertEquals(ArticleAge.Days(2), age("2026-03-18T23:59:00Z"))
        assertEquals(ArticleAge.Days(6), age("2026-03-14T00:00:00Z"))
    }

    @Test
    fun `from a week on it says the date`() {
        assertEquals(ArticleAge.ThisYear(LocalDate(2026, 3, 13)), age("2026-03-13T12:00:00Z"))
        assertEquals(ArticleAge.Older(LocalDate(2025, 12, 31)), age("2025-12-31T12:00:00Z"))
    }

    @Test
    fun `a date out of range has no age`() {
        assertNull(ArticleAge.of(Long.MAX_VALUE))
    }
}
