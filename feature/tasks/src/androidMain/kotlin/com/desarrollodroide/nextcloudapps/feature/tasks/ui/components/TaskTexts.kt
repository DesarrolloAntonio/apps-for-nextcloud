package com.desarrollodroide.nextcloudapps.feature.tasks.ui.components

import android.text.format.DateFormat
import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.format
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat.Frequency
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** "Today", "Tomorrow", "Tue, Jan 12" or, out of this year, "Jan 12, 2028". */
@Composable
internal fun TaskDate.dayText(now: TaskDate): String = when (epochDay - now.epochDay) {
    0L -> stringResource(UiR.string.common_today)
    1L -> stringResource(R.string.tasks_tomorrow)
    -1L -> stringResource(R.string.tasks_yesterday)
    else -> {
        val sameYear = LocalDate.ofEpochDay(epochDay).year == LocalDate.ofEpochDay(now.epochDay).year
        dayWith(if (sameYear) "EEEMMMd" else "yMMMd")
    }
}

/** @param fields what has to be told, in any order: each language has its own. */
internal fun TaskDate.dayWith(fields: String): String {
    val locale = Locale.getDefault()
    val pattern = DateFormat.getBestDateTimePattern(locale, fields)
    return LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern(pattern, locale))
        .replaceFirstChar { it.titlecase(locale) }
}

@Composable
internal fun TaskDate.timeText(): String? {
    val minute = minuteOfDay ?: return null
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
    return LocalTime.ofSecondOfDay(minute * 60L).with(pattern)
}

private fun LocalTime.with(pattern: String): String =
    format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

@Composable
internal fun TaskDate.fullText(now: TaskDate): String = listOfNotNull(dayText(now), timeText()).joinToString(", ")

/** "Every 2 weeks · Mon, Fri · until Jan 31, 2027" */
@Composable
internal fun TaskRepeat.text(): String {
    val end = until?.let { stringResource(R.string.tasks_repeat_until, TaskDate(it).dayWith("yMMMd")) }
        ?: count?.let { pluralStringResource(R.plurals.tasks_repeat_times, it, it) }
    return listOfNotNull(shortText(), end).joinToString(" · ")
}

/** Without its end. */
@Composable
internal fun TaskRepeat.shortText(): String {
    val often = when (every) {
        Frequency.DAY -> plural(R.plurals.tasks_every_days, interval)
        Frequency.WEEK -> plural(R.plurals.tasks_every_weeks, interval)
        Frequency.MONTH -> plural(R.plurals.tasks_every_months, interval)
        Frequency.YEAR -> plural(R.plurals.tasks_every_years, interval)
        Frequency.OTHER -> stringResource(R.string.tasks_repeats_other)
    }
    val months = months.joinToString(", ") { monthName(it) }.ifEmpty { null }
    return listOfNotNull(often, months, daysText()).joinToString(" · ")
}

/** Null when it is the day of the task, which is not told. */
@Composable
private fun TaskRepeat.daysText(): String? = when {
    // In part, it would say something else.
    !isWhole -> null
    monthDays.isNotEmpty() -> pluralStringResource(
        R.plurals.tasks_month_days, monthDays.size, monthDays.size, monthDays.joinToString(", ")
    )
    weekDays.isEmpty() -> null
    else -> position?.let { positionText(it, daysName(weekDays)) } ?: weekDays.joinToString(", ") { weekDayName(it) }
}

/** @param day from 1, Monday. */
internal fun weekDayName(day: Int, style: TextStyle = TextStyle.SHORT): String =
    DayOfWeek.of(day).getDisplayName(style, Locale.getDefault())

internal fun monthName(month: Int): String =
    Month.of(month).getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())

internal val EVERY_DAY = (1..7).toList()
internal val WORKDAYS = (1..5).toList()
internal val WEEKEND = listOf(6, 7)

@Composable
internal fun daysName(weekDays: List<Int>): String = when (weekDays) {
    EVERY_DAY -> stringResource(R.string.tasks_repeat_any_day)
    WORKDAYS -> stringResource(R.string.tasks_repeat_workday)
    WEEKEND -> stringResource(R.string.tasks_repeat_weekend_day)
    else -> weekDays.joinToString(", ") { weekDayName(it, TextStyle.FULL) }
}

