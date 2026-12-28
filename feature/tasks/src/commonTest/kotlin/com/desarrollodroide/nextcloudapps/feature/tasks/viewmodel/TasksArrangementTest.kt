package com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel

import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSection
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSection.Kind
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSortBy
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val TODAY = 20_000L
private const val NOON = 12 * 60

class TasksArrangementTest {

    private val home = TaskList(1, "Home")
    private val lab = TaskList(2, "Lab")
    private val tasks = mutableListOf<Task>()

    private fun day(inDays: Int, minute: Int? = null) = TaskDate(TODAY + inDays, minute)

    private fun add(
        title: String, due: TaskDate? = null, start: TaskDate? = null, inside: String? = null, list: TaskList = home,
        done: TaskDate? = null, priority: Int = 0, pinned: Boolean = false, tags: List<String> = emptyList(),
        notes: String = "",
        status: TaskStatus = if (done == null) TaskStatus.NEEDS_ACTION else TaskStatus.COMPLETED
    ) {
        tasks += Task(
            id = tasks.size + 1L, listId = list.id, uid = title, title = title, due = due, start = start,
            parentUid = inside,
            completedAt = done, status = status, priority = priority, pinned = pinned, tags = tags, notes = notes
        )
    }

    private fun arrangement(sortBy: TasksSortBy = TasksSortBy.SMART, expanded: Map<String, Boolean> = emptyMap()) =
        TasksArrangement(
            lists = listOf(home, lab), tasks = tasks, now = TaskDate(TODAY, NOON), sortBy = sortBy,
            expanded = expanded.mapKeys { (title, _) -> tasks.first { it.title == title }.id }
        )

    /** `OVERDUE: a, b` with what is inside of others between dashes. */
    private fun List<TasksSection>.told() = map { section ->
        "${section.kind}${section.day?.let { "+${it.epochDay - TODAY}" }.orEmpty()}: " +
            section.rows.joinToString { "-".repeat(it.depth) + it.task.title }
    }

    private fun told(view: TasksView, list: TaskList? = null, expanded: Map<String, Boolean> = emptyMap()) =
        arrangement(expanded = expanded).sections(view, list?.id).told()

    @Test
    fun `today has what is for today and what is behind apart`() {
        add("late", due = day(-2))
        add("today", due = day(0))
        add("tomorrow", due = day(1))
        add("never")
        add("done now", done = day(0))
        add("done before", done = day(-1), due = day(0))

        assertEquals(listOf("OVERDUE: late", "TODAY: today", "DONE: done now"), told(TasksView.TODAY))
    }

    @Test
    fun `what has already started is for today although it is due later`() {
        add("under way", start = day(-3), due = day(5))
        add("starts later", start = day(1), due = day(5))

        assertEquals(listOf("TODAY: under way"), told(TasksView.TODAY))
    }

    @Test
    fun `an hour that has gone by today is still of today`() {
        add("this morning", due = day(0, minute = 9 * 60))

        assertEquals(listOf("TODAY: this morning"), told(TasksView.TODAY))
    }

    @Test
    fun `the week goes by days until the seventh`() {
        add("late", due = day(-2))
        add("today", due = day(0))
        add("tomorrow", due = day(1))
        add("starts tomorrow", start = day(1), due = day(4))
        add("sixth", due = day(6))
        add("seventh", due = day(7))

        assertEquals(
            listOf("TODAY+0: late, today", "DAY+1: tomorrow, starts tomorrow", "DAY+6: sixth"),
            told(TasksView.WEEK)
        )
    }

    @Test
    fun `a day is told unless its section says it already`() {
        add("ends tomorrow", start = day(0), due = day(1, 1080))
        add("this evening", due = day(0, 1080))
        add("behind", start = day(0), due = day(-1))
        add("ends on friday", start = day(2), due = day(4))
        add("on its day", due = day(2))

        fun showsDay(view: TasksView) = arrangement().sections(view).flatMap { section ->
            section.rows.map { Triple(section.kind, it.task.title, it.showsDay) }
        }.toSet()

        assertEquals(
            setOf(
                Triple(Kind.TODAY, "ends tomorrow", true),
                Triple(Kind.TODAY, "this evening", false),
                Triple(Kind.OVERDUE, "behind", true)
            ),
            showsDay(TasksView.TODAY)
        )
        assertEquals(
            setOf(Triple(Kind.DAY, "ends on friday", true), Triple(Kind.DAY, "on its day", false)),
            showsDay(TasksView.WEEK).filter { it.first == Kind.DAY }.toSet()
        )
        assertTrue(arrangement().sections(TasksView.ALL).single().rows.all { it.showsDay })
    }

    @Test
    fun `the first four priorities are important`() {
        for (priority in listOf(0, 1, 4, 5, 9)) add("p$priority", priority = priority)

        assertEquals(listOf("TASKS: p1, p4"), told(TasksView.IMPORTANT))
    }

    @Test
    fun `a task is there for the one inside it and shows it`() {
        add("parent")
        add("child", inside = "parent", due = day(0))
        add("other", inside = "parent")

        assertEquals(listOf("TODAY: parent, -child, -other"), told(TasksView.TODAY))
        assertEquals(listOf("TODAY: parent"), told(TasksView.TODAY, expanded = mapOf("parent" to false)))
    }

