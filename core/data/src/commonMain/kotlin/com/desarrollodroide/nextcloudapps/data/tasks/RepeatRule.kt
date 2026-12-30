package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat.Frequency
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus

/**
 * How a task repeats, as the calendars tell it (RFC 5545): `FREQ=MONTHLY;BYDAY=-1FR` is the last Friday of each month.
 *
 * Only by days: what repeats by the hour, or in some way that is not here, is not read at all. A wrong date would be
 * worse than none.
 *
 * @property count how many times are left, this one too.
 * @property until as the file has it.
 */
internal class RepeatRule private constructor(
    private val every: Every,
    private val interval: Int,
    private val weekStart: DayOfWeek,
    private val months: Set<Int>,
    private val monthDays: Set<Int>,
    private val weekDays: Set<WeekDay>,
    private val positions: Set<Int>,
    val count: Int?,
    val until: IcsDate?
) {
    private enum class Every { DAY, WEEK, MONTH, YEAR }

    /** @property nth which of them, from the end if it is negative: the last Friday is -1. Null for all. */
    private data class WeekDay(val day: DayOfWeek, val nth: Int?)

    /** Whether both repeat on the same days, however they are written and however many times are left. */
    fun isLike(other: RepeatRule): Boolean = every == other.every && interval == other.interval &&
        (weekStart == other.weekStart || !mindsWeekStart) && months == other.months && monthDays == other.monthDays &&
        weekDays == other.weekDays && positions == other.positions && until == other.until

    /** As it is shown and chosen. */
    fun told(device: TimeZone): TaskRepeat {
        val nths = weekDays.mapNotNull { it.nth }
        val position = when {
            nths.isEmpty() -> positions.singleOrNull()
            weekDays.size == 1 && positions.isEmpty() -> nths.single()
            else -> null
        }
        val hasPosition = positions.isNotEmpty() || nths.isNotEmpty()
        val isInMonths = weekDays.isNotEmpty() == hasPosition && (!hasPosition || position in TOLD_POSITIONS) &&
            monthDays.all { it > 0 } && (weekDays.isEmpty() || monthDays.isEmpty())
        return TaskRepeat(
            every = when (every) {
                Every.DAY -> Frequency.DAY
                Every.WEEK -> Frequency.WEEK
                Every.MONTH -> Frequency.MONTH
                Every.YEAR -> Frequency.YEAR
            },
            interval = interval,
            weekDays = weekDays.map { it.day.isoDayNumber }.distinct().sorted(),
            monthDays = monthDays.filter { it > 0 }.sorted(),
            months = months.sorted(),
            position = position,
            count = count,
            until = until?.let { if (it.time == LocalTime(0, 0)) it.day else it.dayIn(device) }?.toEpochDays(),
            isWhole = when (every) {
                Every.DAY -> weekDays.isEmpty() && monthDays.isEmpty() && months.isEmpty() && positions.isEmpty()
                Every.WEEK -> months.isEmpty() && positions.isEmpty()
                Every.MONTH -> months.isEmpty() && isInMonths
                // Without its months, the days are counted in the whole year.
                Every.YEAR -> isInMonths && (months.isNotEmpty() || weekDays.isEmpty() && monthDays.isEmpty())
            }
        )
    }

    /** The day the week starts only matters when some weeks are skipped, or the days are counted in each one. */
    private val mindsWeekStart: Boolean get() = every == Every.WEEK && (interval > 1 || positions.isNotEmpty())

    /** The next day after [day], from which the rest is counted. Null if there will not be another one. */
    fun nextAfter(day: LocalDate): LocalDate? {
        val rule = completedWith(day)
        var candidate = day
        repeat(MAX_DAYS) {
            candidate = candidate.plus(1, DateTimeUnit.DAY)
            if (rule.isTurn(candidate, day) && rule.matches(candidate) && rule.isInPosition(candidate)) return candidate
        }
        return null
    }

    /** What the rule does not say is as in the first day: `FREQ=MONTHLY` alone is each month on the same day. */
    private fun completedWith(day: LocalDate): RepeatRule {
        val saysDay = weekDays.isNotEmpty() || monthDays.isNotEmpty()
        return when {
            saysDay || every == Every.DAY -> this
            every == Every.WEEK -> with(weekDays = setOf(WeekDay(day.dayOfWeek, null)))
            every == Every.YEAR && months.isEmpty() ->
                with(months = setOf(day.month.number), monthDays = setOf(day.day))
            else -> with(monthDays = setOf(day.day))
        }
    }

    private fun with(
        months: Set<Int> = this.months,
        monthDays: Set<Int> = this.monthDays,
        weekDays: Set<WeekDay> = this.weekDays
    ) = RepeatRule(every, interval, weekStart, months, monthDays, weekDays, positions, count, until)

    /** Whether the day, week, month or year of [day] is one of the ones it repeats in, counting from [first]. */
    private fun isTurn(day: LocalDate, first: LocalDate): Boolean = (periodOf(day) - periodOf(first)) % interval == 0L

    private fun periodOf(day: LocalDate): Long = when (every) {
        Every.DAY -> day.toEpochDays()
        // The epoch began on a Thursday, three days after a Monday.
        Every.WEEK -> (day.toEpochDays() + THURSDAY - (weekStart.isoDayNumber - 1)).floorDiv(DAYS_OF_A_WEEK)
        Every.MONTH -> day.year * 12L + day.month.number
        Every.YEAR -> day.year.toLong()
    }

    private fun matches(day: LocalDate): Boolean =
        (months.isEmpty() || day.month.number in months) &&
            (monthDays.isEmpty() || day.day in monthDays || day.day - day.lengthOfMonth() - 1 in monthDays) &&
            (weekDays.isEmpty() || weekDays.any { it.day == day.dayOfWeek && (it.nth == null || day.isNth(it.nth)) })

    /** Whether it is that one of its weekday, in the month or, if no month is said, in the year. */
    private fun LocalDate.isNth(nth: Int): Boolean {
        val isInMonth = every == Every.MONTH || months.isNotEmpty()
        val at = if (isInMonth) day else dayOfYear
        val length = if (isInMonth) lengthOfMonth() else LocalDate(year, 12, 31).dayOfYear
        return if (nth > 0) (at - 1) / 7 + 1 == nth else (length - at) / 7 + 1 == -nth
    }

    /** Of all the days of its period, only the ones in those positions. */
    private fun isInPosition(day: LocalDate): Boolean {
        if (positions.isEmpty()) return true
        val period = periodOf(day)
        fun daysFrom(step: Int) = generateSequence(day.plus(step, DateTimeUnit.DAY)) { it.plus(step, DateTimeUnit.DAY) }
            .takeWhile { periodOf(it) == period }.count(::matches)
        return daysFrom(-1) + 1 in positions || -(daysFrom(1) + 1) in positions
    }

    private fun LocalDate.lengthOfMonth(): Int =
        LocalDate(year, month, 1).plus(1, DateTimeUnit.MONTH).plus(-1, DateTimeUnit.DAY).day

    companion object {
        /** A whole cycle of 29ths of February that are also some day of the week, and more. */
        private const val MAX_DAYS = 366 * 60
        private const val DAYS_OF_A_WEEK = 7L
        private const val THURSDAY = 3

        private val WEEK_DAY = Regex("""([+-]?\d{1,2})?(MO|TU|WE|TH|FR|SA|SU)""")
        private val DAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU").zip(DayOfWeek.entries).toMap()

        private val TOLD_POSITIONS = setOf(-2, -1, 1, 2, 3, 4, 5)

        /**
         * The rule for the file of what the user has chosen, which has to have a [TaskRepeat.every].
         *
         * @param hasTime whether the task has one: the end is told in the same way as its dates.
         */
        fun textOf(repeat: TaskRepeat, hasTime: Boolean, device: TimeZone): String {
            val every = when (repeat.every) {
                Frequency.DAY -> "DAILY"
                Frequency.WEEK -> "WEEKLY"
                Frequency.MONTH -> "MONTHLY"
                Frequency.YEAR -> "YEARLY"
                Frequency.OTHER -> throw IllegalArgumentException("It has to repeat in some way")
            }
            val names = repeat.weekDays.map { DAYS.keys.elementAt(it - 1) }
            // The first Monday of each of its months. With the position apart, it would be the first one of the year.
            val isNth = repeat.position != null && names.size == 1
            return listOfNotNull(
                "FREQ=$every",
                "INTERVAL=${repeat.interval}".takeIf { repeat.interval > 1 },
                "BYMONTH=${repeat.months.joinToString(",")}".takeIf { repeat.months.isNotEmpty() },
                "BYMONTHDAY=${repeat.monthDays.joinToString(",")}".takeIf { repeat.monthDays.isNotEmpty() },
                "BYDAY=${names.joinToString(",") { if (isNth) "${repeat.position}$it" else it }}"
                    .takeIf { names.isNotEmpty() },
                "BYSETPOS=${repeat.position}".takeIf { repeat.position != null && !isNth },
                repeat.until?.let { "UNTIL=${endOf(LocalDate.fromEpochDays(it), hasTime, device).toIcs()}" }
                    ?: repeat.count?.let { "COUNT=$it" }
            ).joinToString(";")
        }

        private fun endOf(day: LocalDate, hasTime: Boolean, device: TimeZone): IcsDate = if (!hasTime) IcsDate(day) else
            IcsDate.chosen(TaskDate(day.toEpochDays(), LAST_MINUTE), device, like = null)

        private const val LAST_MINUTE = 24 * 60 - 1

        /** @return null if there is something in it that is not understood. */
        fun parse(text: String): RepeatRule? {
            val parts = text.uppercase().split(';').map { it.trim() }.filter { it.isNotEmpty() }
                .associate { it.substringBefore('=').trim() to it.substringAfter('=', "").trim() }.toMutableMap()

            fun numbers(name: String, range: IntRange): Set<Int>? {
                val values = parts.remove(name)?.split(',')?.map { it.trim().toIntOrNull() } ?: return emptySet()
                return values.map { it?.takeIf { number -> number in range } ?: return null }.toSet()
            }

            val every = when (parts.remove("FREQ")) {
                "DAILY" -> Every.DAY
                "WEEKLY" -> Every.WEEK
                "MONTHLY" -> Every.MONTH
                "YEARLY" -> Every.YEAR
                else -> return null
            }
            val interval = (parts.remove("INTERVAL") ?: "1").toIntOrNull()?.takeIf { it > 0 } ?: return null
            val weekStart = DAYS[parts.remove("WKST") ?: "MO"] ?: return null
            val months = numbers("BYMONTH", 1..12) ?: return null
            val monthDays = numbers("BYMONTHDAY", -31..31)?.takeIf { 0 !in it } ?: return null
            val positions = numbers("BYSETPOS", -366..366)?.takeIf { 0 !in it } ?: return null
            val weekDays = parts.remove("BYDAY")?.split(',')?.map { value ->
                val (nth, day) = WEEK_DAY.matchEntire(value.trim())?.destructured ?: return null
                WeekDay(DAYS.getValue(day), if (nth.isEmpty()) null else nth.toInt().takeIf { it != 0 } ?: return null)
            }.orEmpty().toSet()
            val count = parts.remove("COUNT")?.let { it.toIntOrNull()?.takeIf { n -> n > 0 } ?: return null }
            val until = parts.remove("UNTIL")?.let { IcsDate.of(IcsLine("UNTIL:$it")) ?: return null }

            val asksForNth = weekDays.any { it.nth != null }
            val isOdd = parts.isNotEmpty() ||
                asksForNth && (every == Every.DAY || every == Every.WEEK) ||
                monthDays.isNotEmpty() && every == Every.WEEK
            if (isOdd) return null
            return RepeatRule(every, interval, weekStart, months, monthDays, weekDays, positions, count, until)
        }
    }
}
