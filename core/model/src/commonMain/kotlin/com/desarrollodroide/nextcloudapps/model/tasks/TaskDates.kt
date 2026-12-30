package com.desarrollodroide.nextcloudapps.model.tasks

/**
 * When a task starts and when it is due, as they are chosen together.
 *
 * The server refuses a task whose dates are not both for the whole day or both with a time, and one that is due before
 * it starts. So changing one of them drags the other.
 */
data class TaskDates(val start: TaskDate? = null, val due: TaskDate? = null) {

    val isAllDay: Boolean get() = (due ?: start)?.minuteOfDay == null

    fun withStart(date: TaskDate?): TaskDates {
        val due = due.like(date)
        return TaskDates(date, if (date != null && due != null && due < date) date else due)
    }

    fun withDue(date: TaskDate?): TaskDates {
        val start = start.like(date)
        return TaskDates(if (date != null && start != null && date < start) date else start, date)
    }

    /** @param minuteOfDay the time to start with when there was none; null for the whole day. */
    fun withTime(minuteOfDay: Int?): TaskDates =
        TaskDates(start?.copy(minuteOfDay = minuteOfDay), due?.copy(minuteOfDay = minuteOfDay))

    /**
     * These ones with what the user has changed. The one that was not touched stays as it is here, and not as the user
     * was seeing it: a newer one may have come from the server meanwhile.
     *
     * @param chosen what it was left as, and [from] what it was when the user started.
     */
    fun changed(chosen: TaskDates, from: TaskDates): TaskDates = when {
        this == from -> chosen
        chosen == from -> this
        chosen.due == from.due -> withStart(chosen.start)
        chosen.start == from.start -> withDue(chosen.due)
        else -> chosen
    }

    /** The same dates, but such that the server takes them. */
    fun mended(): TaskDates = if (due != null) withDue(due) else this

    private fun TaskDate?.like(other: TaskDate?): TaskDate? = when {
        this == null || other == null || (minuteOfDay == null) == (other.minuteOfDay == null) -> this
        else -> copy(minuteOfDay = other.minuteOfDay)
    }
}
