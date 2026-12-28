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
 * @property isPublic the ones that are not cannot be changed in a list somebody shares.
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
    val isPublic: Boolean = true,
    val sync: TaskSync = TaskSync.SAVED
) {
    val isClosed: Boolean get() = status == TaskStatus.COMPLETED || status == TaskStatus.CANCELLED

    /** The first four priorities are the important ones, as on the web. */
    val isImportant: Boolean get() = priority in 1..4
}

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

    private companion object {
        const val MINUTES_OF_A_DAY = 24 * 60
    }
}

/** How often a task comes back. [OTHER] is what this app does not tell apart. */
data class TaskRepeat(val every: Frequency, val interval: Int = 1) {
    enum class Frequency { DAY, WEEK, MONTH, YEAR, OTHER }
}

/** @property minutesBefore null when it is set for a moment and not counted from the task: then it is [at]. */
data class TaskReminder(val minutesBefore: Int? = null, val at: TaskDate? = null)
