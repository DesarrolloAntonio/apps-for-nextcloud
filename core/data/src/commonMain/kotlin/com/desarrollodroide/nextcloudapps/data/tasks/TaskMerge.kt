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

    /** What was put and removed here, over what there is on the server. */
    fun both(values: (TaskEdits) -> List<String>): List<String> {
        val removed = values(before) - values(mine).toSet()
        val added = values(mine) - values(before).toSet()
        return (values(theirs) - removed.toSet() + added).distinct()
    }

    return TaskMerge(
        edits = TaskEdits(
            uid = pick { it.uid },
            title = pick { it.title },
            notes = pick { it.notes },
            dates = course.dates,
            priority = pick { it.priority },
            progress = course.progress,
            tags = both { it.tags },
            parentUid = pick { it.parentUid },
            repeat = course.repeat,
            reminders = both { it.reminders },
            location = pick { it.location },
            url = pick { it.url },
            access = pick { it.access },
            pinned = pick { it.pinned },
            hidesSubtasks = pick { it.hidesSubtasks },
            hidesClosedSubtasks = pick { it.hidesClosedSubtasks },
            order = pick { it.order }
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
