package com.desarrollodroide.nextcloudapps.data.repository.tasks

import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.TasksSyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskSync
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.UserFacing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TasksRepositoryTest {

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
    private val server = FakeTasksServer()
    private val dao = FakeTasksDao()
    private var zone = TimeZone.of("Europe/Berlin")
    private val now = 1_800_000_000_000L
    private val guard = SignOutGuard()
    private val sync = TasksSyncManager(server, dao, guard) { now }
    private val repository = TasksRepositoryImpl(server, dao, guard, { zone }) { now }

    private suspend fun tasks(): List<Task> = repository.observeTasks(account).first()
    private suspend fun task(uid: String) = tasks().single { it.uid == uid }
    private suspend fun closed() = tasks().filter { it.isClosed }.map { it.uid }.sorted()
    private suspend fun listId(name: String) = repository.observeLists(account).first().single { it.name == name }.id

    private suspend fun change(uid: String, change: TaskChange) = repository.changeTask(task(uid).id, change)

    private suspend fun lineOf(uid: String, name: String): String? {
        assertTrue(sync.pushPending(account).isSuccess)
        return server.files("home").getValue(uid).split("\r\n").firstOrNull { it.startsWith(name) }
    }

    /** Each one is its uid and the lines it has besides its title. */
    private suspend fun start(vararg files: Pair<String, String>) {
        server.addList("home")
        for ((uid, lines) in files) {
            val extra = lines.split("\n").filter { it.isNotEmpty() }.joinToString("") { "$it\r\n" }
            server.put("home", uid, taskFile(uid, uid, extra))
        }
        assertTrue(sync.sync(account).isSuccess)
    }

    private fun Result<*>.message() = ((exceptionOrNull() as? UserFacing)?.text as? UiText.Of)?.message

    private suspend fun family() = start("a" to "", "b" to "RELATED-TO:a", "c" to "RELATED-TO:b", "other" to "")

    @Test
    fun `done with the ones inside and back`() = runTest {
        start(
            "a" to "", "b" to "RELATED-TO:a\nSTATUS:IN-PROCESS\nPERCENT-COMPLETE:40", "c" to "RELATED-TO:b",
            "other" to ""
        )

        val undo = repository.setDone(task("a").id, true).getOrThrow()
        assertEquals(listOf("a", "b", "c"), closed())
        assertEquals(100, task("b").percent)
        assertEquals("STATUS:COMPLETED", lineOf("a", "STATUS"))
        assertEquals("COMPLETED:20270115T080000Z", lineOf("c", "COMPLETED"))

        repository.undo(undo).getOrThrow()
        assertEquals(emptyList(), closed())
        assertEquals(TaskStatus.IN_PROCESS to 40, task("b").let { it.status to it.percent })
        assertEquals("STATUS:IN-PROCESS", lineOf("b", "STATUS"))
        assertNull(lineOf("a", "COMPLETED"))
    }

    @Test
    fun `done and back before going up is as if nothing had happened`() = runTest {
        family()

        repository.undo(repository.setDone(task("a").id, true).getOrThrow())

        assertTrue(tasks().all { it.sync == TaskSync.SAVED })
    }

    @Test
    fun `the ones already done inside keep when they were`() = runTest {
        start("a" to "", "b" to "RELATED-TO:a\nSTATUS:COMPLETED\nCOMPLETED:20200101T000000Z")

        repository.setDone(task("a").id, true).getOrThrow()

        assertEquals("COMPLETED:20200101T000000Z", lineOf("b", "COMPLETED"))
    }

    @Test
    fun `opening one opens the ones it is inside of and no other`() = runTest {
        family()
        repository.setDone(task("a").id, true).getOrThrow()
        repository.setDone(task("other").id, true).getOrThrow()

        repository.setDone(task("b").id, false).getOrThrow()

        assertEquals(listOf("c", "other"), closed())
    }

    @Test
    fun `one that repeats goes on to its next date`() = runTest {
        start("a" to "DTSTART;VALUE=DATE:20270114\nDUE;VALUE=DATE:20270115\nRRULE:FREQ=WEEKLY;COUNT=5")

        val undo = repository.setDone(task("a").id, true).getOrThrow() as TaskUndo.Progress

        assertEquals(TaskDate(LocalDate(2027, 1, 22).toEpochDays()), undo.next)
        assertEquals(emptyList(), closed())
        assertEquals("DUE;VALUE=DATE:20270122", lineOf("a", "DUE"))
        assertEquals("RRULE:FREQ=WEEKLY;COUNT=4", lineOf("a", "RRULE"))
        assertNull(lineOf("a", "STATUS"))

        repository.undo(undo).getOrThrow()
        assertEquals("DTSTART;VALUE=DATE:20270114", lineOf("a", "DTSTART"))
        assertEquals("DUE;VALUE=DATE:20270115", lineOf("a", "DUE"))
        assertEquals("RRULE:FREQ=WEEKLY;COUNT=5", lineOf("a", "RRULE"))
    }

    @Test
    fun `the last time closes it and it can be taken back`() = runTest {
        start("a" to "DUE;VALUE=DATE:20270115\nRRULE:FREQ=WEEKLY;COUNT=1")

        val undo = repository.setDone(task("a").id, true).getOrThrow() as TaskUndo.Progress

        assertNull(undo.next)
        assertEquals(listOf("a"), closed())
        repository.undo(undo).getOrThrow()
        assertTrue(tasks().all { it.sync == TaskSync.SAVED && !it.isClosed })
    }

    @Test
    fun `a parent that repeats goes on and the ones inside are done`() = runTest {
        start("a" to "DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY", "b" to "RELATED-TO:a", "c" to "RELATED-TO:b")

        val undo = repository.setDone(task("a").id, true).getOrThrow()

        assertEquals(listOf("b", "c"), closed())
        assertEquals("DUE;VALUE=DATE:20270116", lineOf("a", "DUE"))
        repository.undo(undo)
        assertEquals(emptyList(), closed())
        assertEquals("DUE;VALUE=DATE:20270115", lineOf("a", "DUE"))
    }

    @Test
    fun `one inside that repeats goes on when its parent is done`() = runTest {
        start(
            "a" to "", "b" to "RELATED-TO:a\nRRULE:FREQ=DAILY\nDUE:20270115T080000Z",
            "odd" to "RELATED-TO:a\nRDATE:20270115T080000Z"
        )

        repository.setDone(task("a").id, true).getOrThrow()

        // How the odd one repeats is not understood: it is left as it was.
        assertEquals(listOf("a"), closed())
        assertEquals("DUE:20270116T080000Z", lineOf("b", "DUE"))
        assertEquals(TaskSync.SAVED, task("odd").sync)
    }

    @Test
    fun `a series that is not understood is not ended`() = runTest {
        start("odd" to "RDATE:20270115T080000Z", "hours" to "DUE:20270115T080000Z\nRRULE:FREQ=HOURLY")

        for (uid in listOf("odd", "hours")) {
            assertEquals(UiMessage.TASK_REPEATS, repository.setDone(task(uid).id, true).message(), uid)
        }
        assertEquals(emptyList(), closed())
        assertTrue(tasks().all { it.sync == TaskSync.SAVED })
    }

    @Test
    fun `taking back is not possible when it repeats in another way since then`() = runTest {
        start("a" to "DUE;VALUE=DATE:20270115\nRRULE:FREQ=WEEKLY")
        val undo = repository.setDone(task("a").id, true).getOrThrow()
        sync.pushPending(account)
        server.put("home", "a", server.files("home").getValue("a").replace("WEEKLY", "MONTHLY"))
        sync.sync(account)

        repository.undo(undo).getOrThrow()

        assertEquals("DUE;VALUE=DATE:20270122", lineOf("a", "DUE"))
    }

    @Test
    fun `one that repeats keeps a date`() = runTest {
        start("a" to "RRULE:FREQ=DAILY\nDUE;VALUE=DATE:20270115")

        assertEquals(UiMessage.TASK_REPEAT_NEEDS_DATE, change("a", TaskChange.Dates(TaskDates())).message())
        assertEquals(TaskSync.SAVED, task("a").sync)
    }

    @Test
    fun `something new inside a task that was done opens it`() = runTest {
        family()
        repository.setDone(task("a").id, true).getOrThrow()

        repository.addTask(account, NewTask(listId("home"), "new", parentId = task("b").id)).getOrThrow()

        assertEquals(listOf("c"), closed())
        assertEquals("b", tasks().single { it.title == "new" }.parentUid)
    }

    @Test
    fun `a task needs a title`() = runTest {
        family()

        assertEquals(UiMessage.TASK_TITLE_EMPTY, repository.addTask(account, NewTask(listId("home"), "  ")).message())
        assertEquals(UiMessage.TASK_TITLE_EMPTY, change("a", TaskChange.Title(" \n")).message())
        assertEquals("a", task("a").title)
    }

    @Test
    fun `a list to read only does not change`() = runTest {
        server.addList("theirs", canWrite = false, ownerName = "Luis")
        server.put("theirs", "x")
        family()
        val x = task("x").id

        assertEquals(UiMessage.TASK_READ_ONLY, change("x", TaskChange.Priority(1)).message())
        assertEquals(UiMessage.TASK_READ_ONLY, repository.setDone(x, true).message())
        assertEquals(UiMessage.TASK_READ_ONLY, repository.deleteTask(x).message())
        assertEquals(UiMessage.TASK_READ_ONLY, repository.moveTask(x, listId("home")).message())
        assertEquals(UiMessage.TASK_READ_ONLY, repository.moveTask(task("a").id, listId("theirs")).message())
        assertEquals(UiMessage.TASK_READ_ONLY, repository.addTask(account, NewTask(listId("theirs"), "y")).message())
        assertTrue(tasks().all { it.sync == TaskSync.SAVED })
    }

    @Test
    fun `a private task does not change in a shared list nor crosses into one`() = runTest {
        server.addList("shared", ownerName = "Luis")
        server.put("shared", "theirs", taskFile("theirs", "theirs", "CLASS:PRIVATE\r\n"))
        start("a" to "", "secret" to "RELATED-TO:a\nCLASS:CONFIDENTIAL")

        assertEquals(UiMessage.TASK_READ_ONLY, change("theirs", TaskChange.Priority(1)).message())
        assertTrue(change("secret", TaskChange.Priority(1)).isSuccess)
        assertEquals(UiMessage.TASK_PRIVATE_NOT_MOVED, repository.moveTask(task("a").id, listId("shared")).message())
        assertEquals(setOf(listId("home")), listOf(task("a"), task("secret")).map { it.listId }.toSet())
    }

    @Test
    fun `a date that is not touched is left as it was told`() = runTest {
        start("a" to "DTSTART;TZID=Europe/Berlin:20270110T090007\nDUE;TZID=America/New_York:20270115T080005")
        zone = TimeZone.of("Atlantic/Canary")
        val shown = task("a")
        val twoDaysLater = shown.due!!.copy(epochDay = shown.due!!.epochDay + 2)

        change("a", TaskChange.Dates(TaskDates(shown.start, twoDaysLater))).getOrThrow()

        assertEquals("DTSTART;TZID=Europe/Berlin:20270110T090007", lineOf("a", "DTSTART"))
        assertEquals("DUE;TZID=America/New_York:20270117T080000", lineOf("a", "DUE"))
    }

    @Test
    fun `dates the server would refuse are put right`() = runTest {
        family()
        val day = LocalDate(2027, 1, 15).toEpochDays()

        change("a", TaskChange.Dates(TaskDates(TaskDate(day + 3), TaskDate(day, 9 * 60)))).getOrThrow()

        assertEquals("DTSTART:20270115T080000Z", lineOf("a", "DTSTART"))
        assertEquals("DUE:20270115T080000Z", lineOf("a", "DUE"))
    }

    @Test
    fun `a new task has everything it was given`() = runTest {
        family()
        val day = LocalDate(2027, 1, 15).toEpochDays()
        val new = NewTask(
            listId("home"), "Milk", notes = "Two\nlitres", dates = TaskDates(due = TaskDate(day)), priority = 1,
            tags = listOf("shop")
        )

        val id = repository.addTask(account, new).getOrThrow()
        sync.pushPending(account)

        val file = server.files("home").values.single { "SUMMARY:Milk" in it }
        for (line in listOf("DESCRIPTION:Two\\nlitres", "DUE;VALUE=DATE:20270115", "PRIORITY:1", "CATEGORIES:shop")) {
            assertContains(file, line)
        }
        assertEquals("Milk", tasks().single { it.id == id }.title)
    }

    @Test
    fun `what is not here any more says so`() = runTest {
        family()

        assertEquals(UiMessage.TASK_NOT_ON_DEVICE, repository.setDone(999, true).message())
    }

    @Test
    fun `taking back does not end a series that has just started`() = runTest {
        start("a" to "STATUS:COMPLETED\nCOMPLETED:20260101T000000Z")
        val undo = repository.setDone(task("a").id, false).getOrThrow()
        sync.pushPending(account)
        val file = server.files("home").getValue("a")
        server.put("home", "a", file.replace("END:VTODO", "RRULE:FREQ=DAILY\r\nEND:VTODO"))
        sync.sync(account)

        repository.undo(undo).getOrThrow()

        assertEquals(emptyList(), closed())
    }

    @Test
    fun `a subtask already deleted does not count`() = runTest {
        start("a" to "", "b" to "RELATED-TO:a\nRRULE:FREQ=DAILY\nDUE:20270115T080000Z", "c" to "RELATED-TO:a")
        repository.deleteTask(task("b").id).getOrThrow()

        assertTrue(repository.setDone(task("a").id, true).isSuccess)
        repository.undo(repository.deleteTask(task("a").id).getOrThrow())

        assertEquals(listOf("a", "c"), tasks().map { it.uid }.sorted())
    }
}
