package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus

/**
 * What this app changes of a task. The rest of the file goes back as it came.
 *
 * Whatever is new here goes in [PARTS] too, and in what is merged: see [mergeTask].
 *
 * @property repeat as the file has it: `FREQ=WEEKLY`.
 * @property reminders the line that says when each one is, as the file has it.
 * @property order null if nobody has put it in any place.
 */
internal data class TaskEdits(
    val uid: String,
    val title: String,
    val notes: String,
    val dates: Dates,
    val priority: Int,
    val progress: Progress,
    val tags: List<String>,
    val parentUid: String?,
    val repeat: String?,
    val reminders: List<String>,
    val location: String,
    val url: String,
    val access: TaskAccess,
    val pinned: Boolean,
    val hidesSubtasks: Boolean,
    val hidesClosedSubtasks: Boolean,
    val order: Long?
) {
    fun saysTheSameAs(other: TaskEdits): Boolean = PARTS.all { it(this) == it(other) }

    data class Dates(val start: IcsDate?, val due: IcsDate?)
    data class Progress(val status: TaskStatus, val percent: Int, val completedAt: IcsDate?)

    companion object {
        /** What changes each on its own. The order of the tags means nothing, nor the one of the reminders. */
        val PARTS: List<(TaskEdits) -> Any?> = listOf(
            { it.uid }, { it.title }, { it.notes }, { it.dates }, { it.priority }, { it.progress }, { it.tags.toSet() },
            { it.parentUid }, { it.repeat }, { it.reminders.toSet() }, { it.location }, { it.url }, { it.access },
            { it.pinned }, { it.hidesSubtasks }, { it.hidesClosedSubtasks }, { it.order }
        )

        /** One with nothing but its title. */
        fun new(uid: String, title: String) = TaskEdits(
            uid = uid, title = title, notes = "", dates = Dates(null, null), priority = 0,
            progress = Progress(TaskStatus.NEEDS_ACTION, 0, null), tags = emptyList(), parentUid = null, repeat = null,
            reminders = emptyList(), location = "", url = "", access = TaskAccess.PUBLIC, pinned = false,
            hidesSubtasks = false, hidesClosedSubtasks = false, order = null
        )
    }
}

internal val TaskFields.edits: TaskEdits
    get() = TaskEdits(
        uid = uid,
        title = title,
        notes = notes,
        dates = TaskEdits.Dates(start, due),
        priority = priority,
        progress = TaskEdits.Progress(status, percent, completedAt),
        tags = tags,
        parentUid = parentUid,
        repeat = repeat,
        reminders = reminders,
        location = location,
        url = url,
        access = access,
        pinned = pinned,
        hidesSubtasks = hidesSubtasks,
        hidesClosedSubtasks = hidesClosedSubtasks,
        order = order
    )

/**
 * The file for the server: [base] with only the lines of what is not the same in [edits].
 *
 * @param base null for a task that is new.
 * @param now for the lines that tell when it was changed.
 * @param created when a new one was written here, which can be long before it goes up.
 */
internal fun writeTaskFile(base: String?, edits: TaskEdits, now: IcsDate, created: IcsDate? = null): String {
    val document = IcsDocument.parse(base ?: newFile(edits.uid, created ?: now))
    val before = (readTaskFile(document.toString()) as? TaskFile.Readable)?.fields?.edits
        ?: throw IcsFormatException("Not a task")
    return document.edit {
        if (edits.uid != before.uid) set("UID", edits.uid)
        if (edits.title != before.title) setText("SUMMARY", edits.title)
        if (edits.notes != before.notes) {
            if (edits.notes.isEmpty()) remove("DESCRIPTION") else setText("DESCRIPTION", edits.notes)
            // The same notes with format, which other apps would go on showing.
            remove("X-ALT-DESC")
        }
        if (edits.dates != before.dates) writeDates(before.dates, edits.dates)
        if (edits.priority != before.priority) {
            if (edits.priority == 0) remove("PRIORITY") else set("PRIORITY", edits.priority.toString())
        }
        if (edits.progress != before.progress) writeProgress(edits.progress)
        if (edits.repeat != before.repeat) writeRepeat(edits.repeat)
        if (edits.tags.toSet() != before.tags.toSet()) writeTags(before.tags, edits.tags)
        if (edits.parentUid != before.parentUid) writeParent(edits.parentUid)
        if (edits.location != before.location) {
            if (edits.location.isEmpty()) remove("LOCATION") else setText("LOCATION", edits.location)
        }
        if (edits.url != before.url) setOrRemove("URL", edits.url.takeIf { it.isNotEmpty() })
        if (edits.access != before.access) setOrRemove("CLASS", edits.access.takeIf { it != TaskAccess.PUBLIC }?.name)
        if (edits.pinned != before.pinned) setOrRemove("X-PINNED", "true".takeIf { edits.pinned })
        if (edits.hidesSubtasks != before.hidesSubtasks) {
            setOrRemove(HIDES_SUBTASKS, "1".takeIf { edits.hidesSubtasks })
        }
        if (edits.hidesClosedSubtasks != before.hidesClosedSubtasks) {
            setOrRemove(HIDES_CLOSED_SUBTASKS, "1".takeIf { edits.hidesClosedSubtasks })
        }
        if (edits.order != before.order) setOrRemove(ORDER, edits.order?.toString())
        if (edits.reminders.toSet() != before.reminders.toSet()) {
            writeReminders(before.reminders, edits.reminders, edits.title)
        }
        setDate("LAST-MODIFIED", now)
        setDate("DTSTAMP", now)
    }.toString()
}

