package com.desarrollodroide.nextcloudapps.model.tasks

/**
 * A list that does not exist yet.
 *
 * @property id made up by whoever asks for it, once for each list: if the answer is lost, asking again with the same
 * one does not create another. It goes in the address of the list, so nothing but letters, numbers and dashes.
 * @property color `#RRGGBB`
 */
data class NewTaskList(val id: String, val name: String, val color: String)

/** @property parentId the task it goes inside of, which has to be in the same list. */
data class NewTask(
    val listId: Long,
    val title: String,
    val notes: String = "",
    val dates: TaskDates = TaskDates(),
    val priority: Int = 0,
    val tags: List<String> = emptyList(),
    val parentId: Long? = null
)

/**
 * One thing of a task that the user has written again.
 *
 * What takes a while to write says what it was written on (`from`): a newer version may have come from the server
 * meanwhile, and it is not the one the user was changing.
 */
sealed interface TaskChange {
    data class Title(val title: String, val from: String? = null) : TaskChange
    data class Notes(val notes: String, val from: String? = null) : TaskChange
    data class Dates(val dates: TaskDates, val from: TaskDates? = null) : TaskChange

    /** @property priority from 1 to 9, or 0 for none. */
    data class Priority(val priority: Int) : TaskChange
    data class Tags(val tags: List<String>, val from: List<String>? = null) : TaskChange
    data class Location(val location: String) : TaskChange
    data class Url(val url: String) : TaskChange
    data class Pinned(val isPinned: Boolean) : TaskChange
    data class Access(val access: TaskAccess) : TaskChange

    /** When it was done, for one that is. */
    data class CompletedAt(val date: TaskDate) : TaskChange

    /** @property repeat null for it not to repeat any more. Without a date there is nothing to count from. */
    data class Repeat(val repeat: TaskRepeat?) : TaskChange
    data class Reminders(val reminders: List<TaskReminder>, val from: List<TaskReminder>) : TaskChange
    data class SubtasksHidden(val isHidden: Boolean) : TaskChange
    data class ClosedSubtasksHidden(val isHidden: Boolean) : TaskChange
}

/** What it takes to take back what was done to some tasks. */
sealed interface TaskUndo {
    data class Deletion(val taskIds: List<Long>) : TaskUndo

    /**
     * @property next when the task is for now, if it repeats and there is another time.
     */
    data class Progress(val changes: List<Change>, val next: TaskDate? = null) : TaskUndo {

        /** @property after what it was left as: if it is not so any more, there is something newer to respect. */
        data class Change(val taskId: Long, val before: State, val after: State)

        /** The dates are as the server tells them: see `IcsDate.toStored`. */
        data class State(
            val status: TaskStatus,
            val percent: Int,
            val completedAt: String?,
            val start: String?,
            val due: String?,
            val repeat: String?
        )
    }
}

/**
 * Something written on this device that could not be left on the server without asking.
 *
 * @property listName the list it is about, if the device still has it.
 * @property serverTitle what the server says, when it is not what [task] says; so with [serverNotes].
 */
data class TaskProblem(
    val task: Task,
    val kind: Kind,
    val listName: String? = null,
    val serverTitle: String? = null,
    val serverNotes: String? = null,
    val serverChangedAt: TaskDate? = null
) {
    enum class Kind {
        CHANGED_ON_BOTH_SIDES,
        DELETED_ELSEWHERE,
        LIST_GONE,
        /** The list only lets it be read. */
        NOT_ALLOWED,
        REFUSED
    }
}

/** What to do with a [TaskProblem]. */
sealed interface TaskAnswer {
    data object KeepMine : TaskAnswer
    data object KeepServers : TaskAnswer

    /** Both notes, one after the other. */
    data object KeepBoth : TaskAnswer
    data object CreateAgain : TaskAnswer
    data object TryAgain : TaskAnswer
    data class SaveIn(val listId: Long) : TaskAnswer
    data object Discard : TaskAnswer
}
