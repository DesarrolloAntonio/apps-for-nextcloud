package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.tasks.FakeTasksDao
import com.desarrollodroide.nextcloudapps.data.repository.tasks.FakeTasksServer
import com.desarrollodroide.nextcloudapps.data.repository.tasks.TaskListsRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.tasks.TasksRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.tasks.taskFile
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TasksSyncManagerTest {

    private val account =
        NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana@example.com", appPassword = "p")
    private val server = FakeTasksServer()
    private val dao = FakeTasksDao()
    private var now = 1_000L * DAY
    private val guard = SignOutGuard()
    private val sync = TasksSyncManager(server, dao, guard) { now }
    private val repository = TasksRepositoryImpl(dao)
    private val lists = TaskListsRepositoryImpl(server, server, dao, guard)

    private suspend fun titles() = repository.observeTasks(account).first().map { it.title }.sorted()

    /** Syncs and gives back what was asked for. */
    private suspend fun requestsOf(expectSuccess: Boolean = true): List<String> {
        server.requests.clear()
        assertEquals(expectSuccess, sync.sync(account).isSuccess)
        return server.requests.toList()
    }

    private suspend fun start(vararg files: String) {
        server.addList("home")
        files.forEach { server.put("home", it) }
        requestsOf()
    }

    @Test
    fun `the first time everything comes`() = runTest {
        server.addList("home")
        server.put("home", "a")
        server.put("home", "b")

        assertEquals(listOf("home", "lists", "refs home", "tasks home 2"), requestsOf())
        assertEquals(listOf("a", "b"), titles())
        assertEquals(listOf("home"), repository.observeLists(account).first().map { it.name })
    }

    @Test
    fun `with nothing new it is one request`() = runTest {
        start("a")

        assertEquals(listOf("lists"), requestsOf())
    }

    @Test
    fun `only what changed is asked for`() = runTest {
        start("a", "b", "c")
        server.addList("other")
        requestsOf()
        server.put("home", "b", taskFile("b", "b changed"))
        server.put("home", "d")
        server.delete("home", "c")

        assertEquals(listOf("lists", "changes home", "tasks home 3"), requestsOf())
        assertEquals(listOf("a", "b changed", "d"), titles())
    }

    @Test
    fun `a task that changes keeps its id`() = runTest {
        start("a")
        val id = repository.observeTasks(account).first().single().id

        server.put("home", "a", taskFile("a", "a changed"))
        requestsOf()

        assertEquals(id, repository.observeTasks(account).first().single().id)
    }

    @Test
    fun `a task deleted and put back is still here`() = runTest {
        start("a", "b")
        server.delete("home", "a")
        server.put("home", "a", taskFile("a", "a is back"))

        requestsOf()

        assertEquals(listOf("a is back", "b"), titles())
    }

    @Test
    fun `a task that came and went and came back meanwhile is brought`() = runTest {
        start("a")
        server.put("home", "new")
        server.delete("home", "new")
        server.put("home", "new")

        requestsOf()

        assertEquals(listOf("a", "new"), titles())
    }

    @Test
    fun `what the server has forgotten is found out within the week`() = runTest {
        start("a", "b")
        server.delete("home", "b")
        server.forgetChanges("home")
        now += 7 * DAY

        assertEquals(listOf("lists", "refs home"), requestsOf())
        assertEquals(listOf("a"), titles())
    }

    @Test
    fun `a list nobody touches is not checked whole`() = runTest {
        start("a")
        now += 100 * DAY

        assertEquals(listOf("lists"), requestsOf())
    }

    @Test
    fun `a server restored from a copy is compared whole`() = runTest {
        start("a", "b", "c")
        server.delete("home", "c")
        server.restore("home", number = 2)

        assertEquals(listOf("lists", "changes home", "refs home"), requestsOf())
        assertEquals(listOf("a", "b"), titles())
        assertEquals(listOf("lists"), requestsOf())
    }

    @Test
    fun `a token the server refuses is not a failure`() = runTest {
        start("a")
        dao.lists.value = dao.lists.value.map { it.copy(token = "nonsense") }
        server.put("home", "b")

        assertEquals(listOf("lists", "changes home", "refs home", "tasks home 1"), requestsOf())
        assertEquals(listOf("a", "b"), titles())
    }

    @Test
    fun `changes that do not fit in an answer come in the next ones`() = runTest {
        start("a")
        listOf("b", "c", "d").forEach { server.put("home", it) }
        server.changesAtOnce = 2

        assertEquals(listOf("lists", "changes home", "tasks home 2", "changes home", "tasks home 1"), requestsOf())
        assertEquals(listOf("a", "b", "c", "d"), titles())
    }

    @Test
    fun `a sync that is cut halfway goes on the next time`() = runTest {
        start("a")
        server.put("home", "b")
        server.before = { if (it.startsWith("tasks")) throw HttpException(503, "busy") }
        requestsOf(expectSuccess = false)
        assertEquals(listOf("a"), titles())

        server.before = {}
        requestsOf()

        assertEquals(listOf("a", "b"), titles())
    }

    @Test
    fun `what changes while everything is being brought is not lost`() = runTest {
        server.addList("home")
        server.put("home", "a")
        server.before = {
            if (it == "refs home") {
                server.before = {}
                server.put("home", "a", taskFile("a", "newer"))
                server.put("home", "b")
            }
        }
        requestsOf()
        requestsOf()

        assertEquals(listOf("b", "newer"), titles())
        assertEquals(listOf("lists"), requestsOf())
    }

    @Test
    fun `a list that fails does not stop the others`() = runTest {
        server.addList("bad")
        server.addList("good")
        server.put("bad", "a")
        server.put("good", "b")
        server.before = { if (it == "refs bad") throw HttpException(500, "broken") }

        requestsOf(expectSuccess = false)

        assertEquals(listOf("b"), titles())
    }

    @Test
    fun `events of the same calendar are not tasks nor asked for again`() = runTest {
        start("a")
        server.put("home", "event", "BEGIN:VCALENDAR\nBEGIN:VEVENT\nUID:e\nEND:VEVENT\nEND:VCALENDAR")

        requestsOf()

        assertEquals(listOf("a"), titles())
        assertEquals(1, dao.tasks.value.size)
        assertEquals(listOf("lists"), requestsOf())
    }

    @Test
    fun `a file that cannot be read is not shown nor asked for until it changes`() = runTest {
        start("a")
        server.put("home", "broken", "BEGIN:VCALENDAR\nBEGIN:VTODO")
        requestsOf()
        assertEquals(listOf("a"), titles())

        now += 7 * DAY
        server.put("home", "b")
        assertEquals(listOf("lists", "refs home", "tasks home 1"), requestsOf())

        server.put("home", "broken", taskFile("broken", "mended"))
        requestsOf()
        assertEquals(listOf("a", "b", "mended"), titles())
    }

    @Test
    fun `a list that is not shared any more goes with its tasks`() = runTest {
        start("a")
        server.addList("shared", canWrite = false, ownerName = "Luis")
        server.put("shared", "b")
        requestsOf()
        val shared = repository.observeLists(account).first().single { it.isShared }
        assertEquals("Luis", shared.ownerName)
        assertFalse(shared.canWrite)

        server.removeList("shared")
        requestsOf()

        assertEquals(listOf("a"), titles())
        assertEquals(1, dao.lists.value.size)
    }

    @Test
    fun `many tasks are asked for in parts`() = runTest {
        server.addList("home")
        repeat(230) { server.put("home", "t$it") }

        assertEquals(
            listOf("home", "lists", "refs home", "tasks home 100", "tasks home 100", "tasks home 30"), requestsOf()
        )
        assertEquals(230, titles().size)
    }

    @Test
    fun `calendars that have moved are looked for again`() = runTest {
        start("a")
        server.removeList("home")
        server.home = "/dav/calendars/ana2/"
        server.addList("home")
        server.put("home", "b")

        assertEquals(listOf("lists", "home", "lists", "refs home", "tasks home 1"), requestsOf())
        assertEquals(listOf("b"), titles())
    }

    @Test
    fun `without a connection it fails and what there was stays`() = runTest {
        start("a")
        server.before = { throw RuntimeException("offline") }

        requestsOf(expectSuccess = false)

        assertEquals(listOf("a"), titles())
    }

    @Test
    fun `signing out leaves nothing`() = runTest {
        start("a")

        sync.forget()

        assertNothingIsLeft()
    }

    private fun assertNothingIsLeft(why: String? = null) {
        assertEquals(emptyList(), dao.tasks.value, why)
        assertEquals(emptyList(), dao.lists.value, why)
        assertEquals(emptyMap(), dao.accounts, why)
    }

    /** Whoever asked for it is not there to go on: it ends as when it is cancelled. */
    private suspend fun signOutDuring(request: String, action: suspend () -> Unit) = coroutineScope {
        server.requests.clear()
        server.before = { if (it == request) { server.before = {}; sync.forget() } }
        launch { action() }.join()
        assertContains(server.requests, request)
    }

    @Test
    fun `what was on its way when signing out is not saved`() = runTest {
        server.addList("home")
        server.addList("lab")
        server.put("home", "a")
        for (request in listOf("home", "lists", "refs home", "tasks home 1", "refs lab")) {
            signOutDuring(request) { sync.sync(account) }

            assertNothingIsLeft(request)
        }

        // The next one to sign in has nobody in the way.
        requestsOf()
        assertEquals(listOf("a"), titles())
    }

    @Test
    fun `nothing more is asked for once the session is over`() = runTest {
        server.addList("home")
        server.addList("lab")

        signOutDuring("refs home") { sync.sync(account) }

        assertEquals(listOf("home", "lists", "refs home"), server.requests)
    }

    @Test
    fun `a list that is created while signing out is not brought`() = runTest {
        var hasGoneOn = false

        for (request in listOf("home", "create Garden")) {
            signOutDuring(request) {
                lists.createList(account, NewTaskList("1", "Garden", "#1D4E4A"))
                hasGoneOn = true
            }

            assertNothingIsLeft(request)
        }

        assertFalse(hasGoneOn, "it would bring every list for somebody who is not here any more")
    }

    @Test
    fun `a new list is created where the calendars are`() = runTest {
        assertTrue(lists.createList(account, NewTaskList("1", "Garden", "#1D4E4A")).isSuccess)
        assertEquals(listOf("home", "create Garden"), server.requests)

        requestsOf()

        assertEquals(listOf("Garden"), repository.observeLists(account).first().map { it.name })
    }

    @Test
    fun `a new list whose answer is lost is not created twice`() = runTest {
        server.afterwards = { server.afterwards = {}; throw RuntimeException("offline") }
        val list = NewTaskList("1", "Garden", "#1D4E4A")
        assertTrue(lists.createList(account, list).isFailure)

        assertTrue(lists.createList(account, list.copy(name = "Orchard")).isSuccess)

        requestsOf()
        assertEquals(listOf("Orchard"), repository.observeLists(account).first().map { it.name })
    }

    @Test
    fun `another list is another one`() = runTest {
        server.addList("x")
        lists.createList(account, NewTaskList("1", "Garden", "#1D4E4A")).getOrThrow()
        lists.createList(account, NewTaskList("2", "Orchard", "#1D4E4A")).getOrThrow()

        requestsOf()

        assertEquals(listOf("x", "Garden", "Orchard"), repository.observeLists(account).first().map { it.name })
    }

    @Test
    fun `a server that never ends telling its changes is compared whole`() = runTest {
        start("a")
        server.put("home", "b")
        server.isStuck = true
        var asked = 0
        // Not an exception: it would be one more list that fails.
        server.before = { if (++asked > 20) throw AssertionError("It goes on for ever") }

        assertEquals(listOf("lists", "changes home", "refs home", "tasks home 1"), requestsOf())

        assertEquals(listOf("a", "b"), titles())
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1_000L
    }
}