/** "first Monday", "last weekday" */
@Composable
internal fun positionText(position: Int, days: String): String = stringResource(
    when (position) {
        1 -> R.string.tasks_repeat_first
        2 -> R.string.tasks_repeat_second
        3 -> R.string.tasks_repeat_third
        4 -> R.string.tasks_repeat_fourth
        5 -> R.string.tasks_repeat_fifth
        -2 -> R.string.tasks_repeat_last_but_one
        else -> R.string.tasks_repeat_last
    },
    days
)

/**
 * @param dates the ones of the task. With a whole day, the time of the reminder is told; with both, from which of them
 * it is counted.
 */
@Composable
internal fun TaskReminder.text(now: TaskDate, dates: TaskDates): String {
    at?.let { return it.fullText(now) }
    val minutes = minutesBefore ?: 0
    val date = if (isFromStart) dates.start else dates.due
    val text = if (date != null && date.minuteOfDay == null) wholeDayText(minutes) else timeText(minutes)
    val isPlain = date != null && (dates.start == null || dates.due == null)
    return when {
        isPlain -> text
        isFromStart -> stringResource(R.string.tasks_reminder_of_start, text)
        else -> stringResource(R.string.tasks_reminder_of_due, text)
    }
}

/** "1 day before, 9:00" */
@Composable
private fun wholeDayText(minutesBefore: Int): String {
    val moment = TaskDate(0).plusMinutes(-minutesBefore)
    val time = moment.timeText().orEmpty()
    val days = moment.epochDay.toInt()
    return when {
        days == 0 -> stringResource(R.string.tasks_reminder_same_day, time)
        days < 0 -> stringResource(R.string.tasks_reminder_days_at, timeText(-days * DAY), time)
        else -> stringResource(R.string.tasks_reminder_days_at, plural(R.plurals.tasks_days_after, days), time)
    }
}

@Composable
private fun timeText(minutesBefore: Int): String {
    val isAfter = minutesBefore < 0
    val minutes = abs(minutesBefore)
    return when {
        minutes == 0 -> stringResource(R.string.tasks_reminder_on_time)
        minutes % WEEK == 0 ->
            plural(if (isAfter) R.plurals.tasks_weeks_after else R.plurals.tasks_weeks_before, minutes / WEEK)
        minutes % DAY == 0 ->
            plural(if (isAfter) R.plurals.tasks_days_after else R.plurals.tasks_days_before, minutes / DAY)
        minutes % HOUR == 0 ->
            plural(if (isAfter) R.plurals.tasks_hours_after else R.plurals.tasks_hours_before, minutes / HOUR)
        else -> plural(if (isAfter) R.plurals.tasks_minutes_after else R.plurals.tasks_minutes_before, minutes)
    }
}

internal const val HOUR = 60
internal const val DAY = 24 * HOUR
internal const val WEEK = 7 * DAY

@Composable
internal fun statusText(status: TaskStatus): String = stringResource(
    when (status) {
        TaskStatus.NEEDS_ACTION -> R.string.tasks_status_needs_action
        TaskStatus.IN_PROCESS -> R.string.tasks_status_in_process
        TaskStatus.COMPLETED -> R.string.tasks_status_completed
        TaskStatus.CANCELLED -> R.string.tasks_status_cancelled
    }
)

@Composable
internal fun accessText(access: TaskAccess): String = stringResource(
    when (access) {
        TaskAccess.PUBLIC -> R.string.tasks_access_public
        TaskAccess.CONFIDENTIAL -> R.string.tasks_access_confidential
        TaskAccess.PRIVATE -> R.string.tasks_access_private
    }
)

@Composable
internal fun priorityText(priority: Int): String = stringResource(
    when (priority) {
        in 1..4 -> R.string.tasks_priority_high
        5 -> R.string.tasks_priority_medium
        else -> R.string.tasks_priority_low
    }
)

@Composable
private fun plural(@PluralsRes id: Int, count: Int) = pluralStringResource(id, count, count)

/** The pages named in a text. */
internal fun linksIn(text: String): List<String> =
    LINK.findAll(text).map { it.value.trimEnd('.', ',', ')', ';') }.toList()

private val LINK = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
