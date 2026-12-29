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
 * @param expanded the tasks the user opened or closed to see their subtasks, whatever they say of themselves.
 * @param tags only the tasks with all of these are shown, and the ones they are inside of.
 */
internal class TasksArrangement(
    private val lists: List<TaskList>,
    tasks: List<Task>,
    private val now: TaskDate,
    private val sortBy: TasksSortBy = TasksSortBy.SMART,
    private val expanded: Map<Long, Boolean> = emptyMap(),
    private val isReversed: Boolean = false,
    private val tags: Set<String> = emptySet()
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

    /** With all the tags that were asked for, or with somebody inside that has them. */
    private fun Task.isWanted(): Boolean =
        this.tags.containsAll(this@TasksArrangement.tags) || childrenOf(this).any { it.isWanted() }

    private val wanted = if (tags.isEmpty()) roots else roots.filter { it.isWanted() }

    /** The ones inside [task] that are to be seen, if it is not folded. */
    private fun shownIn(task: Task): List<Task> = childrenOf(task).filter { inside ->
        (tags.isEmpty() || inside.isWanted()) && !(task.hidesClosedSubtasks && inside.isClosed)
    }

    private val Task.canChange: Boolean get() = listsById[listId]?.allowsChanging(this) == true

    private fun Task.orAnyInside(matches: (Task) -> Boolean): Boolean =
        matches(this) || childrenOf(this).any { !it.isClosed && it.orAnyInside(matches) }

    // ==================== Views ====================

    fun sections(view: TasksView, listId: Long? = null): List<TasksSection> {
        val open = wanted.filter { !it.isClosed }
        return when (view) {
            TasksView.TODAY -> {
                val (overdue, today) = open.filter { it.isForToday() }.partition { it.isOverdueSinceBefore() }
                listOf(
                    section(Kind.OVERDUE, overdue, because = { it.isDatedByToday() }),
                    section(Kind.TODAY, today, because = { it.isDatedByToday() }),
                    section(Kind.DONE, wanted.closedInside().filter { it.completedAt?.epochDay == now.epochDay })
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
            TasksView.CURRENT -> listOf(
                section(Kind.TASKS, open.filter { it.isCurrent() }, because = { it.isCurrentItself() })
            )
            TasksView.COMPLETED -> listOf(section(Kind.TASKS, wanted.closedInside()))
            TasksView.LIST -> wanted.filter { it.listId == listId }.partition { !it.isClosed }.let { (left, closed) ->
                listOf(section(Kind.TASKS, left, inList = true), section(Kind.DONE, closed, inList = true))
            }
        }.filter { it.rows.isNotEmpty() }
    }

    /** The ones that have [query] in them, wherever they are, and the closed ones at the end. */
    fun search(query: String): List<TasksSection> {
        val (open, closed) = wanted.filter { it.isFoundBy(query) }.partition { !it.isClosed }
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
            TasksView.CURRENT to open.count { it.isCurrent() },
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
            subtasks = rowsOf(shownIn(task).sorted(), inList = true, depth = 0),
            subtasksCount = childrenOf(task).size,
            subtasksDone = childrenOf(task).count { it.isClosed },
            canChange = task.canChange
        )
    }

    // ==================== Rules ====================

    private fun Task.isForToday() = orAnyInside { it.isDatedByToday() }

    private fun Task.isCurrent() = orAnyInside { it.isCurrentItself() }

    /** With only a due date it can be done already. */
    private fun Task.isCurrentItself() = start?.hasBegun() != false || due?.hasBegun() == true

    /** A whole day does with it. */
    private fun TaskDate.hasBegun() =
        copy(minuteOfDay = minuteOfDay ?: 0) <= now.copy(minuteOfDay = now.minuteOfDay ?: 0)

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
        // Of what is done, the last thing first, unless it was asked for in some other way.
        val sorted = if (sortBy == TasksSortBy.SMART && tasks.all { it.isClosed }) {
            val last = tasks.sortedWith(compareByDescending(nullsFirst()) { it.completedAt })
            if (isReversed) last.asReversed() else last
        } else {
            tasks.sorted()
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
        val shown = shownIn(task)
        val isThereForOthers = because != null && !because(task) && shown.any { it.orAnyInside(because) }
        val isExpanded = shown.isNotEmpty() && (expanded[task.id] ?: (isThereForOthers || !task.hidesSubtasks))
        val row = TaskRow(
            task = task,
            list = if (inList || depth > 0) null else listsById[task.listId],
            depth = depth,
            subtasks = inside.size,
            subtasksDone = inside.count { it.isClosed },
            hiddenDone = if (task.hidesClosedSubtasks) inside.count { it.isClosed } else 0,
            isExpanded = isExpanded,
            canChange = task.canChange,
            showsDay = toldDay == null || (task.due ?: task.start)?.epochDay != toldDay
        )
        if (!isExpanded) return@flatMap listOf(row)
        listOf(row) + rowsOf(shown.sorted(), inList, depth + 1, because, toldDay)
    }

    private fun List<Task>.sorted(): List<Task> = sortedWith(order()).let { if (isReversed) it.asReversed() else it }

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
            TasksSortBy.START -> pinned.then(start).then(priority).then(title)
            TasksSortBy.PRIORITY -> pinned.then(priority).then(title)
            TasksSortBy.CREATED ->
                pinned.then(compareBy(nullsLast()) { it.createdAt }).then(priority).then(title)
            TasksSortBy.MODIFIED ->
                pinned.then(compareBy(nullsLast()) { it.modifiedAt }).then(priority).then(title)
            TasksSortBy.COMPLETED ->
                pinned.then(compareBy(nullsLast()) { it.completedAt }).then(priority).then(title)
            TasksSortBy.TAGS -> pinned.then(byTags).then(title)
            TasksSortBy.TITLE -> pinned.then(title).then(priority)
            TasksSortBy.MANUAL -> compareBy { it.order }
        }.thenBy { it.id }
    }

    /** By the first tag, and with the same one by the next. The ones without tags, at the end. */
    private val byTags = Comparator<Task> { one, other ->
        val (ofOne, ofOther) = listOf(one, other).map { task -> task.tags.map { it.lowercase() }.sorted() }
        if (ofOne.isEmpty() != ofOther.isEmpty()) return@Comparator if (ofOne.isEmpty()) 1 else -1
        ofOne.zip(ofOther).map { (a, b) -> a.compareTo(b) }.firstOrNull { it != 0 } ?: (ofOne.size - ofOther.size)
    }

    /** Where [task] may go inside of: not in itself, nor in what it has inside, nor in what is over. */
    fun parentsFor(taskId: Long): List<TaskRow> {
        val task = tasks.firstOrNull { it.id == taskId } ?: return emptyList()
        fun rowsFor(level: List<Task>, depth: Int): List<TaskRow> = level
            .filter { it.id != taskId && !it.isClosed && it.canChange }.sorted()
            .flatMap { listOf(TaskRow(it, listsById[it.listId], depth)) + rowsFor(childrenOf(it), depth + 1) }
        // The ones of its own list are the likely ones.
        val (own, others) = roots.partition { it.listId == task.listId }
        return rowsFor(own, 0) + rowsFor(others, 0)
    }

    private companion object {
        const val WEEK = 7
    }
}
