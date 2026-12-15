package com.desarrollodroide.nextcloudapps.feature.deck.utils

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Dates of the cards. The server sends them in ISO-8601 and they are shown in the device's time zone. */
@OptIn(ExperimentalTime::class)
object DateUtils {

    /** The sections of the upcoming cards. */
    enum class UpcomingCategory {
        OVERDUE,
        TODAY,
        TOMORROW,
        NEXT_7_DAYS,
        LATER,
        NO_DUE_DATE
    }

    /** "14:30" if it is today, "25/12" otherwise. */
    fun formatDueDate(dateString: String?): String = parse(dateString)?.shortFormat().orEmpty()

    /** The same for a date in epoch seconds. */
    fun formatTimestamp(timestamp: Long): String = Instant.fromEpochSeconds(timestamp).shortFormat()

    /** "today at 14:30" or "25/12/2026". */
    fun formatDateTime(dateString: String?): String {
        val local = parse(dateString)?.toLocal() ?: return dateString.orEmpty()
        return if (local.date == today()) "today at ${local.clock()}" else "${local.dayAndMonth()}/${local.year}"
    }

    fun isOverdue(dateString: String?): Boolean = parse(dateString)?.let { it < Clock.System.now() } ?: false

    fun isToday(dateString: String?): Boolean = localDate(dateString) == today()

    /** True if it falls between today and [days] days from now, both included. */
    fun isDueWithinDays(dateString: String?, days: Int): Boolean {
        val date = localDate(dateString) ?: return false
        return date in today()..today().plusDays(days)
    }

    /** How close the date is, for its color: 0 overdue, 1 today, 2 tomorrow, 3 later or with no date. */
    fun getProximityLevel(dateString: String?): Int = when (getUpcomingCategory(dateString)) {
        UpcomingCategory.OVERDUE -> 0
        UpcomingCategory.TODAY -> 1
        UpcomingCategory.TOMORROW -> 2
        else -> 3
    }

    fun getUpcomingCategory(dateString: String?): UpcomingCategory {
        val instant = parse(dateString) ?: return UpcomingCategory.NO_DUE_DATE
        val date = instant.toLocal().date
        val today = today()
        return when {
            instant < Clock.System.now() -> UpcomingCategory.OVERDUE
            date == today -> UpcomingCategory.TODAY
            date == today.plusDays(1) -> UpcomingCategory.TOMORROW
            date <= today.plusDays(7) -> UpcomingCategory.NEXT_7_DAYS
            else -> UpcomingCategory.LATER
        }
    }

    /** "in 4 days", "2 months ago", "at 14:30" if it is today. */
    fun formatRelativeTime(dateString: String?): String {
        val local = parse(dateString)?.toLocal() ?: return ""
        val days = (local.date.toEpochDays() - today().toEpochDays()).toInt()
        return when {
            days < -30 -> "${count(-days / 30, "month")} ago"
            days < 0 -> "${count(-days, "day")} ago"
            days == 0 -> "at ${local.clock()}"
            days == 1 -> "tomorrow"
            days <= 7 -> "in $days days"
            days <= 30 -> "in ${count(days / 7, "week")}"
            else -> "in ${count(days / 30, "month")}"
        }
    }

    private fun parse(dateString: String?): Instant? =
        if (dateString.isNullOrBlank()) null else runCatching { Instant.parse(dateString) }.getOrNull()

    private fun localDate(dateString: String?): LocalDate? = parse(dateString)?.toLocal()?.date

    private fun today(): LocalDate = Clock.System.now().toLocal().date

    private fun Instant.toLocal(): LocalDateTime = toLocalDateTime(TimeZone.currentSystemDefault())

    private fun Instant.shortFormat(): String =
        toLocal().let { if (it.date == today()) it.clock() else it.dayAndMonth() }

    private fun LocalDate.plusDays(days: Int): LocalDate = plus(DatePeriod(days = days))

    private fun LocalDateTime.clock(): String = "${hour.twoDigits()}:${minute.twoDigits()}"

    private fun LocalDateTime.dayAndMonth(): String = "${day.twoDigits()}/${month.number.twoDigits()}"

    private fun Int.twoDigits(): String = toString().padStart(2, '0')

    private fun count(n: Int, unit: String): String = if (n == 1) "1 $unit" else "$n ${unit}s"
}
