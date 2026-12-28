package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * A date as the file of a task tells it, which is not only a moment: it may be a whole day, a time in some zone, or the
 * same time wherever one is. It is kept so, because the zone of the device may be another one tomorrow.
 *
 * @property time null when it is for the whole day.
 * @property zone the name the file gives, [UTC], or null if it does not say.
 */
internal data class IcsDate(val day: LocalDate, val time: LocalTime? = null, val zone: String? = null) {

    @OptIn(ExperimentalTime::class)
    fun inZone(device: TimeZone): TaskDate {
        if (time == null) return TaskDate(day.toEpochDays())
        val from = zone?.let(::zoneNamed) ?: device
        val here: LocalDateTime = if (from == device) day.atTime(time) else {
            day.atTime(time).toInstant(from).toLocalDateTime(device)
        }
        return TaskDate(here.date.toEpochDays(), here.hour * 60 + here.minute)
    }

    /**
     * The day it is for whoever set it. One in universal time was set in the zone of a device, where it may be another
     * day: this [device] is taken for it.
     */
    fun dayIn(device: TimeZone): LocalDate =
        if (zone == UTC) LocalDate.fromEpochDays(inZone(device).epochDay) else day

    /** The same time so many days later, also if the clocks change meanwhile. */
    @OptIn(ExperimentalTime::class)
    fun plusDays(days: Long, device: TimeZone): IcsDate {
        if (time == null || zone != UTC) return copy(day = day.plus(days, DateTimeUnit.DAY))
        val here = day.atTime(time).toInstant(TimeZone.UTC).toLocalDateTime(device)
        val then = here.date.plus(days, DateTimeUnit.DAY).atTime(here.time).toInstant(device)
        return of(then)
    }

    /** Whether it is still in time for [until], where a series ends. */
    @OptIn(ExperimentalTime::class)
    fun isWithin(until: IcsDate, device: TimeZone): Boolean {
        if (until.time == null) return dayIn(device) <= until.day
        if (time == null) {
            // Some write the last day with a zero hour, and others the moment it begins where they are.
            return day <= if (until.time == LocalTime(0, 0)) until.day else until.dayIn(device)
        }
        return moment(device) <= until.copy(zone = until.zone ?: zone).moment(device)
    }

    @OptIn(ExperimentalTime::class)
    fun isAfter(other: IcsDate, device: TimeZone): Boolean = moment(device) > other.moment(device)

    @OptIn(ExperimentalTime::class)
    private fun moment(device: TimeZone): Instant =
        day.atTime(time ?: LocalTime(0, 0)).toInstant(zone?.let(::zoneNamed) ?: device)

    /** For a column of the database: `2026-12-24`, `2026-12-24T17:00` and the zone after a space. */
    fun toStored(): String = when {
        time == null -> day.toString()
        zone == null -> "${day}T$time"
        else -> "${day}T$time $zone"
    }

    /** The value of its line: `20261224`, `20261224T170000Z`. The zone, if it is another one, goes before the colon. */
    fun toIcs(): String {
        val date = day.toString().replace("-", "")
        if (time == null) return date
        val clock = listOf(time.hour, time.minute, time.second).joinToString("") { it.toString().padStart(2, '0') }
        return "${date}T$clock" + if (zone == UTC) "Z" else ""
    }

    companion object {
        const val UTC = "UTC"

        fun of(line: IcsLine): IcsDate? {
            val match = VALUE.matchEntire(line.value.trim()) ?: return null
            val (year, month, day, hour, minute, second, utc) = match.destructured
            return runCatching {
                val date = LocalDate(year.toInt(), month.toInt(), day.toInt())
                if (hour.isEmpty()) IcsDate(date) else IcsDate(
                    day = date,
                    time = LocalTime(hour.toInt(), minute.toInt(), second.ifEmpty { "0" }.toInt().coerceAtMost(59)),
                    zone = if (utc.isNotEmpty()) UTC else line.parameter("TZID")?.takeIf { it.isNotBlank() }
                )
            }.getOrNull()
        }

        /**
         * What the user has chosen on this [device].
         *
         * @param like what there was before. Its zone is kept: a task that repeats at nine in Berlin would move an
         * hour when the clocks change if it was told in another one.
         */
        @OptIn(ExperimentalTime::class)
        fun chosen(date: TaskDate, device: TimeZone, like: IcsDate?): IcsDate {
            val day = LocalDate.fromEpochDays(date.epochDay)
            val minutes = date.minuteOfDay ?: return IcsDate(day)
            val time = LocalTime(minutes / 60, minutes % 60)
            val name = if (like?.time == null) UTC else like.zone
            // Without a zone it is the time wherever one is, and one that is not known was read so too.
            val zone = name?.let(::zoneNamed) ?: return IcsDate(day, time, name)
            val there = day.atTime(time).toInstant(device).toLocalDateTime(zone)
            return IcsDate(there.date, there.time, name)
        }

        @OptIn(ExperimentalTime::class)
        fun of(moment: Instant): IcsDate {
            val there = moment.toLocalDateTime(TimeZone.UTC)
            return IcsDate(there.date, LocalTime(there.hour, there.minute, there.second), UTC)
        }

        fun stored(text: String): IcsDate? = runCatching {
            val moment = text.substringBefore(' ')
            val time = moment.substringAfter('T', missingDelimiterValue = "")
            IcsDate(
                day = LocalDate.parse(moment.substringBefore('T')),
                time = if (time.isEmpty()) null else LocalTime.parse(time),
                zone = text.substringAfter(' ', missingDelimiterValue = "").ifEmpty { null }
            )
        }.getOrNull()

        /** Some apps put something before the name, as in `/citadel.org/20210210_1/Europe/Berlin`. */
        private fun zoneNamed(name: String): TimeZone? {
            val parts = name.trim('/').split('/')
            return (0..parts.lastIndex).firstNotNullOfOrNull { from ->
                val candidate = parts.drop(from).joinToString("/")
                // One word alone may be anything, unless it is all there is.
                if (from > 0 && '/' !in candidate) null else runCatching { TimeZone.of(candidate) }.getOrNull()
            }
        }

        private val VALUE = Regex("""(\d{4})(\d{2})(\d{2})(?:T(\d{2})(\d{2})(\d{2})?(Z)?)?""")
    }
}
