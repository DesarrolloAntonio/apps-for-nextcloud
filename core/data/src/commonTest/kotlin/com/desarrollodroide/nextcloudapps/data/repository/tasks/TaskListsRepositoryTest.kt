package com.desarrollodroide.nextcloudapps.data.repository.tasks

import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.TasksSyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.UserFacing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TaskListsRepositoryTest {

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
    private val server = FakeTasksServer()
    private val dao = FakeTasksDao()
    private val guard = SignOutGuard()
    private val sync = TasksSyncManager(server, dao, guard) { 1_800_000_000_000L }
    private val tasks = TasksRepositoryImpl(dao, { TimeZone.UTC }) { 1_800_000_000_000L }
    private val lists = TaskListsRepositoryImpl(server, server, dao, guard) { TimeZone.UTC }

    private suspend fun names() = tasks.observeLists(account).first().map { it.name }
    private suspend fun listId(name: String) = tasks.observeLists(account).first().single { it.name == name }.id
    private suspend fun uids() = tasks.observeTasks(account).first().map { it.uid }.sorted()
    private suspend fun id(uid: String) = tasks.observeTasks(account).first().single { it.uid == uid }.id
    private fun Result<*>.message() = ((exceptionOrNull() as? UserFacing)?.text as? UiText.Of)?.message

    private suspend fun start() {
        server.addList("home")
        server.addList("lab")
        listOf("a", "b").forEach { server.put("home", it) }
        server.put("lab", "x")
        assertTrue(sync.sync(account).isSuccess)
    }

    @Test
    fun `the name and the color change on both sides`() = runTest {
        start()

        lists.editList(listId("home"), "House", "#112233").getOrThrow()

        assertEquals(listOf("House", "lab"), names())
        assertEquals("House" to "#112233", server.infoOf("home").let { it.name to it.color })
    }

    @Test
    fun `two lists cannot have the same name`() = runTest {
        start()

        assertEquals(UiMessage.TASK_LIST_NAME_TAKEN, lists.editList(listId("home"), "LAB", "#112233").message())
        assertEquals(
            UiMessage.TASK_LIST_NAME_TAKEN, lists.createList(account, NewTaskList("1", "lab", "#112233")).message()
        )
        // Its own name is not taken.
        assertTrue(lists.editList(listId("home"), "Home", "#112233").isSuccess)
    }

    @Test
    fun `without a connection nothing changes here either`() = runTest {
        start()
        server.before = { throw RuntimeException("offline") }

        assertTrue(lists.editList(listId("home"), "House", "#112233").isFailure)
        assertTrue(lists.deleteList(listId("home")).isFailure)

        assertEquals(listOf("home", "lab"), names())
        assertEquals(listOf("a", "b", "x"), uids())
    }

    @Test
    fun `a list goes with its tasks but not with the ones that were taken out of it`() = runTest {
        start()
        tasks.changeTask(id("a"), TaskChange.Notes("written here")).getOrThrow()
        tasks.moveTask(id("b"), listId("lab")).getOrThrow()

        lists.deleteList(listId("home")).getOrThrow()
        assertEquals(listOf("lab"), names())
        assertEquals(listOf("b", "x"), uids())

        assertTrue(sync.sync(account).isSuccess)
        assertEquals(emptyList(), tasks.observeProblems(account).first())
        assertEquals(listOf("b", "x"), server.uids("lab"))
    }

    @Test
    fun `only the lists that change place are told`() = runTest {
        start()
        server.addList("shed")
        sync.sync(account)
        server.requests.clear()

        lists.orderLists(listOf("lab", "home", "shed").map { listId(it) }).getOrThrow()

        assertEquals(listOf("lab", "home", "shed"), names())
        assertEquals(listOf("order lab 0", "order home 1"), server.requests)
    }

    @Test
    fun `a list is shared and stops being so`() = runTest {
        start()
        val luis = ListSharee("principal:principals/users/luis", "Luis", ListSharee.Kind.PERSON)
        server.people += luis
        val home = listId("home")

        assertEquals(listOf(luis), lists.findPeople(account, "lu").getOrThrow())
        lists.share(home, luis).getOrThrow()
        lists.share(home, luis.copy(canWrite = true)).getOrThrow()
        assertEquals(listOf(luis.copy(canWrite = true)), lists.getSharees(home).getOrThrow())
        lists.stopSharing(home, luis).getOrThrow()
        assertEquals(emptyList(), lists.getSharees(home).getOrThrow())
    }

    @Test
    fun `what somebody shares is not shared again`() = runTest {
        server.addList("theirs", ownerName = "Luis")
        sync.sync(account)
        val ana = ListSharee("principal:principals/users/ana", "Ana", ListSharee.Kind.PERSON)

        assertEquals(UiMessage.TASK_READ_ONLY, lists.share(listId("theirs"), ana).message())
    }

    @Test
    fun `a task comes back with the ones it goes with`() = runTest {
        start()
        server.put("home", "parent")
        server.put("home", "child", taskFile("child", "child", "RELATED-TO:parent\r\n"))
        server.put("home", "grandchild", taskFile("grandchild", "grandchild", "RELATED-TO:child\r\n"))
        listOf("a", "parent", "child", "grandchild").forEach { server.trash("home", it) }

        val trash = lists.getTrash(account).getOrThrow()
        assertEquals(30, trash.keptDays)
        val child = trash.items.single { it.title == "child" }
        assertEquals("home", child.listName)
        assertEquals(TaskDate(LocalDate(2026, 12, 28).toEpochDays(), 12 * 60 + 26), child.deletedAt)

        lists.restore(account, listOf(child.id)).getOrThrow()

        assertEquals(setOf("b", "parent", "child", "grandchild"), server.files("home").keys)
        assertEquals(listOf("a"), lists.getTrash(account).getOrThrow().items.map { it.title })
        val restored = server.requests.filter { it.startsWith("restore") }.map { it.substringAfterLast('/') }
        assertEquals(listOf("parent.ics", "child.ics", "grandchild.ics"), restored)
    }

    @Test
    fun `a list comes back whole or goes for good`() = runTest {
        start()
        lists.deleteList(listId("home")).getOrThrow()
        lists.deleteList(listId("lab")).getOrThrow()
        val (home, lab) = lists.getTrash(account).getOrThrow().items.sortedBy { it.title }
        assertTrue(home.isList)

        lists.restore(account, listOf(home.id)).getOrThrow()
        lists.deleteForGood(listOf(lab.id)).getOrThrow()
        sync.sync(account)

        assertEquals(listOf("home"), names())
        assertEquals(listOf("a", "b"), uids())
        assertEquals(emptyList(), lists.getTrash(account).getOrThrow().items)
    }

    @Test
    fun `a day is seen in the calendar if there is one`() = runTest {
        val day = LocalDate(2027, 3, 1).toEpochDays()
        assertEquals("https://c/calendar/2027-03-01", lists.calendarAddress(day).getOrThrow())
        server.hasCalendar = false
        assertEquals(UiMessage.TASK_NO_CALENDAR, lists.calendarAddress(day).message())
    }
}
