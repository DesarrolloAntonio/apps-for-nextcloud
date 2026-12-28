package com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel

import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskDetail
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskRow
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSection
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSection.Kind
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSortBy
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList

/**
 * Which tasks go in each view, in which order and inside which others. The rules are the ones of the web app of
 * Nextcloud, so that both show the same.
 *
 * @param expanded the tasks the user opened or closed to see their subtasks.
 */
internal class TasksArrangement(
    private val lists: List<TaskList>,
    tasks: List<Task>,
    private val now: TaskDate,
    private val sortBy: TasksSortBy = TasksSortBy.SMART,
    private val expanded: Map<Long, Boolean> = emptyMap()
) {
    private val listsById = lists.associateBy { it.id }
    private val tasks = tasks.filter { it.listId in listsById }
    private val parents: Map<Long, Task> = findParents()
    private val children: Map<Long, List<Task>> =
        this.tasks.filter { it.id in parents }.groupBy { parents.getValue(it.id).id }
    private val roots = this.tasks.filter { it.id !in parents }

    /** The parent is the one of the same list with that `uid`. In a circle nobody would be the first, so it is cut. */
    private fun findParents(): Map<Long, Task> {
        val byUid = tasks.groupBy { it.listId to it.uid }
        val found = mutableMapOf<Long, Task>()
        for (task in tasks.sortedBy { it.id }) {
            val parent = task.parentUid?.let { byUid[task.listId to it]?.first() } ?: continue
            val above = generateSequence(parent) { found[it.id] }
            if (above.none { it.id == task.id }) found[task.id] = parent
        }
        return found
    }

    private fun childrenOf(task: Task) = children[task.id].orEmpty()

    private val Task.canChange: Boolean get() = listsById[listId]?.allowsChanging(this) == true

    private fun Task.orAnyInside(matches: (Task) -> Boolean): Boolean =
        matches(this) || childrenOf(this).any { !it.isClosed && it.orAnyInside(matches) }

    // ==================== Views ====================

    fun sections(view: TasksView, listId: Long? = null): List<TasksSection> {
        val open = roots.filter { !it.isClosed }
        return when (view) {
            TasksView.TODAY -> {
                val (overdue, today) = open.filter { it.isForToday() }.partition { it.isOverdueSinceBefore() }
                listOf(
                    section(Kind.OVERDUE, overdue, because = { it.isDatedByToday() }),
                    section(Kind.TODAY, today, because = { it.isDatedByToday() }),
                    section(Kind.DONE, roots.closedInside().filter { it.completedAt?.epochDay == now.epochDay })
                )
            }
            TasksView.WEEK -> open.filter { it.dayInWeek() != null }.groupBy { it.dayInWeek()!! }.toList()
                .sortedBy { it.first }
                .map { (day, tasks) ->
                    section(
                        kind = if (day == now.epochDay) Kind.TODAY else Kind.DAY,
                        tasks = tasks,
                        day = TaskDate(day),
                        because = { it.ownDayInWeek() != null }
                    )
                }
            TasksView.IMPORTANT -> listOf(
                section(Kind.TASKS, open.filter { it.orAnyInside(Task::isImportant) }, because = Task::isImportant)
            )
            TasksView.ALL -> listOf(section(Kind.TASKS, open))
            TasksView.COMPLETED -> listOf(section(Kind.TASKS, roots.closedInside()))
            TasksView.LIST -> roots.filter { it.listId == listId }.partition { !it.isClosed }.let { (left, closed) ->
                listOf(section(Kind.TASKS, left, inList = true), section(Kind.DONE, closed, inList = true))
            }
        }.filter { it.rows.isNotEmpty() }
    }

    /** The ones that have [query] in them, wherever they are, and the closed ones at the end. */
    fun search(query: String): List<TasksSection> {
        val (open, closed) = roots.filter { it.isFoundBy(query) }.partition { !it.isClosed }
        return listOf(
            section(Kind.TASKS, open, because = { it.has(query) }),
            section(Kind.DONE, closed, because = { it.has(query) })
        ).filter { it.rows.isNotEmpty() }
    }

    fun counts(): Map<TasksView, Int> {
        val open = roots.filter { !it.isClosed }
        return mapOf(
            TasksView.TODAY to open.count { it.isForToday() },
            TasksView.WEEK to open.count { it.dayInWeek() != null },
            TasksView.IMPORTANT to open.count { it.orAnyInside(Task::isImportant) },
            TasksView.ALL to open.size,
            TasksView.COMPLETED to roots.closedInside().size
        )
    }

    fun listCounts(): Map<Long, Int> {
        val open = roots.filter { !it.isClosed }.groupingBy { it.listId }.eachCount()
        return lists.associate { it.id to (open[it.id] ?: 0) }
    }

    fun detail(taskId: Long): TaskDetail? {
        val task = tasks.firstOrNull { it.id == taskId } ?: return null
        return TaskDetail(
            task = task,
            list = listsById[task.listId],
            parent = parents[task.id],
            subtasks = rowsOf(childrenOf(task).sortedWith(order()), inList = true, depth = 0),
            canChange = task.canChange
        )
    }

    // ==================== Rules ====================

    private fun Task.isForToday() = orAnyInside { it.isDatedByToday() }

    private fun Task.isDatedByToday() = dates().any { it.epochDay <= now.epochDay }

    private fun Task.isOverdueSinceBefore() =
        orAnyInside { task -> task.due?.let { it.epochDay < now.epochDay } == true }

    private fun Task.dates() = listOfNotNull(start, due)

    /** The first of its days, or today if it is behind. Null if it is not in the next seven. */
    private fun Task.ownDayInWeek(): Long? =
        dates().minOfOrNull { it.epochDay }?.coerceAtLeast(now.epochDay)?.takeIf { it < now.epochDay + WEEK }

    private fun Task.dayInWeek(): Long? =
        ownDayInWeek() ?: childrenOf(this).filter { !it.isClosed }.mapNotNull { it.dayInWeek() }.minOrNull()

    /** The closed ones, also inside the ones that are open. Inside a closed one they are not told apart. */
    private fun List<Task>.closedInside(): List<Task> =
        flatMap { if (it.isClosed) listOf(it) else childrenOf(it).closedInside() }

    private fun Task.has(query: String): Boolean =
        title.contains(query, ignoreCase = true) || notes.contains(query, ignoreCase = true) ||
            tags.any { it.contains(query, ignoreCase = true) }

    private fun Task.isFoundBy(query: String): Boolean = has(query) || childrenOf(this).any { it.isFoundBy(query) }

    // ==================== Rows ====================

    /** @param because why a task is in the section. The ones only there for one inside come open, to show it. */
    private fun section(
        kind: Kind,
        tasks: List<Task>,
        day: TaskDate? = null,
        inList: Boolean = false,
        because: ((Task) -> Boolean)? = null
    ): TasksSection {
        val sorted = if (tasks.all { it.isClosed }) {
            tasks.sortedWith(compareByDescending(nullsFirst()) { it.completedAt })
        } else {
            tasks.sortedWith(order())
        }
        val told = if (kind == Kind.TODAY) now.epochDay else day?.epochDay
        return TasksSection(kind, rowsOf(sorted, inList, depth = 0, because, told), tasks.size, day)
    }

    /** @param toldDay the day that the section says already. */
    private fun rowsOf(
        tasks: List<Task>,
        inList: Boolean,
        depth: Int,
        because: ((Task) -> Boolean)? = null,
        toldDay: Long? = null
    ): List<TaskRow> = tasks.flatMap { task ->
        val inside = childrenOf(task)
        val isThereForOthers = because != null && !because(task) && inside.any { it.orAnyInside(because) }
        val isExpanded = inside.isNotEmpty() && (expanded[task.id] ?: isThereForOthers)
        val row = TaskRow(
            task = task,
            list = if (inList || depth > 0) null else listsById[task.listId],
            depth = depth,
            subtasks = inside.size,
            subtasksDone = inside.count { it.isClosed },
            isExpanded = isExpanded,
            canChange = task.canChange,
            showsDay = toldDay == null || (task.due ?: task.start)?.epochDay != toldDay
        )
        if (!isExpanded) return@flatMap listOf(row)
        listOf(row) + rowsOf(inside.sortedWith(order()), inList, depth + 1, because, toldDay)
    }

    private fun order(): Comparator<Task> {
        val pinned = compareByDescending<Task> { it.pinned }
        val open = compareBy<Task> { it.isClosed }
        val due = compareBy<Task, TaskDate?>(nullsLast()) { it.due }
        val start = compareBy<Task, TaskDate?>(nullsLast()) { it.start }
        val priority = compareBy<Task> { if (it.priority == 0) Int.MAX_VALUE else it.priority }
        val title = compareBy<Task> { it.title.lowercase() }
        // The id at the end, so that two that are alike do not change places by themselves.
        return when (sortBy) {
            TasksSortBy.SMART -> pinned.then(open).then(due).then(priority).then(start).then(title)
            TasksSortBy.DUE -> pinned.then(due).then(priority).then(title)
            TasksSortBy.PRIORITY -> pinned.then(priority).then(title)
            TasksSortBy.TITLE -> pinned.then(title).then(priority)
        }.thenBy { it.id }
    }

    private companion object {
        const val WEEK = 7
    }
}
