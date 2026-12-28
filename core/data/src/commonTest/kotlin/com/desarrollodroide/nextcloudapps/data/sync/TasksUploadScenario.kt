package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.repository.tasks.FakeTasksDao
import com.desarrollodroide.nextcloudapps.data.repository.tasks.FakeTasksServer
import com.desarrollodroide.nextcloudapps.data.repository.tasks.TasksRepositoryImpl
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskSync
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A device and a server with two lists, and what the tests of the upload queue do with them. */
abstract class TasksUploadScenario {

    protected val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
    internal val server = FakeTasksServer()
    internal val dao = FakeTasksDao()
    protected var now = 1_800_000_000_000L
    private val guard = SignOutGuard()
    protected val sync = TasksSyncManager(server, dao, guard) { now }
    protected val repository = TasksRepositoryImpl(server, dao, guard, { TimeZone.UTC }) { now }

    protected suspend fun tasks(): List<Task> = repository.observeTasks(account).first()
    protected suspend fun titles() = tasks().map { it.title }.sorted()
    protected suspend fun problems() = repository.observeProblems(account).first()
    protected suspend fun task(title: String) = tasks().single { it.title == title }
    protected suspend fun listId(name: String) = repository.observeLists(account).first().single { it.name == name }.id
    protected fun titlesOnServer(list: String) =
        server.files(list).values.map { it.substringAfter("SUMMARY:").substringBefore("\r\n") }.sorted()

    protected suspend fun uploadCount() = sync.observeUploadCount(account).first()

    protected suspend fun change(title: String, change: TaskChange) =
        repository.changeTask(task(title).id, change).getOrThrow()

    protected suspend fun rename(title: String, to: String) = change(title, TaskChange.Title(to))

    /** Some time later, so that no two files are told apart by luck. */
    protected suspend fun requestsOf(expectSuccess: Boolean = true, action: suspend () -> Result<*>): List<String> {
        now += 60_000
        server.requests.clear()
        assertEquals(expectSuccess, action().isSuccess)
        return server.requests.toList()
    }

    protected suspend fun push(expectSuccess: Boolean = true) = requestsOf(expectSuccess) { sync.pushPending(account) }
    protected suspend fun syncAll(expectSuccess: Boolean = true) = requestsOf(expectSuccess) { sync.sync(account) }

    protected suspend fun start(vararg files: String) {
        server.addList("home")
        server.addList("lab")
        files.forEach { server.put("home", it) }
        syncAll()
    }

    /** The server does what it is told, but its answer does not come. */
    protected fun loseNextAnswer(verb: String) {
        server.afterwards = { if (it == verb) { server.afterwards = {}; throw RuntimeException("offline") } }
    }

    protected suspend fun assertAllSaved() {
        assertEquals(emptyList(), tasks().filter { it.sync != TaskSync.SAVED })
        assertEquals(emptyList(), problems())
        for (row in dao.tasks.value) {
            assertEquals(TaskSyncStatus.SYNCED, row.syncStatus)
            assertNull(row.sentPath ?: row.remoteIcs)
        }
        // What the device believes the server has is what it has.
        syncAll()
        assertEquals(listOf("lists"), syncAll())
        val here = dao.tasks.value.map { it.baseIcs }.toSet()
        assertEquals((server.files("home") + server.files("lab")).values.toSet(), here)
    }
}
