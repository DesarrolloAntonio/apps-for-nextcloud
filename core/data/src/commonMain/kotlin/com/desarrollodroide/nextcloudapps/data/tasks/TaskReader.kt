package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat.Frequency
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import kotlinx.datetime.TimeZone
import kotlin.math.absoluteValue

/** What was found in the file of a task. */
internal sealed interface TaskFile {
    data class Readable(val fields: TaskFields) : TaskFile

    /** A list may be a calendar with events too. */
    data object NotATask : TaskFile
    data object Unreadable : TaskFile
}

/** @property repeat and [reminders] are as the file has them: see [readRepeat] and [readReminder]. */
internal data class TaskFields(
    val uid: String,
    val title: String,
    val notes: String,
    val start: IcsDate?,
    val due: IcsDate?,
    val priority: Int,
    val status: TaskStatus,
    val percent: Int,
    val completedAt: IcsDate?,
    val tags: List<String>,
    val parentUid: String?,
    val pinned: Boolean,
    val repeat: String?,
    val reminders: List<String>,
    val location: String,
    val url: String,
    val access: TaskAccess,
    val hidesSubtasks: Boolean,
    val hidesClosedSubtasks: Boolean,
    val order: Long?,
    val createdAt: IcsDate?,
    val modifiedAt: IcsDate?
) {
    val isClosed: Boolean get() = status == TaskStatus.COMPLETED || status == TaskStatus.CANCELLED
}

internal fun readTaskFile(ics: String): TaskFile {
    val document = try {
        IcsDocument.parse(ics)
    } catch (_: IcsFormatException) {
        return TaskFile.Unreadable
    }
    val todo = document.todo ?: return TaskFile.NotATask
    val uid = todo.text("UID")?.takeIf { it.isNotBlank() } ?: return TaskFile.Unreadable
    return TaskFile.Readable(todo.fields(uid))
}

private fun IcsBlock.fields(uid: String): TaskFields {
    val completedAt = date("COMPLETED")
    return TaskFields(
        uid = uid,
        title = text("SUMMARY").orEmpty().trim(),
        notes = text("DESCRIPTION").orEmpty(),
        start = date("DTSTART"),
        due = date("DUE"),
        priority = number("PRIORITY").coerceIn(0, 9),
        status = when (line("STATUS")?.value?.trim()?.uppercase()) {
            "CANCELLED" -> TaskStatus.CANCELLED
            "COMPLETED" -> TaskStatus.COMPLETED
            "IN-PROCESS" -> if (completedAt != null) TaskStatus.COMPLETED else TaskStatus.IN_PROCESS
            else -> if (completedAt != null) TaskStatus.COMPLETED else TaskStatus.NEEDS_ACTION
        },
        percent = number("PERCENT-COMPLETE").coerceIn(0, 100),
        completedAt = completedAt,
        tags = linesNamed("CATEGORIES").flatMap { it.texts }.distinct(),
        parentUid = linesNamed("RELATED-TO")
            .firstOrNull { it.isParent }
            ?.text?.takeIf { it.isNotBlank() && it != uid },
        pinned = line("X-PINNED")?.value?.trim()?.lowercase() == "true",
        // Some repeat without a rule, on the days they tell. Which ones is not understood here, but that they do is.
        repeat = line("RRULE")?.value?.trim()?.takeIf { it.isNotEmpty() } ?: "RDATE".takeIf { line(it) != null },
        reminders = inside("VALARM").mapNotNull { it.line("TRIGGER")?.trigger }.distinct(),
        location = text("LOCATION").orEmpty(),
        url = line("URL")?.value?.trim().orEmpty(),
        access = when (line("CLASS")?.value?.trim()?.uppercase()) {
            null, "", "PUBLIC" -> TaskAccess.PUBLIC
            "CONFIDENTIAL" -> TaskAccess.CONFIDENTIAL
            // What is not known is to be taken for the most private.
            else -> TaskAccess.PRIVATE
        },
        hidesSubtasks = number(HIDES_SUBTASKS) != 0,
        hidesClosedSubtasks = number(HIDES_CLOSED_SUBTASKS) != 0,
        order = line(ORDER)?.value?.trim()?.toLongOrNull(),
        createdAt = date("CREATED"),
        modifiedAt = date("LAST-MODIFIED")
    )
}

private fun IcsBlock.date(name: String): IcsDate? = line(name)?.let(IcsDate::of)

private fun IcsBlock.number(name: String): Int = line(name)?.value?.trim()?.toIntOrNull() ?: 0

/** @param rule as in `FREQ=WEEKLY;INTERVAL=2` */
internal fun readRepeat(rule: String, device: TimeZone): TaskRepeat {
    RepeatRule.parse(rule)?.let { return it.told(device) }
    val parts = rule.split(';')
        .associate { it.substringBefore('=').trim().uppercase() to it.substringAfter('=').trim() }
    return TaskRepeat(
        every = when (parts["FREQ"]?.uppercase()) {
            "DAILY" -> Frequency.DAY
            "WEEKLY" -> Frequency.WEEK
            "MONTHLY" -> Frequency.MONTH
            "YEARLY" -> Frequency.YEAR
            else -> Frequency.OTHER
        },
        interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
        isWhole = false
    )
}

/** The line that says when a reminder is, whole: it is what one is told from another by. */
internal val IcsLine.trigger: String get() = whole.trim()

/** @param trigger the whole line: `TRIGGER;RELATED=END:-PT15M` */
internal fun readReminder(trigger: String, device: TimeZone): TaskReminder? {
    val line = IcsLine(trigger)
    IcsDate.of(line)?.let { return TaskReminder(at = it.inZone(device)) }
    val match = DURATION.matchEntire(line.value.trim().uppercase()) ?: return null
    val (sign, weeks, days, hours, minutes) = match.destructured
    fun String.times(size: Int) = (toIntOrNull() ?: 0) * size
    val total = weeks.times(A_WEEK) + days.times(A_DAY) + hours.times(AN_HOUR) + minutes.times(1)
    return TaskReminder(
        minutesBefore = if (sign == "-") total else -total,
        isFromStart = line.parameter("RELATED")?.uppercase() != "END"
    )
}

/** The line for the file: see [readReminder]. */
internal fun TaskReminder.toTrigger(device: TimeZone): String {
    at?.let { at ->
        val moment = IcsDate.chosen(at.copy(minuteOfDay = at.minuteOfDay ?: 0), device, like = null)
        return "TRIGGER;VALUE=DATE-TIME:${moment.toIcs()}"
    }
    val total = minutesBefore ?: 0
    val left = total.absoluteValue
    val clock = listOf(left % A_DAY / AN_HOUR to "H", left % AN_HOUR to "M").filter { it.first > 0 }
        .joinToString("") { (size, unit) -> "$size$unit" }
    val duration = when {
        left == 0 -> "PT0S"
        left % A_WEEK == 0 -> "P${left / A_WEEK}W"
        else -> "P" + (if (left >= A_DAY) "${left / A_DAY}D" else "") + if (clock.isEmpty()) "" else "T$clock"
    }
    return "TRIGGER;RELATED=${if (isFromStart) "START" else "END"}:${if (total > 0) "-" else ""}$duration"
}

private const val AN_HOUR = 60
private const val A_DAY = 24 * AN_HOUR
private const val A_WEEK = 7 * A_DAY
private val DURATION = Regex("""([+-]?)P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:\d+S)?)?""")
