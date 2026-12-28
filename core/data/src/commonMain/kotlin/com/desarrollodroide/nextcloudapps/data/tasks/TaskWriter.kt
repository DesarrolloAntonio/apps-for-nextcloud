package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus

/** What this app changes of a task. The rest of the file goes back as it came. */
internal data class TaskEdits(
    val uid: String,
    val title: String,
    val notes: String,
    val dates: Dates,
    val priority: Int,
    val progress: Progress,
    val tags: List<String>,
    val parentUid: String?,
    /** As the file has it. It only changes in how many times are left. */
    val repeat: String? = null
) {
    /** The order of the tags means nothing, and the file does not keep it. */
    fun saysTheSameAs(other: TaskEdits): Boolean =
        copy(tags = emptyList()) == other.copy(tags = emptyList()) && tags.toSet() == other.tags.toSet()

    data class Dates(val start: IcsDate?, val due: IcsDate?)
    data class Progress(val status: TaskStatus, val percent: Int, val completedAt: IcsDate?)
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
        repeat = repeat
    )

/**
 * The file for the server: [base] with only the lines of what is not the same in [edits].
 *
 * @param base null for a task that is new.
 * @param now for the lines that tell when it was changed.
 */
internal fun writeTaskFile(base: String?, edits: TaskEdits, now: IcsDate): String {
    val document = IcsDocument.parse(base ?: newFile(edits.uid, now))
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
        if (edits.repeat != null && edits.repeat != before.repeat) set("RRULE", edits.repeat)
        if (edits.tags.toSet() != before.tags.toSet()) writeTags(before.tags, edits.tags)
        if (edits.parentUid != before.parentUid) writeParent(edits.parentUid)
        setDate("LAST-MODIFIED", now)
        setDate("DTSTAMP", now)
    }.toString()
}

private fun newFile(uid: String, now: IcsDate) = listOf(
    "BEGIN:VCALENDAR",
    "VERSION:2.0",
    "PRODID:-//Desarrollo Droide//Apps for Nextcloud//EN",
    "BEGIN:VTODO",
    "UID:$uid",
    "CREATED:${now.toIcs()}",
    "END:VTODO",
    "END:VCALENDAR"
).joinToString("") { it + "\r\n" }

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
