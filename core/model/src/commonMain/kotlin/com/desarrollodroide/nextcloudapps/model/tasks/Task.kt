package com.desarrollodroide.nextcloudapps.model.tasks

import kotlin.experimental.ExperimentalObjCName
import kotlin.native.ObjCName

/**
 * A task of Nextcloud.
 *
 * @property id the one of this device. It does not change when the task is moved to another list.
 * @property uid the one all the apps know it by, and how a subtask names its parent.
 * @property priority from 1, the highest, to 9; 0 if it has none.
 * @property parentUid the task it belongs to, which may not be in the list any more.
 * @property hidesSubtasks whether the ones inside are folded, for whoever sees the list; [hidesClosedSubtasks], only the
 * closed ones.
 * @property order where it goes when the user orders them by hand: the lowest first.
 *
 * Swift has a `Task` of its own, and this one would hide it in every file that imports the framework.
 */
@OptIn(ExperimentalObjCName::class)
@ObjCName("NextcloudTask")
data class Task(
    val id: Long,
    val listId: Long,
    val uid: String,
    val title: String,
    val notes: String = "",
    val start: TaskDate? = null,
    val due: TaskDate? = null,
    val priority: Int = 0,
    val status: TaskStatus = TaskStatus.NEEDS_ACTION,
    val percent: Int = 0,
    val completedAt: TaskDate? = null,
    val tags: List<String> = emptyList(),
    val parentUid: String? = null,
    val pinned: Boolean = false,
    val repeat: TaskRepeat? = null,
    val reminders: List<TaskReminder> = emptyList(),
    val location: String = "",
    val url: String = "",
    val access: TaskAccess = TaskAccess.PUBLIC,
    val createdAt: TaskDate? = null,
    val modifiedAt: TaskDate? = null,
    val hidesSubtasks: Boolean = false,
    val hidesClosedSubtasks: Boolean = false,
    val order: Long = 0,
    val sync: TaskSync = TaskSync.SAVED
) {
    /** The ones that are not cannot be changed in a list somebody shares. */
    val isPublic: Boolean get() = access == TaskAccess.PUBLIC

    val isClosed: Boolean get() = status == TaskStatus.COMPLETED || status == TaskStatus.CANCELLED

    /** The first four priorities are the important ones, as on the web. */
    val isImportant: Boolean get() = priority in 1..4
}

/** What the ones a list is shared with see of a task: all of it, only that there is something, or nothing. */
enum class TaskAccess { PUBLIC, CONFIDENTIAL, PRIVATE }

enum class TaskStatus { NEEDS_ACTION, IN_PROCESS, COMPLETED, CANCELLED }

/** Where a task stands with the server. For [NEEDS_YOU] there is a [TaskProblem]. */
enum class TaskSync { SAVED, WAITING, NEEDS_YOU }

/**
 * A day of the calendar of this device, with its time if it has one.
 *
 * @property epochDay days since 1970-01-01.
 * @property minuteOfDay null when it is for the whole day.
 */
data class TaskDate(val epochDay: Long, val minuteOfDay: Int? = null) : Comparable<TaskDate> {

    /** A whole day ends after any of its hours. */
    override fun compareTo(other: TaskDate): Int = compareValuesBy(
        this, other, { it.epochDay }, { it.minuteOfDay ?: MINUTES_OF_A_DAY }
    )

    /** Whether it is already behind [now]. One for the whole day is not until the day is over. */
    fun isBefore(now: TaskDate): Boolean = this < now

    /** The day begins with one for the whole day. */
    fun plusMinutes(minutes: Int): TaskDate {
        val total = (minuteOfDay ?: 0) + minutes
        return TaskDate(epochDay + total.floorDiv(MINUTES_OF_A_DAY), total.mod(MINUTES_OF_A_DAY))
    }

    private companion object {
        const val MINUTES_OF_A_DAY = 24 * 60
    }
}

/**
 * On which days a task comes back, and until when. What is empty or null is as in the date of the task.
 *
 * @property weekDays from 1, Monday, to 7. In a month or a year they go with [position].
 * @property monthDays from 1 to 31.
 * @property months from 1 to 12, for the ones of each year.
 * @property position which of the [weekDays] of the month: from 1 to 5, or the last one, -1, or the one before, -2.
 * @property count how many times are left, this one too.
 * @property until the last day it can be, as in [TaskDate.epochDay].
 * @property isWhole whether this is all there is to it. Otherwise it only tells how often it is, more or less.
 */
data class TaskRepeat(
    val every: Frequency,
    val interval: Int = 1,
    val weekDays: List<Int> = emptyList(),
    val monthDays: List<Int> = emptyList(),
    val months: List<Int> = emptyList(),
    val position: Int? = null,
    val count: Int? = null,
    val until: Long? = null,
    val isWhole: Boolean = true
) {
    /** [OTHER] is what this app does not tell apart. */
    enum class Frequency { DAY, WEEK, MONTH, YEAR, OTHER }
}

/**
 * @property minutesBefore null when it is set for a moment and not counted from the task: then it is [at]. Below zero it
 * is afterwards.
 * @property isFromStart whether it is counted from when the task starts, and not from when it is due. A task for the
 * whole day starts, and is due, when its day begins.
 */
data class TaskReminder(
    val minutesBefore: Int? = null,
    val isFromStart: Boolean = true,
    val at: TaskDate? = null
)
