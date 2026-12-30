package com.desarrollodroide.nextcloudapps.data.repository.tasks

import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.TasksSyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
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
    private val repository = TasksRepositoryImpl(dao, { zone }) { now }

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
    fun `one that repeats in a way that is not understood keeps a date`() = runTest {
        start("a" to "RRULE:FREQ=DAILY\nEXDATE;VALUE=DATE:20270116\nDUE;VALUE=DATE:20270115")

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

    private fun day(day: Int, minute: Int? = null) = TaskDate(LocalDate(2027, 1, day).toEpochDays(), minute)

    @Test
    fun `without a date it does not repeat any more and its reminders stay when they were`() = runTest {
        start(
            "a" to "DUE:20270115T080000Z\nRRULE:FREQ=DAILY\n" +
                "BEGIN:VALARM\nACTION:DISPLAY\nTRIGGER;RELATED=END:-PT30M\nEND:VALARM\n" +
                "BEGIN:VALARM\nACTION:DISPLAY\nTRIGGER:-PT5M\nEND:VALARM"
        )

        change("a", TaskChange.Dates(TaskDates())).getOrThrow()

        assertNull(task("a").repeat)
        // Nine in Berlin, half an hour before. The other one is from a start that it never had.
        assertEquals(
            listOf(TaskReminder(at = day(15, 8 * 60 + 30)), TaskReminder(minutesBefore = 5)), task("a").reminders
        )
        assertNull(lineOf("a", "RRULE"))
        assertEquals("TRIGGER;VALUE=DATE-TIME:20270115T073000Z", lineOf("a", "TRIGGER;VALUE"))
    }

    @Test
    fun `how it repeats is chosen and taken away`() = runTest {
        start("a" to "DUE:20270115T080000Z", "none" to "", "odd" to "DUE:20270115T080000Z\nRDATE:20270116T080000Z")
        val weekly = TaskRepeat(TaskRepeat.Frequency.WEEK, 2, weekDays = listOf(1, 5), until = day(31).epochDay)

        change("a", TaskChange.Repeat(weekly)).getOrThrow()
        assertEquals(weekly, task("a").repeat)
        assertEquals("RRULE:FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,FR;UNTIL=20270131T225900Z", lineOf("a", "RRULE"))
        assertEquals(UiMessage.TASK_REPEAT_NEEDS_DATE, change("none", TaskChange.Repeat(weekly)).message())
        assertEquals(UiMessage.TASK_REPEATS, change("odd", TaskChange.Repeat(weekly)).message())

        change("a", TaskChange.Repeat(null)).getOrThrow()
        assertNull(lineOf("a", "RRULE"))
    }

    @Test
    fun `one told to repeat here goes on to its next date before it has gone up`() = runTest {
        start("a" to "DUE;VALUE=DATE:20270115")
        change("a", TaskChange.Repeat(TaskRepeat(TaskRepeat.Frequency.DAY))).getOrThrow()

        val undo = repository.setDone(task("a").id, true).getOrThrow() as TaskUndo.Progress

        assertEquals(day(16), undo.next)
        assertEquals("DUE;VALUE=DATE:20270116", lineOf("a", "DUE"))
    }

    @Test
    fun `only the reminders that were put and removed change`() = runTest {
        start("a" to "DUE:20270115T080000Z\nBEGIN:VALARM\nACTION:DISPLAY\nTRIGGER:-PT5M\nEND:VALARM")
        val seen = task("a").reminders
        val late = "BEGIN:VALARM\r\nACTION:EMAIL\r\nTRIGGER:-PT1H\r\nEND:VALARM\r\nEND:VTODO"
        server.put("home", "a", server.files("home").getValue("a").replace("END:VTODO", late))
        sync.sync(account)

        val tenBefore = TaskReminder(minutesBefore = 10, isFromStart = false)
        change("a", TaskChange.Reminders(listOf(tenBefore), from = seen)).getOrThrow()

        assertEquals(listOf(TaskReminder(minutesBefore = 60), tenBefore), task("a").reminders)
        assertEquals("ACTION:EMAIL", lineOf("a", "ACTION"))
    }

    @Test
    fun `where its address and who sees it`() = runTest {
        start("a" to "")

        change("a", TaskChange.Location(" Calle Mayor, 1\n")).getOrThrow()
        change("a", TaskChange.Url("https://example.com/a,b\n")).getOrThrow()
        change("a", TaskChange.Access(TaskAccess.CONFIDENTIAL)).getOrThrow()
        change("a", TaskChange.Pinned(true)).getOrThrow()
        change("a", TaskChange.SubtasksHidden(true)).getOrThrow()
        change("a", TaskChange.ClosedSubtasksHidden(true)).getOrThrow()

        assertEquals("LOCATION:Calle Mayor\\, 1", lineOf("a", "LOCATION"))
        assertEquals("URL:https://example.com/a,b", lineOf("a", "URL"))
        assertEquals("CLASS:CONFIDENTIAL", lineOf("a", "CLASS"))
        assertEquals("X-PINNED:true", lineOf("a", "X-PINNED"))
        assertEquals("X-OC-HIDESUBTASKS:1", lineOf("a", "X-OC-HIDES"))
        assertEquals("X-OC-HIDECOMPLETEDSUBTASKS:1", lineOf("a", "X-OC-HIDEC"))
        assertTrue(task("a").let { it.pinned && it.hidesSubtasks && it.hidesClosedSubtasks })
    }

    @Test
    fun `when it was done can be put right`() = runTest {
        start("a" to "STATUS:COMPLETED\nCOMPLETED:20270110T100000Z", "open" to "")

        change("a", TaskChange.CompletedAt(day(9, 9 * 60))).getOrThrow()
        change("open", TaskChange.CompletedAt(day(9, 9 * 60))).getOrThrow()

        assertEquals("COMPLETED:20270109T080000Z", lineOf("a", "COMPLETED"))
        assertEquals(TaskSync.SAVED, task("open").sync)
    }

    @Test
    fun `the state goes with how much is done`() = runTest {
        start("a" to "", "b" to "RELATED-TO:a\nPERCENT-COMPLETE:40\nSTATUS:IN-PROCESS")
        suspend fun state(uid: String) = task(uid).let { it.status to it.percent }

        repository.setStatus(task("a").id, TaskStatus.IN_PROCESS).getOrThrow()
        assertEquals(TaskStatus.IN_PROCESS to 1, state("a"))

        val undo = repository.setStatus(task("a").id, TaskStatus.CANCELLED).getOrThrow()
        assertEquals(TaskStatus.CANCELLED to 1, state("a"))
        assertEquals(TaskStatus.CANCELLED to 40, state("b"))
        repository.undo(undo).getOrThrow()
        assertEquals(TaskStatus.IN_PROCESS to 40, state("b"))

        repository.setStatus(task("a").id, TaskStatus.COMPLETED).getOrThrow()
        assertEquals(listOf("a", "b"), closed())

        // Going on with one inside opens the one it is in.
        repository.setPercent(task("b").id, 70).getOrThrow()
        assertEquals(TaskStatus.IN_PROCESS to 70, state("b"))
        assertEquals(TaskStatus.NEEDS_ACTION to 0, state("a"))
        assertNull(lineOf("b", "COMPLETED"))

        repository.setPercent(task("b").id, 100).getOrThrow()
        assertEquals(TaskStatus.COMPLETED to 100, state("b"))
        repository.setStatus(task("b").id, TaskStatus.NEEDS_ACTION).getOrThrow()
        assertEquals(TaskStatus.NEEDS_ACTION to 0, state("b"))
    }

    @Test
    fun `one that was cancelled can be done`() = runTest {
        start("a" to "STATUS:CANCELLED")

        repository.setDone(task("a").id, true).getOrThrow()

        assertEquals("STATUS:COMPLETED", lineOf("a", "STATUS"))
    }

    @Test
    fun `another one the same has everything and is another`() = runTest {
        start(
            "a" to "CREATED:20200101T000000Z\nX-OTHER:1\nLOCATION:here\n" +
                "BEGIN:VALARM\nACTION:EMAIL\nTRIGGER:-PT5M\nEND:VALARM",
            "b" to "RELATED-TO:a", "c" to "RELATED-TO:b", "p" to ""
        )

        val id = repository.duplicateTask(task("a").id).getOrThrow()
        assertTrue(sync.pushPending(account).isSuccess)

        val copy = tasks().single { it.id == id }
        val inside = tasks().single { it.parentUid == copy.uid }
        assertEquals("a" to "b", copy.title to inside.title)
        assertEquals("c", tasks().single { it.parentUid == inside.uid }.title)
        val ics = server.files("home").values.single { "UID:${copy.uid}\r\n" in it }
        for (line in listOf("X-OTHER:1", "ACTION:EMAIL", "LOCATION:here", "CREATED:20270115T080000Z")) {
            assertContains(ics, line)
        }
        assertEquals(7, server.files("home").size)
        assertEquals(TaskSync.SAVED, task("a").sync)
    }

    @Test
    fun `one inside is duplicated beside it`() = runTest {
        family()

        val id = repository.duplicateTask(task("b").id).getOrThrow()

        assertEquals("a", tasks().single { it.id == id }.parentUid)
    }

    @Test
    fun `a task goes inside another one with the ones it has and comes out`() = runTest {
        family()
        server.addList("lab")
        server.put("lab", "x", taskFile("x", "x", "STATUS:COMPLETED\r\n"))
        sync.sync(account)

        assertEquals(
            UiMessage.TASK_INSIDE_ITSELF, repository.nestTask(task("a").id, task("c").id).message()
        )
        repository.nestTask(task("b").id, task("x").id).getOrThrow()

        assertEquals("x", task("b").parentUid)
        assertEquals("b", task("c").parentUid)
        assertEquals(setOf(listId("lab")), setOf(task("b").listId, task("c").listId))
        // One that is done has nothing left inside.
        assertEquals(emptyList(), closed())
        assertTrue(sync.pushPending(account).isSuccess)
        assertEquals(listOf("b", "c", "x"), server.uids("lab"))

        repository.nestTask(task("b").id, null).getOrThrow()
        assertNull(task("b").parentUid)
        assertEquals("b", task("c").parentUid)
    }

    @Test
    fun `putting one in its place moves as few as possible`() = runTest {
        start(*(1..4).map { "t$it" to "X-APPLE-SORT-ORDER:${it * 10}" }.toTypedArray())
        suspend fun order() = tasks().sortedBy { it.order }.map { it.uid }
        suspend fun move(uid: String, to: Int) {
            val left = tasks().sortedBy { it.order }.map { it.id } - task(uid).id
            repository.arrangeTasks(task(uid).id, left.take(to) + task(uid).id + left.drop(to)).getOrThrow()
        }

        move("t4", 1)
        assertEquals(listOf("t1", "t4", "t2", "t3"), order())
        assertEquals(listOf("t4"), tasks().filter { it.sync != TaskSync.SAVED }.map { it.uid })
        move("t1", 3)
        assertEquals(listOf("t4", "t2", "t3", "t1"), order())
        move("t1", 0)
        assertEquals(listOf("t1", "t4", "t2", "t3"), order())
    }

    @Test
    fun `without a place they go as they were created`() = runTest {
        start("late" to "CREATED:20270102T000000Z", "soon" to "CREATED:20270101T000000Z", "first" to "")

        assertEquals(listOf("first", "soon", "late"), tasks().sortedBy { it.order }.map { it.uid })

        val ids = listOf("late", "first", "soon").map { task(it).id }
        repository.arrangeTasks(ids[0], ids).getOrThrow()
        assertEquals(listOf("late", "first", "soon"), tasks().sortedBy { it.order }.map { it.uid })
    }

    @Test
    fun `the closed ones of a list are deleted at once and come back`() = runTest {
        start("a" to "STATUS:COMPLETED", "b" to "RELATED-TO:a", "c" to "", "d" to "STATUS:CANCELLED")

        val undo = repository.deleteClosed(listId("home")).getOrThrow()
        assertEquals(listOf("c"), tasks().map { it.uid })

        repository.undo(undo).getOrThrow()
        assertEquals(4, tasks().size)
    }

    @Test
    fun `the file of a task says what is on the screen`() = runTest {
        start("a" to "X-OTHER:1")
        assertEquals(server.files("home").getValue("a"), repository.exportTask(task("a").id).getOrThrow())

        change("a", TaskChange.Title("other")).getOrThrow()

        val ics = repository.exportTask(task("a").id).getOrThrow()
        assertContains(ics, "SUMMARY:other")
        assertContains(ics, "X-OTHER:1")
    }

    @Test
    fun `in the list of somebody else only the owner says who sees a task`() = runTest {
        server.addList("home", ownerName = "luis")
        server.put("home", "a")
        sync.sync(account)

        assertEquals(UiMessage.TASK_READ_ONLY, change("a", TaskChange.Access(TaskAccess.PRIVATE)).message())
    }
}
