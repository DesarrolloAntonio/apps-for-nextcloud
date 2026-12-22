package com.desarrollodroide.nextcloudapps.feature.deck.utils

import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils.UpcomingCategory
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlin.test.assertNull
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class DateUtilsTest {

    private val zone = TimeZone.currentSystemDefault()
    private val today = Clock.System.now().toLocalDateTime(zone).date

    /** Noon, [days] days from today, as the server sends it. */
    private fun inDays(days: Int): String = today.plus(DatePeriod(days = days)).atTime(LocalTime(12, 0)).iso()

    private fun LocalDateTime.iso(): String = toInstant(zone).toString()

    @Test
    fun `each date falls in its section of the upcoming cards`() {
        assertEquals(UpcomingCategory.OVERDUE, DateUtils.getUpcomingCategory(inDays(-1)))
        assertEquals(UpcomingCategory.TODAY, DateUtils.getUpcomingCategory(today.atTime(LocalTime(23, 59, 59)).iso()))
        assertEquals(UpcomingCategory.TOMORROW, DateUtils.getUpcomingCategory(inDays(1)))
        assertEquals(UpcomingCategory.NEXT_7_DAYS, DateUtils.getUpcomingCategory(inDays(7)))
        assertEquals(UpcomingCategory.LATER, DateUtils.getUpcomingCategory(inDays(8)))
        assertEquals(UpcomingCategory.NO_DUE_DATE, DateUtils.getUpcomingCategory(null))
        assertEquals(UpcomingCategory.NO_DUE_DATE, DateUtils.getUpcomingCategory("not a date"))
    }

    @Test
    fun `a card due a moment ago is overdue even if it is still today`() {
        val aMomentAgo = (Clock.System.now() - 1.minutes).toString()

        assertTrue(DateUtils.isOverdue(aMomentAgo))
        assertEquals(0, DateUtils.getProximityLevel(aMomentAgo))
    }

    @Test
    fun `the week filter counts from today to seven days from now`() {
        assertTrue(DateUtils.isDueWithinDays(inDays(0), days = 7))
        assertTrue(DateUtils.isDueWithinDays(inDays(7), days = 7))
        assertFalse(DateUtils.isDueWithinDays(inDays(8), days = 7))
        assertFalse(DateUtils.isDueWithinDays(inDays(-1), days = 7))
        assertFalse(DateUtils.isDueWithinDays(null, days = 7))
    }

    @Test
    fun `the distance to the date is written with its plural`() {
        assertEquals(UiMessage.DATE_DAYS_AGO.count(1), DateUtils.formatRelativeTime(inDays(-1)))
        assertEquals(UiMessage.DATE_DAYS_AGO.count(2), DateUtils.formatRelativeTime(inDays(-2)))
        assertEquals(UiMessage.DATE_MONTHS_AGO.count(1), DateUtils.formatRelativeTime(inDays(-31)))
        assertEquals(UiMessage.DATE_TOMORROW.text(), DateUtils.formatRelativeTime(inDays(1)))
        assertEquals(UiMessage.DATE_IN_DAYS.count(7), DateUtils.formatRelativeTime(inDays(7)))
        assertEquals(UiMessage.DATE_IN_WEEKS.count(1), DateUtils.formatRelativeTime(inDays(8)))
        assertEquals(UiMessage.DATE_IN_WEEKS.count(4), DateUtils.formatRelativeTime(inDays(30)))
        assertEquals(UiMessage.DATE_IN_MONTHS.count(2), DateUtils.formatRelativeTime(inDays(60)))
        assertNull(DateUtils.formatRelativeTime("not a date"))
    }

    @Test
    fun `dates are written with two digits`() {
        assertEquals("05/02", DateUtils.formatDueDate("2020-02-05T12:00:00+00:00"))
        assertEquals("05/02", DateUtils.formatTimestamp(1_580_904_000))
    }
}
