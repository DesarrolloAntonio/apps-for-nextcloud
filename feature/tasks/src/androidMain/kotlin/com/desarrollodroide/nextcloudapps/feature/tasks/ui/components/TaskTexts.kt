package com.desarrollodroide.nextcloudapps.feature.tasks.ui.components

import android.text.format.DateFormat
import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.format
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat.Frequency
import com.desarrollodroide.nextcloudapps.tasks.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.desarrollodroide.nextcloudapps.ui.R as UiR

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

@Composable
internal fun TaskRepeat.text(): String {
    val every = when (every) {
        Frequency.DAY -> R.plurals.tasks_every_days
        Frequency.WEEK -> R.plurals.tasks_every_weeks
        Frequency.MONTH -> R.plurals.tasks_every_months
        Frequency.YEAR -> R.plurals.tasks_every_years
        Frequency.OTHER -> return stringResource(R.string.tasks_repeats_other)
    }
    return plural(every, interval)
}

@Composable
internal fun TaskReminder.text(now: TaskDate): String {
    at?.let { return it.fullText(now) }
    val minutes = minutesBefore ?: 0
    return when {
        minutes == 0 -> stringResource(R.string.tasks_reminder_on_time)
        minutes < 0 -> plural(R.plurals.tasks_minutes_after, -minutes)
        minutes % (24 * 60) == 0 -> plural(R.plurals.tasks_days_before, minutes / (24 * 60))
        minutes % 60 == 0 -> plural(R.plurals.tasks_hours_before, minutes / 60)
        else -> plural(R.plurals.tasks_minutes_before, minutes)
    }
}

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
