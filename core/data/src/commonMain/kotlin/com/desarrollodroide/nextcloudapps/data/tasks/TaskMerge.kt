package com.desarrollodroide.nextcloudapps.data.tasks

/**
 * @property edits what the task has to say, with the changes of both sides.
 * @property asksTitle both changed it, and neither may be dropped without asking. While it is not known, [edits] has
 * the one of this device. So with [asksNotes].
 */
internal data class TaskMerge(val edits: TaskEdits, val asksTitle: Boolean, val asksNotes: Boolean) {
    val asks: Boolean get() = asksTitle || asksNotes
}

/**
 * Puts together what changed on this device and on the server since [before], the last version both had.
 *
 * @param course how far it has got: see [mergeCourse].
 */
internal fun mergeTask(before: TaskEdits, mine: TaskEdits, theirs: TaskEdits, course: Course): TaskMerge {

    fun <T> isDisputed(value: (TaskEdits) -> T): Boolean =
        value(mine) != value(before) && value(theirs) != value(before) && value(mine) != value(theirs)

    /** The one of this device, unless it did not change here. */
    fun <T> pick(value: (TaskEdits) -> T): T = if (value(mine) == value(before)) value(theirs) else value(mine)

    val removedTags = before.tags - mine.tags.toSet()
    val addedTags = mine.tags - before.tags.toSet()

    return TaskMerge(
        edits = TaskEdits(
            uid = pick { it.uid },
            title = pick { it.title },
            notes = pick { it.notes },
            dates = course.dates,
            priority = pick { it.priority },
            progress = course.progress,
            tags = (theirs.tags - removedTags.toSet() + addedTags).distinct(),
            parentUid = pick { it.parentUid },
            repeat = course.repeat
        ),
        asksTitle = isDisputed { it.title },
        asksNotes = isDisputed { it.notes }
    )
}

/** Both notes one after the other, unless one already has the other in it. */
internal fun joinNotes(mine: String, server: String): String = when {
    server in mine -> mine
    mine in server -> server
    else -> mine.trimEnd() + "\n\n" + server.trimStart()
}
