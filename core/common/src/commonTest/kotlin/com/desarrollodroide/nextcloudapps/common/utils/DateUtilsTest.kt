package com.desarrollodroide.nextcloudapps.common.utils

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.ExperimentalTime

/**
 * [DateUtils.formatServerDateTime] exists because callers used to **split the string** at the `T`
 * and keep the time, throwing away the offset. The server sends UTC, so a comment written at 07:48
 * in Madrid showed as 05:48 — two hours in the past, right under a "Modified 07:47" that was local.
 *
 * The tests cannot pin a concrete time because it depends on the time zone they run in, so they
 * check what is invariant: the result is **the instant converted to the system zone**, not the
 * characters of the input string.
 */
@OptIn(ExperimentalTime::class)
class DateUtilsTest {

    @Test
    fun `converts to the device zone - does not copy the time from the string`() {
        val iso = "2026-09-03T05:48:58+00:00"

        val formatted = DateUtils.formatServerDateTime(iso)

        assertEquals(expected(iso), formatted)
    }

    @Test
    fun `two strings with the SAME instant and a different offset give the same result`() {
        // The mutant this kills: cutting the string gives "05:48" for the first and "07:48" for the
        // second, although they are the same moment.
        val inUtc = "2026-09-03T05:48:58+00:00"
        val inMadrid = "2026-09-03T07:48:58+02:00"

        assertEquals(
            DateUtils.formatServerDateTime(inUtc),
            DateUtils.formatServerDateTime(inMadrid),
            "same instant: it must be rendered the same"
        )
    }

    @Test
    fun `a trailing Z is understood too`() {
        val iso = "2024-01-15T10:30:00Z"

        assertEquals(expected(iso), DateUtils.formatServerDateTime(iso))
    }

    @Test
    fun `a string that is not a date is returned unchanged`() {
        // With an odd format it must not break the screen.
        assertEquals("not a date", DateUtils.formatServerDateTime("not a date"))
    }

    /** The same calculation done by hand, so the test does not pin a concrete time zone. */
    private fun expected(iso: String): String {
        val local = Instant.parse(iso).toLocalDateTime(TimeZone.currentSystemDefault())
        val month = local.monthNumber.toString().padStart(2, '0')
        val day = local.dayOfMonth.toString().padStart(2, '0')
        val hour = local.hour.toString().padStart(2, '0')
        val minute = local.minute.toString().padStart(2, '0')
        return "${local.year}-$month-$day $hour:$minute"
    }
}
