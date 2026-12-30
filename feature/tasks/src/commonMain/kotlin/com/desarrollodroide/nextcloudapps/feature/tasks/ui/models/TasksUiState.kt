package com.desarrollodroide.nextcloudapps.feature.tasks.ui.models

import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo
import com.desarrollodroide.nextcloudapps.model.text.UiText

/** What is being looked at. [LIST] is the one of [TasksUiState.listId]. */
enum class TasksView {
    TODAY,
    WEEK,
    IMPORTANT,
    ALL,

    /** What can be done already: it has begun, or has nothing that says when it does. */
    CURRENT,
    COMPLETED,
    LIST;

    companion object {
        /** The ones that gather tasks of every list. */
        val gathering: List<TasksView> = entries - LIST
    }
}

/** When one of the views is among the rest. */
enum class ViewVisibility { ALWAYS, WITH_TASKS, NEVER }

enum class TasksSortBy(
    /** Whether it goes from less to more before turning it around. */
    val startsAscending: Boolean = true
) {
    /** As the web does by default: pinned, date, priority and name. */
    SMART,
    DUE,
    START,

    /** The highest first. */
    PRIORITY(startsAscending = false),
    CREATED,
    MODIFIED,
    COMPLETED,
    TAGS,
    TITLE,

    /** As the user puts them, one by one. */
    MANUAL
}

/**
 * A line of the list.
 *
 * @property depth how many tasks it is inside of.
 * @property list null when it goes without saying, as in the view of the list itself.
 * @property subtasks how many it has right inside, and [subtasksDone] how many of them are closed.
 * @property canChange false in a list that can only be read.
 * @property hiddenDone how many closed ones inside are not shown.
 * @property showsDay whether the day of the task has to be told in it. If not, its section says it already.
 */
data class TaskRow(
    val task: Task,
    val list: TaskList? = null,
    val depth: Int = 0,
    val subtasks: Int = 0,
    val subtasksDone: Int = 0,
    val hiddenDone: Int = 0,
    val isExpanded: Boolean = false,
    val canChange: Boolean = true,
    val showsDay: Boolean = true
)

/**
 * @property day the one of the section when it is about one, as in [Kind.DAY].
 * @property count of its tasks, without the ones inside others.
 */
data class TasksSection(
    val kind: Kind,
    val rows: List<TaskRow>,
    val count: Int,
    val day: TaskDate? = null
) {
    enum class Kind {
        OVERDUE,
        TODAY,
        DAY,
        /** The only one of its view: it needs no name. */
        TASKS,
        DONE
    }
}

/**
 * The open task.
 *
 * @property parent the one it belongs to, if it is in the same list.
 * @property subtasks the ones to be seen, and what they have inside.
 * @property subtasksCount how many there are right inside, and [subtasksDone] how many of them are closed.
 */
data class TaskDetail(
    val task: Task,
    val list: TaskList?,
    val parent: Task?,
    val subtasks: List<TaskRow>,
    val subtasksCount: Int = 0,
    val subtasksDone: Int = 0,
    val canChange: Boolean = true
)

/**
 * What has just been done, while it can be taken back.
 *
 * @property next when the task is for now, if it repeats: then it is not over, and that is the news.
 */
data class UndoOffer(val message: UiText, val undo: TaskUndo, val next: TaskDate? = null)

/** A file to be left wherever the user says. */
data class TasksFile(val name: String, val text: String) {
    companion object {
        /** @param title of what is in it, which may have what a name cannot. */
        internal fun of(title: String, text: String): TasksFile {
            val name = title.filter { it.isLetterOrDigit() || it in " -_" }.trim().take(LONGEST_NAME)
            return TasksFile("${name.ifEmpty { "tasks" }}.ics", text)
        }

        private const val LONGEST_NAME = 60
    }
}

data class TasksUiState(
    val view: TasksView = TasksView.TODAY,
    val listId: Long? = null,
    val lists: List<TaskList> = emptyList(),
    val sections: List<TasksSection> = emptyList(),
    /** How many open tasks each view has; of [TasksView.COMPLETED], how many closed ones. */
    val counts: Map<TasksView, Int> = emptyMap(),
    /** How many open tasks each list has. */
    val listCounts: Map<Long, Int> = emptyMap(),
    val openTask: TaskDetail? = null,
    val searchQuery: String = "",
    val sortBy: TasksSortBy = TasksSortBy.SMART,
    val isSortReversed: Boolean = false,
    /** Only the tasks with all of these are shown. */
    val tagFilter: Set<String> = emptySet(),
    /** Every tag there is, the most used first. */
    val tags: List<String> = emptyList(),
    val viewVisibility: Map<TasksView, ViewVisibility> = emptyMap(),
    /** The list the new tasks go to, if the user has chosen one. */
    val defaultListId: Long? = null,
    /** When all this was worked out: what is overdue depends on it. */
    val now: TaskDate = TaskDate(0),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: UiText? = null,
    val snackbarMessage: UiText? = null,
    val undoOffer: UndoOffer? = null,
    /** What was written here and waits for an answer of the user. */
    val problems: List<TaskProblem> = emptyList(),
    /** It has been made, and waits for the screen to ask where to leave it. */
    val file: TasksFile? = null,
    /** The task that has just been created to go on writing in it. */
    val taskToOpen: Long? = null,
    /**
     * The server has no list at all, which is how a new Nextcloud comes. The first one is created without asking, as
     * the web does; its name is a word, so the screen chooses it.
     */
    val needsFirstList: Boolean = false,
    val isCreatingList: Boolean = false,
    /** Why the list could not be created, to tell it where its name is being written. */
    val createListError: UiText? = null
) {
    val list: TaskList? get() = lists.firstOrNull { it.id == listId }

    val isSortAscending: Boolean get() = sortBy.startsAscending != isSortReversed

    /** The views to go to, in their order. */
    val views: List<TasksView>
        get() = TasksView.gathering.filter { view ->
            when (visibilityOf(view)) {
                ViewVisibility.ALWAYS -> true
                ViewVisibility.WITH_TASKS -> (counts[view] ?: 0) > 0
                ViewVisibility.NEVER -> false
            }
        }

    fun visibilityOf(view: TasksView): ViewVisibility = viewVisibility[view] ?: ViewVisibility.ALWAYS

    /** Whether the tasks can be put in order one by one: only where all of them are, and as they were put. */
    val canArrange: Boolean
        get() = sortBy == TasksSortBy.MANUAL && searchQuery.isBlank() && tagFilter.isEmpty() &&
            (view == TasksView.LIST || view == TasksView.ALL)

    /** Where a task can be written. */
    val writableLists: List<TaskList> get() = lists.filter { it.canWrite }

    /** The open list is not on the server any more. */
    val isListGone: Boolean get() = view == TasksView.LIST && list == null && lists.isNotEmpty()

    /**
     * Where what was written in the task of [problem] can be saved. Not in its own list, which has just refused it: until
     * the lists are brought again, it still says that it can be written.
     */
    fun listsToSave(problem: TaskProblem): List<TaskList> =
        writableLists.filter { it.id != problem.task.listId }
}
