package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.tasks.taskFile
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskSync
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.UserFacing
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What is written here gets to the server, whatever happens on the way, and nothing of it is lost without asking. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TasksUploadTest : TasksUploadScenario() {

    // ==================== Creating ====================

    @Test
    fun `a new task has the same place before and after it goes up`() = runTest {
        start()
        server.put("home", "old", taskFile("old", "old", "CREATED:20200101T000000Z\r\n"))
        syncAll()
        repository.addTask(account, NewTask(listId("home"), "new")).getOrThrow()
        val before = task("new")
        for (id in listOf(before.id, task("old").id)) repository.duplicateTask(id).getOrThrow()
        val written = tasks().associate { it.id to (it.order to it.createdAt) }

        now += 3_600_000
        assertTrue(sync.pushPending(account).isSuccess)
        syncAll()

        assertNotNull(before.createdAt)
        assertEquals(before.createdAt, before.modifiedAt)
        assertEquals(4, written.size)
        assertEquals(written, tasks().associate { it.id to (it.order to it.createdAt) })
    }

    @Test
    fun `a new task is there at once and goes up when it can`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), " Milk ", tags = listOf("shop", " shop", "")))

        assertEquals(TaskSync.WAITING, task("Milk").sync)
        assertEquals(1, uploadCount())
        assertEquals(listOf("add home"), push())

        assertContains(server.files("home").values.single(), "SUMMARY:Milk")
        assertEquals(listOf("shop"), task("Milk").tags)
        assertAllSaved()
    }

    @Test
    fun `a new task whose answer is lost is not created twice`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        loseNextAnswer("save")
        push(expectSuccess = false)
        assertEquals(TaskSync.WAITING, task("Milk").sync)

        assertEquals(listOf("tasks home 1"), push())

        assertEquals(1, server.files("home").size)
        assertAllSaved()
    }

    @Test
    fun `a new task that comes back with the download before knowing of it is the same one`() = runTest {
        start("a")
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        val id = task("Milk").id
        loseNextAnswer("save")
        push(expectSuccess = false)
        var isFirst = true
        server.before = { if (it == "tasks home 1" && isFirst) { isFirst = false; throw HttpException(500, "busy") } }

        syncAll(expectSuccess = false)
        server.before = {}

        assertEquals(listOf("Milk", "a"), titles())
        assertEquals(id, task("Milk").id)
        assertAllSaved()
    }

    @Test
    fun `a new task changed meanwhile by somebody else keeps both changes`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        loseNextAnswer("save")
        push(expectSuccess = false)
        val (file, ics) = server.files("home").entries.single().toPair()
        server.put("home", file, ics.replace("END:VTODO", "PRIORITY:1\r\nEND:VTODO"))
        change("Milk", TaskChange.Notes("Two litres"))

        push()

        assertEquals(1 to "Two litres", task("Milk").let { it.priority to it.notes })
        assertAllSaved()
    }

    @Test
    fun `a new task that never got there is sent again`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        server.before = { throw RuntimeException("offline") }
        push(expectSuccess = false)
        server.before = {}

        push()

        assertEquals(1, server.files("home").size)
        assertAllSaved()
    }

    @Test
    fun `a new task in a list that only lets it be read asks where to save it`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        server.setCanWrite("home", false)

        push()

        assertEquals(TaskProblem.Kind.NOT_ALLOWED to "home", problems().single().let { it.kind to it.listName })
        assertEquals(emptyList(), push())

        repository.answer(task("Milk").id, TaskAnswer.SaveIn(listId("lab"))).getOrThrow()
        push()
        assertEquals(1, server.files("lab").size)
        assertAllSaved()
    }

    // ==================== Changing ====================

    @Test
    fun `a change is one request and only its line`() = runTest {
        start()
        val alarm = "BEGIN:VALARM\r\nTRIGGER:-PT5M\r\nEND:VALARM\r\n"
        val odd = taskFile("a", "a", "X-ODD;P=\"a:b\":c\r\nRRULE:FREQ=DAILY\r\n$alarm")
        server.put("home", "a", odd)
        syncAll()

        rename("a", "b")
        assertEquals(listOf("save home/a.ics"), push())

        val left = server.files("home").getValue("a").split("\r\n").filterNot { "DTSTAMP" in it || "LAST-MOD" in it }
        assertEquals(odd.replace("SUMMARY:a", "SUMMARY:b").split("\r\n"), left)
        assertAllSaved()
    }

    @Test
    fun `a change that is taken back before going up asks for nothing`() = runTest {
        start("a")
        rename("a", "b")
        rename("b", "a")

        assertEquals(TaskSync.SAVED, task("a").sync)
        assertEquals(emptyList(), push())
    }

    @Test
    fun `a change whose answer is lost is known as its own`() = runTest {
        start("a")
        rename("a", "b")
        loseNextAnswer("save")
        push(expectSuccess = false)

        assertEquals(listOf("tasks home 1"), push())

        assertEquals(listOf("b"), titles())
        assertAllSaved()
    }

    @Test
    fun `what is written after a lost answer is not a conflict with oneself`() = runTest {
        start("a")
        rename("a", "b")
        loseNextAnswer("save")
        push(expectSuccess = false)
        rename("b", "c")

        assertEquals(listOf("tasks home 1", "save home/a.ics"), push())

        assertEquals(listOf("c"), titles())
        assertAllSaved()
    }

    @Test
    fun `taking back a change whose answer was lost takes it back on the server`() = runTest {
        start("a")
        rename("a", "b")
        loseNextAnswer("save")
        push(expectSuccess = false)
        rename("b", "a")

        push()

        assertEquals(listOf("a"), titles())
        assertContains(server.files("home").getValue("a"), "SUMMARY:a")
        assertAllSaved()
    }

    @Test
    fun `the request is repeated on the way and runs into itself`() = runTest {
        start("a")
        rename("a", "b")
        // The first one got there. The one that tells the answer is its repetition.
        server.afterwards = { server.afterwards = {}; throw HttpException(412, "Another version") }

        push()

        assertEquals(listOf("b"), titles())
        assertAllSaved()
    }

    @Test
    fun `what is written while it goes up goes up after it`() = runTest {
        start("a")
        rename("a", "b")
        server.before = { if (it.startsWith("save")) { server.before = {}; rename("b", "c") } }

        assertEquals(listOf("save home/a.ics", "save home/a.ics"), push())

        assertEquals(listOf("c"), titles())
        assertAllSaved()
    }

    @Test
    fun `what is taken back while it goes up is taken back on the server`() = runTest {
        start("a")
        rename("a", "b")
        server.before = { if (it.startsWith("save")) { server.before = {}; rename("b", "a") } }

        push()

        assertEquals(listOf("a"), titles())
        assertAllSaved()
    }

    @Test
    fun `a request that has gone out is finished although nobody waits for it`() = runTest {
        start("a")
        rename("a", "b")
        val answer = CompletableDeferred<Unit>()
        server.before = { if (it.startsWith("save")) answer.await() }

        val job = launch { sync.pushPending(account) }
        runCurrent()
        job.cancel()
        answer.complete(Unit)
        job.join()
        server.before = {}

        assertAllSaved()
    }

    @Test
    fun `a server that keeps the file in its own way`() = runTest {
        start("a")
        server.retouch = { it.replace("END:VTODO", "X-SERVER:1\r\nEND:VTODO") }
        rename("a", "b")
        repository.addTask(account, NewTask(listId("home"), "Milk"))

        push()
        server.retouch = { it }

        assertEquals(listOf("Milk", "b"), titles())
        assertAllSaved()
    }

    @Test
    fun `without a connection it does not insist and nothing is lost`() = runTest {
        start("a", "b")
        rename("a", "a2")
        rename("b", "b2")
        server.before = { throw RuntimeException("offline") }
        assertTrue(push(expectSuccess = false).size <= 2)
        assertEquals(2, uploadCount())
        server.before = {}

        push()

        assertEquals(listOf("a2", "b2"), titles())
        assertAllSaved()
    }

    @Test
    fun `a server that is busy is tried again and does not stop the others`() = runTest {
        start("a", "b")
        rename("a", "a2")
        rename("b", "b2")
        for (status in listOf(423, 500)) {
            server.before = { if (it == "save home/a.ics") throw HttpException(status, "busy") }
            push(expectSuccess = false)
            assertEquals(1, uploadCount(), "$status")
        }
        server.before = {}
        push()

        assertAllSaved()
    }

    // ==================== Both sides ====================

    @Test
    fun `what changed on each side ends up together`() = runTest {
        start("a")
        change("a", TaskChange.Notes("from here"))
        server.put("home", "a", taskFile("a", "from there"))

        assertEquals(listOf("save home/a.ics", "tasks home 1", "save home/a.ics"), push())

        assertEquals("from here", task("from there").notes)
        assertAllSaved()
    }

    @Test
    fun `a newer version that comes first waits next to what is written`() = runTest {
        start("a")
        change("a", TaskChange.Notes("from here"))
        server.before = { if (it.startsWith("save")) throw HttpException(500, "busy") }
        server.put("home", "a", taskFile("a", "from there"))
        syncAll(expectSuccess = false)
        assertEquals("from here", tasks().single().notes)
        server.before = {}

        // What became of the last one is not known.
        assertEquals(listOf("tasks home 1", "save home/a.ics"), push())

        assertEquals("from here", task("from there").notes)
        assertAllSaved()
    }

    @Test
    fun `the same change on both sides is nothing to upload`() = runTest {
        start("a")
        rename("a", "b")
        server.put("home", "a", taskFile("a", "b"))

        assertEquals(listOf("save home/a.ics", "tasks home 1"), push())

        assertAllSaved()
    }

    @Test
    fun `two titles are asked about and nothing goes up meanwhile`() = runTest {
        start("a")
        rename("a", "mine")
        server.put("home", "a", taskFile("a", "theirs"))

        push()

        val problem = problems().single()
        assertEquals(TaskProblem.Kind.CHANGED_ON_BOTH_SIDES, problem.kind)
        assertEquals("mine", problem.task.title)
        assertEquals("theirs" to null, problem.serverTitle to problem.serverNotes)
        assertEquals(TaskSync.NEEDS_YOU, task("mine").sync)
        assertEquals(0 to 1, uploadCount() to sync.observePendingSyncCount(account).first())
        assertEquals(emptyList(), push())
        assertContains(server.files("home").getValue("a"), "theirs")
    }

    private suspend fun conflict(answer: TaskAnswer): Task {
        start("a")
        change("a", TaskChange.Notes("mine"))
        change("a", TaskChange.Priority(1))
        server.put("home", "a", taskFile("a", "new title", "DESCRIPTION:theirs\r\n"))
        push()
        repository.answer(problems().single().task.id, answer).getOrThrow()
        push()
        assertAllSaved()
        return tasks().single().also { assertEquals("new title" to 1, it.title to it.priority) }
    }

    @Test
    fun `keeping mine`() = runTest { assertEquals("mine", conflict(TaskAnswer.KeepMine).notes) }

    @Test
    fun `keeping the one of the server`() = runTest { assertEquals("theirs", conflict(TaskAnswer.KeepServers).notes) }

    @Test
    fun `keeping both`() = runTest { assertEquals("mine\n\ntheirs", conflict(TaskAnswer.KeepBoth).notes) }

    @Test
    fun `a question goes away when the server agrees`() = runTest {
        start("a")
        rename("a", "mine")
        server.put("home", "a", taskFile("a", "theirs"))
        push()
        server.put("home", "a", taskFile("a", "mine"))

        syncAll()

        assertAllSaved()
    }

    @Test
    fun `somebody who does not stop changing it does not stop the app`() = runTest {
        start("a")
        change("a", TaskChange.Priority(1))
        var turn = 0
        server.before = { if (it.startsWith("save")) server.put("home", "a", taskFile("a", "turn ${++turn}")) }

        assertTrue(push().size < 10)
        assertEquals(1, uploadCount())
        server.before = {}
        push()

        assertEquals(1, tasks().single().priority)
        assertAllSaved()
    }

    // ==================== Refusals ====================

    @Test
    fun `a change in a list that can only be read now`() = runTest {
        start("a")
        rename("a", "b")
        server.setCanWrite("home", false)

        assertEquals(listOf("save home/a.ics", "tasks home 1"), push())
        assertEquals(TaskProblem.Kind.NOT_ALLOWED, problems().single().kind)

        repository.answer(task("b").id, TaskAnswer.SaveIn(listId("lab"))).getOrThrow()
        push()

        assertEquals(listOf("a", "b"), titles())
        assertContains(server.files("lab").values.single(), "SUMMARY:b")
        assertAllSaved()
    }

    @Test
    fun `discarding goes back to what the server has`() = runTest {
        start("a")
        rename("a", "b")
        server.setCanWrite("home", false)
        push()

        repository.answer(task("b").id, TaskAnswer.Discard).getOrThrow()

        assertEquals(listOf("a"), titles())
        assertAllSaved()
    }

    @Test
    fun `a file the server does not take waits for the user and is not a failure`() = runTest {
        start("a")
        server.refusesFile = { 415 }
        rename("a", "b")
        push()
        assertEquals(TaskProblem.Kind.REFUSED, problems().single().kind)
        assertEquals(emptyList(), push())

        server.refusesFile = { null }
        repository.answer(task("b").id, TaskAnswer.TryAgain).getOrThrow()
        push()

        assertEquals(listOf("b"), titles())
        assertAllSaved()
    }

    // ==================== Deleting ====================

    private suspend fun delete(title: String) = repository.deleteTask(task(title).id).getOrThrow()

    @Test
    fun `a deletion waits while it can be taken back`() = runTest {
        start("a", "b")
        val undo = delete("a")
        assertEquals(listOf("b"), titles())
        assertEquals(listOf("lists"), requestsOf { now -= 60_000; sync.sync(account) })

        repository.undo(undo)

        assertEquals(listOf("a", "b"), titles())
        assertEquals(emptyList(), push())
        assertAllSaved()
    }

    @Test
    fun `a deletion goes out by itself when its time is over`() = runTest {
        start("a", "b")
        delete("a")
        server.requests.clear()

        val job = launch { sync.pushPending(account) }
        runCurrent()
        assertEquals(emptyList(), server.requests)
        now += 8_001
        job.join()

        assertEquals(listOf("delete home/a.ics"), server.requests)
        assertEquals(listOf("b"), titles())
        assertAllSaved()
    }

    @Test
    fun `a deletion whose answer is lost is not a failure the next time`() = runTest {
        start("a")
        delete("a")
        loseNextAnswer("delete")
        push(expectSuccess = false)

        push()

        assertEquals(emptyList(), dao.tasks.value)
        assertEquals(emptyList(), sync.notices.value)
    }

    @Test
    fun `a task that never went up is deleted without telling the server`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        delete("Milk")

        assertEquals(emptyList(), push())
        assertEquals(emptyList(), dao.tasks.value)
    }

    @Test
    fun `a new task whose answer was lost is deleted on the server too`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        loseNextAnswer("save")
        push(expectSuccess = false)
        delete("Milk")

        push()

        assertEquals(emptyMap(), server.files("home"))
        assertEquals(emptyList(), dao.tasks.value)
    }

    @Test
    fun `what somebody has changed is not deleted`() = runTest {
        start("a")
        delete("a")
        server.put("home", "a", taskFile("a", "changed"))

        push()

        assertEquals(listOf("changed"), titles())
        val notice = sync.notices.value.single() as UiText.Of
        assertEquals(UiMessage.TASK_CHANGED_NOT_DELETED, notice.message)
        sync.noticesShown(sync.notices.value)
        assertEquals(emptyList(), sync.notices.value)
        assertAllSaved()
    }

    private suspend fun family() {
        start()
        server.put("home", "z-parent", taskFile("parent", "parent"))
        server.put("home", "child", taskFile("child", "child", "RELATED-TO:parent\r\n"))
        server.put("home", "grandchild", taskFile("grandchild", "grandchild", "RELATED-TO:child\r\n"))
        syncAll()
        // Whatever the order they came in.
        dao.tasks.value = dao.tasks.value.map { it.copy(id = 100 - it.id) }
    }

    @Test
    fun `the ones inside go after their parent`() = runTest {
        family()
        delete("parent")

        assertEquals(
            listOf("delete home/z-parent.ics", "delete home/child.ics", "delete home/grandchild.ics"), push()
        )
        assertEquals(emptyList(), dao.tasks.value)
    }

    @Test
    fun `a parent that cannot be deleted keeps the ones inside`() = runTest {
        family()
        delete("parent")
        server.setCanWrite("home", false)

        assertEquals(listOf("delete home/z-parent.ics", "tasks home 1"), push())

        assertEquals(listOf("child", "grandchild", "parent"), titles())
        assertEquals(UiMessage.TASK_DELETE_REFUSED, (sync.notices.value.single() as UiText.Of).message)
        assertAllSaved()
    }

    @Test
    fun `a parent that is still to be deleted keeps the ones inside waiting`() = runTest {
        family()
        delete("parent")
        server.before = { if ("parent" in it) throw HttpException(500, "busy") }

        assertEquals(listOf("delete home/z-parent.ics"), push(expectSuccess = false))

        assertEquals(3, server.files("home").size)
        server.before = {}
        push()
        assertEquals(emptyMap(), server.files("home"))
    }

    @Test
    fun `a deletion taken back too late creates it again as it was`() = runTest {
        start()
        val odd = taskFile("a", "a", "X-ODD:1\r\n")
        server.put("home", "a", odd)
        syncAll()
        val undo = delete("a")
        server.before = { if (it.startsWith("delete")) { server.before = {}; repository.undo(undo).getOrThrow() } }

        push()

        assertEquals(listOf("a"), titles())
        assertContains(server.files("home").values.single(), "X-ODD:1")
        assertAllSaved()
    }

    // ==================== Moving ====================

    @Test
    fun `moving is one request and the task is the same`() = runTest {
        start("a")
        val id = task("a").id
        repository.moveTask(id, listId("lab")).getOrThrow()

        assertEquals(listOf("move home/a.ics lab", "tasks lab 1"), push())

        assertEquals(id to listId("lab"), task("a").let { it.id to it.listId })
        assertEquals(listOf("a"), titlesOnServer("lab"))
        assertAllSaved()
    }

    @Test
    fun `moving and changing`() = runTest {
        start("a")
        repository.moveTask(task("a").id, listId("lab")).getOrThrow()
        rename("a", "b")

        push()

        assertEquals(listOf("b"), titlesOnServer("lab"))
        assertAllSaved()
    }

    @Test
    fun `moving when the answer is lost`() = runTest {
        start("a")
        val id = task("a").id
        repository.moveTask(id, listId("lab")).getOrThrow()
        loseNextAnswer("move")
        push(expectSuccess = false)

        push()

        assertEquals(id, task("a").id)
        assertAllSaved()
    }

    @Test
    fun `a move that has not gone out yet survives everything being compared`() = runTest {
        start("a")
        val id = task("a").id
        repository.moveTask(id, listId("lab")).getOrThrow()
        server.before = { if (it.startsWith("move")) throw HttpException(500, "busy") }
        server.put("lab", "x")
        server.put("home", "y")
        dao.lists.value = dao.lists.value.map { it.copy(fullCheckAt = 0) }

        syncAll(expectSuccess = false)

        assertEquals(listOf("a", "x", "y"), titles())
        assertEquals(id to listId("lab"), task("a").let { it.id to it.listId })
        server.before = {}
        syncAll()
        assertEquals(listOf("a", "x"), titlesOnServer("lab"))
        assertAllSaved()
    }

    @Test
    fun `a move whose answer is lost and is found in the other list`() = runTest {
        start("a")
        val id = task("a").id
        repository.moveTask(id, listId("lab")).getOrThrow()
        loseNextAnswer("move")
        push(expectSuccess = false)
        var isFirst = true
        server.before = { if (it == "tasks lab 1" && isFirst) { isFirst = false; throw HttpException(500, "busy") } }
        syncAll(expectSuccess = false)
        server.before = {}

        syncAll()

        assertEquals(id, task("a").id)
        assertAllSaved()
    }

    @Test
    fun `the ones inside move along and one alone leaves its parent`() = runTest {
        family()
        repository.moveTask(task("child").id, listId("lab")).getOrThrow()

        assertEquals(null to "child", task("child").parentUid to task("grandchild").parentUid)
        assertEquals(setOf(listId("lab")), listOf(task("child"), task("grandchild")).map { it.listId }.toSet())
        push()
        assertEquals(listOf("child", "grandchild"), titlesOnServer("lab"))
        assertAllSaved()
    }

    @Test
    fun `a new task moved before going up is created where it is`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        repository.moveTask(task("Milk").id, listId("lab")).getOrThrow()

        assertEquals(listOf("add lab"), push())
        assertAllSaved()
    }

    @Test
    fun `a move that is not allowed`() = runTest {
        start("a")
        repository.moveTask(task("a").id, listId("lab")).getOrThrow()
        server.setCanWrite("lab", false)
        push()
        assertEquals(TaskProblem.Kind.NOT_ALLOWED to "lab", problems().single().let { it.kind to it.listName })

        repository.answer(task("a").id, TaskAnswer.Discard).getOrThrow()

        assertEquals(listId("home"), task("a").listId)
        assertAllSaved()
    }

    // ==================== Gone from where it was ====================

    @Test
    fun `what was written goes on in the list the task was moved to`() = runTest {
        start("a")
        val id = task("a").id
        change("a", TaskChange.Notes("from here"))
        server.moveElsewhere("home", "a", "lab")

        push()

        assertEquals(id to listId("lab"), task("a").let { it.id to it.listId })
        assertContains(server.files("lab").getValue("a"), "from here")
        assertAllSaved()
    }

    private suspend fun deletedElsewhere() {
        start()
        server.put("home", "a", taskFile("a", "a", "X-ODD:1\r\n"))
        syncAll()
        rename("a", "b")
        server.delete("home", "a")
        push()
        assertEquals(TaskProblem.Kind.DELETED_ELSEWHERE, problems().single().kind)
        assertEquals(listOf("lists"), syncAll())
    }

    @Test
    fun `one deleted elsewhere can be created again as it was`() = runTest {
        deletedElsewhere()

        repository.answer(task("b").id, TaskAnswer.CreateAgain).getOrThrow()
        push()

        assertContains(server.files("home").values.single(), "X-ODD:1")
        assertContains(server.files("home").values.single(), "SUMMARY:b")
        assertAllSaved()
    }

    @Test
    fun `one deleted elsewhere can be let go`() = runTest {
        deletedElsewhere()

        repository.answer(task("b").id, TaskAnswer.Discard).getOrThrow()

        assertEquals(emptyList(), dao.tasks.value)
        assertAllSaved()
    }

    @Test
    fun `one that is taken out of the trash is not asked about any more`() = runTest {
        deletedElsewhere()
        server.put("home", "a", taskFile("a", "a", "X-ODD:1\r\n"))

        syncAll()
        push()

        assertEquals(listOf("b"), titles())
        assertAllSaved()
    }

    @Test
    fun `one deleted elsewhere that was only done here goes without asking`() = runTest {
        start("a")
        repository.setDone(task("a").id, true).getOrThrow()
        server.delete("home", "a")

        push()

        assertEquals(emptyList(), dao.tasks.value)
    }

    @Test
    fun `nothing is decided about a missing task until every list has come`() = runTest {
        start("a")
        rename("a", "b")
        server.moveElsewhere("home", "a", "lab")
        server.before = { if (it == "changes lab" || it == "refs lab") throw HttpException(500, "busy") }
        push(expectSuccess = false)
        assertEquals(emptyList(), problems())
        server.before = {}

        syncAll()

        assertEquals(listId("lab"), task("b").listId)
        assertAllSaved()
    }

    @Test
    fun `a list that goes leaves what was written in it`() = runTest {
        start("a", "b", "c")
        rename("a", "a2")
        repository.setDone(task("b").id, true).getOrThrow()
        repository.addTask(account, NewTask(listId("home"), "new"))
        server.removeList("home")

        syncAll()

        assertEquals(listOf("a2", "new"), problems().map { it.task.title })
        assertEquals(setOf(TaskProblem.Kind.LIST_GONE), problems().map { it.kind }.toSet())
        for (problem in problems()) repository.answer(problem.task.id, TaskAnswer.SaveIn(listId("lab"))).getOrThrow()
        push()
        assertEquals(2, server.files("lab").size)
        assertEquals(listOf("a2", "new"), titles())
    }

    @Test
    fun `a task on its way to a list that goes stays where it was`() = runTest {
        start("a")
        repository.moveTask(task("a").id, listId("lab")).getOrThrow()
        server.removeList("lab")

        syncAll()

        assertEquals(listId("home"), task("a").listId)
        assertEquals(TaskSync.SAVED, task("a").sync)
    }

    @Test
    fun `a task on its way out of a list that goes gets to the other one`() = runTest {
        start("a")
        repository.moveTask(task("a").id, listId("lab")).getOrThrow()
        server.removeList("home")

        syncAll()

        assertEquals(1, server.files("lab").size)
        assertEquals(listOf("a"), titles())
    }

    @Test
    fun `with nothing to upload nothing is asked for`() = runTest {
        start("a")

        assertEquals(emptyList(), push())
        assertFalse(sync.pushPending(account).isFailure)
        assertEquals(TaskStatus.NEEDS_ACTION, task("a").status)
    }

    /** Until the lists are asked for, whoever answers has no idea of tasks. Then it is the server again. */
    private fun answerWithoutKnowing() {
        var isAway = true
        server.before = {
            if (it == "lists") isAway = false
            if (isAway) throw HttpException(404, "404 page not found")
        }
    }

    @Test
    fun `what seemed not to be there is looked for before it is given up`() = runTest {
        start("a", "b", "c")
        rename("a", "a2")
        repository.setDone(task("b").id, true).getOrThrow()
        repository.moveTask(task("c").id, listId("lab")).getOrThrow()
        answerWithoutKnowing()

        push()

        assertEquals(emptyList(), problems())
        assertContains(server.files("home").getValue("a"), "SUMMARY:a2")
        assertContains(server.files("home").getValue("b"), "STATUS:COMPLETED")
        assertEquals(listOf("c"), titlesOnServer("lab"))
        assertAllSaved()
    }

    @Test
    fun `what is not there when it is looked for again is given up`() = runTest {
        start("a", "b")
        rename("a", "a2")
        repository.setDone(task("b").id, true).getOrThrow()
        answerWithoutKnowing()
        // Forgotten as soon as it is done, so that only by looking for them it can be known.
        server.delete("home", "a")
        server.delete("home", "b")
        server.forgetChanges("home")

        push()

        assertEquals(TaskProblem.Kind.DELETED_ELSEWHERE, problems().single().kind)
        assertEquals(listOf("a2"), titles())
    }

    @Test
    fun `a new task in a list that is not there any more asks where to save it`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        server.removeList("home")

        push()

        assertEquals(TaskProblem.Kind.LIST_GONE, problems().single().kind)
    }

    // ==================== Cases that were wrong once ====================

    @Test
    fun `the same tags in another order are nothing to upload`() = runTest {
        start()
        server.put("home", "a", taskFile("a", "a", "CATEGORIES:x,y\r\n"))
        syncAll()

        change("a", TaskChange.Tags(listOf("y", "x")))

        assertEquals(emptyList(), push())
        assertAllSaved()
    }

    @Test
    fun `what the file cannot hold does not go up again and again`() = runTest {
        start("a")
        change("a", TaskChange.Notes("one\r\ntwo\u000Bthree\u0000"))
        change("a", TaskChange.Title(" a\u0007b\r\nc "))

        assertEquals(1, push().size)

        assertEquals("one\ntwothree", tasks().single().notes)
        assertEquals("ab c", tasks().single().title)
        assertAllSaved()
    }

    @Test
    fun `notes written on a version that is not the last one are asked about`() = runTest {
        start()
        server.put("home", "a", taskFile("a", "a", "DESCRIPTION:old\r\n"))
        syncAll()
        server.put("home", "a", taskFile("a", "a", "DESCRIPTION:theirs\r\n"))
        syncAll()

        // The user had opened it before.
        change("a", TaskChange.Notes("mine", from = "old"))
        push()

        assertEquals("theirs", problems().single().serverNotes)
        repository.answer(task("a").id, TaskAnswer.KeepBoth).getOrThrow()
        push()
        assertEquals("mine\n\ntheirs", task("a").notes)
        assertAllSaved()
    }

    @Test
    fun `notes written on an old version while something goes up keep both`() = runTest {
        start()
        server.put("home", "a", taskFile("a", "a", "DESCRIPTION:theirs\r\n"))
        syncAll()
        change("a", TaskChange.Priority(1))
        server.before = {
            if (it.startsWith("save")) { server.before = {}; change("a", TaskChange.Notes("mine", from = "old")) }
        }

        push()

        assertEquals("mine\n\ntheirs", task("a").notes)
        assertAllSaved()
    }

    @Test
    fun `a title that was only looked at does not go back to the old one`() = runTest {
        start("a")
        server.put("home", "a", taskFile("a", "theirs"))
        syncAll()

        change("theirs", TaskChange.Title("a", from = "a"))
        assertEquals(TaskSync.SAVED, task("theirs").sync)

        change("theirs", TaskChange.Title("mine", from = "a"))
        push()
        assertEquals("theirs", problems().single().serverTitle)
    }

    @Test
    fun `tags chosen on a version that is not the last one keep the new ones`() = runTest {
        start()
        server.put("home", "a", taskFile("a", "a", "CATEGORIES:x,y\r\n"))
        syncAll()
        server.put("home", "a", taskFile("a", "a", "CATEGORIES:x,y,theirs\r\n"))
        syncAll()

        change("a", TaskChange.Tags(listOf("y", "mine"), from = listOf("x", "y")))
        push()

        assertEquals(setOf("y", "theirs", "mine"), task("a").tags.toSet())
        assertAllSaved()
    }

    @Test
    fun `dates chosen on a version that is not the last one only change what was touched`() = runTest {
        suspend fun dates() = task("a").let { TaskDates(it.start, it.due) }
        fun file(day: Int) = taskFile("a", "a", "DUE;VALUE=DATE:202701$day\r\n")
        start()
        server.put("home", "a", file(11))
        syncAll()
        val opened = dates()
        server.put("home", "a", file(18))
        syncAll()
        val next = dates()
        assertEquals(opened.due!!.epochDay + 7, next.due?.epochDay)

        change("a", TaskChange.Dates(opened, from = opened))
        assertEquals(next, dates())
        assertEquals(TaskSync.SAVED, task("a").sync)

        change("a", TaskChange.Dates(opened.withStart(opened.due), from = opened))
        assertEquals(TaskDates(opened.due, next.due), dates())

        change("a", TaskChange.Dates(TaskDates(due = opened.due), from = next))
        assertEquals(opened.due, dates().due)
        push()
        assertAllSaved()
    }

    @Test
    fun `saving in another list is done whole or not at all`() = runTest {
        start("a")
        rename("a", "b")
        server.setCanWrite("home", false)
        push()
        val id = task("b").id
        var writes = 0
        dao.onWrite = { if (++writes == 2) throw IllegalStateException("closed") }
        assertTrue(repository.answer(id, TaskAnswer.SaveIn(listId("lab"))).isFailure)
        dao.onWrite = {}
        assertEquals(listOf("b"), titles())

        repository.answer(id, TaskAnswer.SaveIn(listId("lab"))).getOrThrow()
        push()

        assertEquals(listOf("b"), titlesOnServer("lab"))
        assertEquals(listOf("a", "b"), titles())
        assertAllSaved()
    }

    @Test
    fun `a task is not left open inside one that is closed`() = runTest {
        start("a")
        repository.setDone(task("a").id, true).getOrThrow()
        val new = NewTask(listId("home"), "inside", parentId = task("a").id)
        var writes = 0
        dao.onWrite = { if (++writes == 2) throw IllegalStateException("closed") }
        assertTrue(repository.addTask(account, new).isFailure)
        dao.onWrite = {}
        assertEquals(listOf("a"), titles())

        repository.addTask(account, new).getOrThrow()

        assertEquals(listOf(false, false), tasks().map { it.isClosed })
    }

    @Test
    fun `a deletion that has already gone out cannot be taken back and it is said`() = runTest {
        start("a")
        val undo = delete("a")
        push()

        val failure = repository.undo(undo).exceptionOrNull()

        assertEquals(UiMessage.TASK_ALREADY_DELETED.text(), assertIs<UserFacing>(failure).text)
        assertEquals(emptyList(), titles())
    }

    @Test
    fun `whoever signs in next is not told about the tasks of another`() = runTest {
        start("a", "b")
        delete("a")
        server.put("home", "a", taskFile("a", "changed"))
        push()
        assertEquals(1, sync.notices.value.size)
        sync.forget()
        assertEquals(emptyList(), sync.notices.value)

        // Nor about the one that was going out right then.
        syncAll()
        delete("b")
        server.put("home", "b", taskFile("b", "changed"))
        now += 60_000
        server.before = { if (it.startsWith("delete")) { server.before = {}; sync.forget() } }
        launch { sync.pushPending(account) }.join()

        assertEquals(emptyList(), sync.notices.value)
    }

    @Test
    fun `what was written before deleting is still there if it is not deleted`() = runTest {
        start("a")
        change("a", TaskChange.Notes("mine"))
        delete("a")
        server.put("home", "a", taskFile("a", "theirs"))

        push()

        assertEquals("mine", task("theirs").notes)
        assertAllSaved()
    }

    @Test
    fun `deleting with a question open leaves the question`() = runTest {
        start("a")
        change("a", TaskChange.Notes("mine"))
        server.put("home", "a", taskFile("a", "a", "DESCRIPTION:theirs\r\n"))
        push()
        delete("a")

        push()

        assertEquals("mine" to "theirs", problems().single().let { it.task.notes to it.serverNotes })
    }

    @Test
    fun `taking back a change that got there under somebody else's`() = runTest {
        start("a")
        rename("a", "b")
        loseNextAnswer("save")
        push(expectSuccess = false)
        val mine = server.files("home").getValue("a")
        server.put("home", "a", mine.replace("END:VTODO", "PRIORITY:1\r\nEND:VTODO"))
        rename("b", "a")

        push()

        assertEquals("a" to 1, tasks().single().let { it.title to it.priority })
        assertAllSaved()
    }

    @Test
    fun `writing on while the server keeps the file in its own way is not a conflict`() = runTest {
        start("a")
        change("a", TaskChange.Notes("one"))
        server.retouch = { it.replace("END:VTODO", "X-SERVER:1\r\nEND:VTODO") }
        server.before = { if (it.startsWith("save")) { server.before = {}; change("a", TaskChange.Notes("one two")) } }

        push()
        server.retouch = { it }

        assertEquals("one two", task("a").notes)
        assertAllSaved()
    }

    @Test
    fun `creating again one that is back already is the same one`() = createAgainWhenItIsBack(uidTaken = 409)

    @Test
    fun `also with an older server that says it in another way`() = createAgainWhenItIsBack(uidTaken = 400)

    private fun createAgainWhenItIsBack(uidTaken: Int) = runTest {
        server.uidTaken = uidTaken
        deletedElsewhere()
        server.put("home", "a", taskFile("a", "a", "X-ODD:1\r\n"))

        repository.answer(task("b").id, TaskAnswer.CreateAgain).getOrThrow()
        push()

        assertEquals(1, server.files("home").size)
        assertEquals(listOf("b"), titles())
        assertAllSaved()
    }

    @Test
    fun `a list that comes back brings what was written in it`() = runTest {
        start("a")
        rename("a", "b")
        val file = server.files("home").getValue("a")
        server.removeList("home")
        syncAll()
        assertEquals(TaskProblem.Kind.LIST_GONE, problems().single().kind)

        server.addList("home")
        server.put("home", "a", file)
        syncAll()

        assertEquals(listOf("b"), titles())
        assertAllSaved()
    }

    @Test
    fun `a file that is refused because of what it says waits for the user`() = runTest {
        start()
        server.refusesFile = { 400 }
        repository.addTask(account, NewTask(listId("home"), "Milk"))

        push()

        assertEquals(TaskProblem.Kind.REFUSED, problems().single().kind)
    }

    @Test
    fun `moving to a list with a file of the same name`() = runTest {
        start("a", "b")
        server.put("lab", "a", taskFile("other", "other"))
        syncAll()
        repository.moveTask(task("a").id, listId("lab")).getOrThrow()
        rename("b", "b2")

        push()

        assertEquals(listOf("a", "b2", "other"), titles())
        assertEquals(2, server.files("lab").size)
        assertAllSaved()
    }

    @Test
    fun `one that breaks something does not stop the others`() = runTest {
        start("a", "b")
        rename("a", "a2")
        rename("b", "b2")
        server.before = { if (it == "save home/a.ics") throw IllegalStateException("broken") }

        push(expectSuccess = false)

        assertContains(server.files("home").getValue("b"), "b2")
    }

    @Test
    fun `keeping both notes does not drop the title of the server`() = runTest {
        start("a")
        change("a", TaskChange.Notes("mine"))
        rename("a", "my title")
        server.put("home", "a", taskFile("a", "their title", "DESCRIPTION:theirs\r\n"))
        push()

        repository.answer(tasks().single().id, TaskAnswer.KeepBoth).getOrThrow()
        push()

        val problem = problems().single()
        assertEquals("their title" to null, problem.serverTitle to problem.serverNotes)
        repository.answer(problem.task.id, TaskAnswer.KeepServers).getOrThrow()
        push()
        assertEquals("mine\n\ntheirs", task("their title").notes)
        assertAllSaved()
    }

    @Test
    fun `a subtask whose new list goes is back inside its parent`() = runTest {
        family()
        repository.moveTask(task("child").id, listId("lab")).getOrThrow()
        server.removeList("lab")

        syncAll()

        assertEquals("parent", task("child").parentUid)
        assertEquals(TaskSync.SAVED, task("child").sync)
    }

    @Test
    fun `one moved by somebody before its answer was known is not created twice`() = runTest {
        start()
        repository.addTask(account, NewTask(listId("home"), "Milk"))
        loseNextAnswer("save")
        push(expectSuccess = false)
        server.moveElsewhere("home", server.files("home").keys.single(), "lab")

        push()

        assertEquals(0 to 1, server.files("home").size to server.files("lab").size)
        assertEquals(listId("lab"), task("Milk").listId)
        assertAllSaved()
    }

    @Test
    fun `one whose move got there without an answer is not taken for deleted`() = runTest {
        start("a")
        repository.moveTask(task("a").id, listId("lab")).getOrThrow()
        change("a", TaskChange.Notes("mine"))
        loseNextAnswer("move")

        // What the lists said was asked before the move.
        server.put("home", "b")
        syncAll(expectSuccess = false)

        assertEquals(emptyList(), problems())
        push()
        assertAllSaved()
    }
}