    @Test
    fun `a task that is there by itself comes closed`() {
        add("parent", due = day(0))
        add("child", inside = "parent", due = day(0))

        assertEquals(listOf("TODAY: parent"), told(TasksView.TODAY))
        assertEquals(listOf("TODAY: parent, -child"), told(TasksView.TODAY, expanded = mapOf("parent" to true)))
    }

    @Test
    fun `a closed subtask does not bring its parent`() {
        add("parent")
        add("child", inside = "parent", due = day(0), done = day(-1))

        assertEquals(emptyList(), told(TasksView.TODAY))
    }

    @Test
    fun `a list has its tasks and the closed ones at the end`() {
        add("a")
        add("b", done = day(-1))
        add("c", done = day(0))
        add("elsewhere", list = lab)

        assertEquals(listOf("TASKS: a", "DONE: c, b"), told(TasksView.LIST, home))
    }

    @Test
    fun `a cancelled task is closed`() {
        add("a", status = TaskStatus.CANCELLED, due = day(0))

        assertEquals(emptyList(), told(TasksView.TODAY))
        assertEquals(listOf("DONE: a"), told(TasksView.LIST, home))
    }

    @Test
    fun `the closed ones are found inside the open ones`() {
        add("parent")
        add("child", inside = "parent", done = day(0))
        add("alone", done = day(-1))

        assertEquals(listOf("TASKS: child, alone"), told(TasksView.COMPLETED))
    }

    @Test
    fun `a subtask without its parent goes by itself`() {
        add("child", inside = "gone")
        // The same name in another list is another task.
        add("parent", list = lab)
        add("not its child", inside = "parent")

        assertEquals(listOf("TASKS: child, not its child"), told(TasksView.LIST, home))
    }

    @Test
    fun `a circle of parents is cut and nobody is lost`() {
        add("a", inside = "c")
        add("b", inside = "a")
        add("c", inside = "b")
        add("d", inside = "d")

        val all = told(TasksView.ALL, expanded = mapOf("a" to true, "b" to true, "c" to true)).single()

        assertEquals(setOf("a", "b", "c", "d"), all.removePrefix("TASKS: ").split(", ").map { it.trim('-') }.toSet())
    }

    @Test
    fun `by default they go as on the web`() {
        add("z no date")
        add("a no date")
        add("important", priority = 1)
        add("late", due = day(3))
        add("soon", due = day(1))
        add("soon at nine", due = day(1, minute = 9 * 60))
        add("pinned", pinned = true)

        assertEquals(
            listOf("TASKS: pinned, soon at nine, soon, late, important, a no date, z no date"), told(TasksView.ALL)
        )
        assertEquals(
            listOf("TASKS: pinned, a no date, important, late, soon, soon at nine, z no date"),
            arrangement(TasksSortBy.TITLE).sections(TasksView.ALL).told()
        )
        assertEquals("important", arrangement(TasksSortBy.PRIORITY).sections(TasksView.ALL).single().rows[1].task.title)
    }

    @Test
    fun `it counts the ones that are not inside others`() {
        add("late", due = day(-1))
        add("today", due = day(0), priority = 1)
        add("child", inside = "today", due = day(0))
        add("tomorrow", due = day(1), list = lab)
        add("done", done = day(0))

        assertEquals(
            mapOf(
                TasksView.TODAY to 2, TasksView.WEEK to 3, TasksView.IMPORTANT to 1, TasksView.ALL to 3,
                TasksView.COMPLETED to 1
            ),
            arrangement().counts()
        )
        assertEquals(mapOf(1L to 2, 2L to 1), arrangement().listCounts())
        assertEquals(1, arrangement().sections(TasksView.TODAY).first { it.kind == Kind.TODAY }.count)
    }

    @Test
    fun `it says how many of its subtasks are done and in which list it is`() {
        add("parent")
        add("one", inside = "parent", done = day(0))
        add("two", inside = "parent")

        val row = arrangement().sections(TasksView.ALL).single().rows.first()

        assertEquals(2, row.subtasks)
        assertEquals(1, row.subtasksDone)
        assertEquals(home, row.list)
        // In the view of the list it goes without saying.
        assertNull(arrangement().sections(TasksView.LIST, home.id).single().rows.first().list)
    }

    @Test
    fun `searching looks in the name and the notes and the tags of all of them`() {
        add("Buy MILK")
        add("b", notes = "with milk")
        add("c", tags = listOf("milky"), done = day(0))
        add("d")
        add("inside", inside = "d", notes = "milk")

        assertEquals(listOf("TASKS: b, Buy MILK, d, -inside", "DONE: c"), arrangement().search("milk").told())
        assertEquals(emptyList(), arrangement().search("bread"))
    }

    @Test
    fun `the open task brings its parent and its subtasks`() {
        add("parent")
        add("task", inside = "parent")
        add("child", inside = "task")

        val detail = arrangement().detail(2)

        assertEquals("parent", detail?.parent?.title)
        assertEquals(listOf("child"), detail?.subtasks?.map { it.task.title })
        assertEquals(home, detail?.list)
        assertNull(arrangement().detail(99))
    }
}