private fun newFile(uid: String, created: IcsDate) = listOf(
    "BEGIN:VCALENDAR",
    "VERSION:2.0",
    "PRODID:-//Desarrollo Droide//Apps for Nextcloud//EN",
    "BEGIN:VTODO",
    "UID:$uid",
    "CREATED:${created.toIcs()}",
    "END:VTODO",
    "END:VCALENDAR"
).joinToString("") { it + "\r\n" }

private fun IcsEditor.setOrRemove(name: String, value: String?) {
    if (value == null) remove(name) else set(name, value)
}

/** Without a rule, neither the days that were put or taken from it mean anything. */
private fun IcsEditor.writeRepeat(rule: String?) {
    if (rule != null) set("RRULE", rule) else listOf("RRULE", "RDATE", "EXRULE", "EXDATE").forEach { remove(it) }
}

/** The ones that stay are left alone, with whatever else they say. */
private fun IcsEditor.writeReminders(before: List<String>, reminders: List<String>, title: String) {
    val gone = before - reminders.toSet()
    removeBlocks("VALARM") { lines -> lines.firstOrNull { it.name == "TRIGGER" }?.trigger in gone }
    for (trigger in reminders.distinct() - before.toSet()) {
        val line = IcsLine(trigger)
        val text = title.ifEmpty { "-" }.escapedForIcs()
        addBlock("VALARM", listOf("ACTION" to "DISPLAY", "DESCRIPTION" to text, line.head to line.value))
    }
}

private fun IcsEditor.writeDates(before: TaskEdits.Dates, dates: TaskEdits.Dates) {
    if (dates.start != before.start) dates.start?.let { setDate("DTSTART", it) } ?: remove("DTSTART")
    if (dates.due != before.due) dates.due?.let { setDate("DUE", it) } ?: remove("DUE")
    // How long it takes stands for when it is due: it does not go with a due date, nor without a start.
    if (dates.due != null || dates.start == null) remove("DURATION")
}

private fun IcsEditor.writeProgress(progress: TaskEdits.Progress) {
    val name = when (progress.status) {
        TaskStatus.NEEDS_ACTION -> "NEEDS-ACTION"
        TaskStatus.IN_PROCESS -> "IN-PROCESS"
        TaskStatus.COMPLETED -> "COMPLETED"
        TaskStatus.CANCELLED -> "CANCELLED"
    }
    set("STATUS", name)
    if (progress.percent == 0) remove("PERCENT-COMPLETE") else set("PERCENT-COMPLETE", progress.percent.toString())
    progress.completedAt?.let { setDate("COMPLETED", it) } ?: remove("COMPLETED")
}

/** There may be several lines, with several tags each: the ones that lose none are left alone. */
private fun IcsEditor.writeTags(before: List<String>, tags: List<String>) {
    val gone = before - tags.toSet()
    for (line in linesNamed("CATEGORIES")) {
        val left = line.texts - gone.toSet()
        if (left.size == line.texts.size) continue
        if (left.isEmpty()) remove("CATEGORIES") { it === line } else replace(line, left.toLine())
    }
    val new = tags - before.toSet()
    if (new.isEmpty()) return
    val last = linesNamed("CATEGORIES").lastOrNull()
    if (last == null) add("CATEGORIES", new.toLine()) else replace(last, (last.texts + new).toLine())
}

private fun List<String>.toLine() = joinToString(",") { it.escapedForIcs() }

/** A task may tell other relations too, which are not touched. */
private fun IcsEditor.writeParent(uid: String?) {
    remove("RELATED-TO") { it.isParent }
    if (uid != null) add("RELATED-TO", uid.escapedForIcs())
}

internal val IcsLine.isParent: Boolean
    get() = parameter("RELTYPE").let { it == null || it.uppercase() == "PARENT" }

/** The names other apps, the one of the web among them, keep these under. */
internal const val HIDES_SUBTASKS = "X-OC-HIDESUBTASKS"
internal const val HIDES_CLOSED_SUBTASKS = "X-OC-HIDECOMPLETEDSUBTASKS"
internal const val ORDER = "X-APPLE-SORT-ORDER"
