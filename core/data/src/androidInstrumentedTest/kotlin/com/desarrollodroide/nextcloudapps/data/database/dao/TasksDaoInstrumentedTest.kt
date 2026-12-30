package com.desarrollodroide.nextcloudapps.data.database.dao

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.data.database.TasksDatabase
import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.sync.edited
import com.desarrollodroide.nextcloudapps.data.sync.settled
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What the tests of the upload queue take for granted of the database, because they run on one that is not real: the
 * queries, that a change is made whole or not at all, and that no two rows are in the same place of the server.
 */
@RunWith(AndroidJUnit4::class)
class TasksDaoInstrumentedTest {

    private lateinit var database: TasksDatabase
    private lateinit var dao: TasksDao
    private lateinit var home: TaskListEntity
    private lateinit var lab: TaskListEntity

    @Before
    fun setup() = runTest {
        database = Room.inMemoryDatabaseBuilder<TasksDatabase>(ApplicationProvider.getApplicationContext<Context>())
            .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
        dao = database.tasksDao()
        dao.replaceLists(ACCOUNT, listOf(list("home"), list("lab")))
        val lists = dao.getLists(ACCOUNT).associateBy { it.name }
        home = lists.getValue("home")
        lab = lists.getValue("lab")
    }

    @After
    fun tearDown() = database.close()

    private fun list(name: String) = TaskListEntity(accountId = ACCOUNT, path = "/$name/", name = name)

    private fun file(uid: String, title: String = uid) =
        "BEGIN:VCALENDAR\r\nBEGIN:VTODO\r\nUID:$uid\r\nSUMMARY:$title\r\nEND:VTODO\r\nEND:VCALENDAR\r\n"

    private fun remote(list: TaskListEntity, uid: String, title: String = uid, etag: String = "\"$title\"") =
        RemoteTask("${list.path}$uid.ics", etag, file(uid, title))

    private suspend fun tasks() = dao.observeTasks(ACCOUNT).first()
    private suspend fun task(uid: String) = tasks().single { it.uid == uid }
    private suspend fun rename(uid: String, title: String) =
        dao.change(task(uid).id) { it.copy(title = title).edited() }

    @Test
    fun aDownload_doesNotWriteOverWhatIsWaiting() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a"), remote(home, "b")), emptyList())
        rename("a", "mine")

        dao.saveDownloaded(home, listOf(remote(home, "a", "theirs"), remote(home, "b", "b2")), emptyList())

        assertEquals(listOf("b2", "mine"), tasks().map { it.title }.sorted())
        assertEquals(file("a", "theirs"), task("a").remoteIcs)
        // The version that waits is known already: it is not asked for again.
        assertEquals(setOf("\"theirs\"", "\"b2\""), dao.getVersions(home.id).map { it.etag }.toSet())
    }

    @Test
    fun aCopy_isMadeTogetherWithTheChangeOrNotAtAll() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a")), emptyList())
        val id = task("a").id
        fun copy(task: TaskEntity) = task.copy(id = 0, listId = lab.id, path = null, uid = "copy")

        runCatching { dao.insertCopyAndChange(id, ::copy) { throw IllegalStateException("closed") } }
        assertEquals(listOf("a"), tasks().map { it.uid })

        dao.insertCopyAndChange(id, ::copy) { it.copy(title = "changed") }
        assertEquals(listOf("a" to "changed", "copy" to "a"), tasks().map { it.uid to it.title }.sortedBy { it.first })
    }

    @Test
    fun aNewTask_isAddedTogetherWithWhatItChangesOrNotAtAll() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a")), emptyList())
        val new = TaskEntity(accountId = ACCOUNT, listId = home.id, path = null, uid = "new", title = "new")

        runCatching { dao.insertAndChange(new) { throw IllegalStateException("closed") } }
        assertEquals(listOf("a"), tasks().map { it.uid })

        dao.insertAndChange(new) { all -> all.filter { it.uid == "a" }.map { it.copy(title = "changed") } }
        assertEquals(listOf("changed", "new"), tasks().map { it.title }.sorted())
    }

    @Test
    fun whatIsGone_goesUnlessSomethingIsWaiting() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a"), remote(home, "b")), emptyList())
        rename("a", "mine")

        dao.saveDownloaded(home, emptyList(), gone = listOf("/home/a.ics", "/home/b.ics", "/home/other.ics"))
        assertEquals(TaskSyncStatus.MISSING, task("a").syncStatus)
        dao.findMissing(ACCOUNT)

        assertEquals(listOf(TaskSyncStatus.GONE), tasks().map { it.syncStatus })
    }

    @Test
    fun aTaskMovedByAnotherDevice_isTheSameRow() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a")), emptyList())
        rename("a", "mine")
        val id = task("a").id
        dao.saveDownloaded(home, emptyList(), gone = listOf("/home/a.ics"))
        dao.saveDownloaded(lab, listOf(remote(lab, "a")), emptyList())

        assertEquals(setOf(id), dao.findMissing(ACCOUNT))

        val task = tasks().single()
        assertEquals(id, task.id)
        assertEquals("/lab/a.ics" to lab.id, task.path to task.listId)
        assertEquals("mine", task.title)
    }

    @Test
    fun twoRowsThatEndUpInTheSamePlace_becomeOne() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a")), emptyList())
        dao.saveDownloaded(lab, listOf(remote(lab, "a")), emptyList())
        val old = tasks().single { it.listId == home.id }

        dao.change(old.id) { it.copy(path = "/lab/a.ics", serverListId = lab.id, listId = lab.id) }

        assertEquals("/lab/a.ics", tasks().single().path)
    }

    @Test
    fun aChangeThatFails_leavesEverythingAsItWas() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a"), remote(home, "b")), emptyList())

        val result = runCatching {
            dao.changeSeveral(home.id) { all -> all.map { it.copy(title = "x", path = "/home/a.ics") } }
        }

        assertTrue(result.isFailure)
        assertEquals(listOf("a", "b"), tasks().map { it.title }.sorted())
    }

    @Test
    fun severalNewTasks_mayHaveNoPlaceYet() = runTest {
        repeat(3) {
            dao.insertTask(TaskEntity(accountId = ACCOUNT, listId = home.id, path = null, uid = "n$it").settled())
        }

        assertEquals(3, dao.observeCount(ACCOUNT, listOf(TaskSyncStatus.PENDING)).first())
        assertEquals(3, dao.getMissing(ACCOUNT).size)
    }

    @Test
    fun oneBeingDeleted_isNotShownButCounts() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a")), emptyList())
        dao.change(task("a").id) { it.copy(syncStatus = TaskSyncStatus.PENDING_DELETE) }

        assertEquals(emptyList<TaskEntity>(), tasks())
        assertEquals(1, dao.observeCount(ACCOUNT, TaskSyncStatus.entries - TaskSyncStatus.SYNCED).first())
        assertNull(dao.getOther(ACCOUNT, "a", id = 0))
    }

    @Test
    fun ofTwoOthers_theOneThatIsSavedIsPreferred() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a")), emptyList())
        rename("a", "mine")
        dao.saveDownloaded(lab, listOf(remote(lab, "a")), emptyList())

        assertEquals("/lab/a.ics", dao.getOther(ACCOUNT, "a", id = 0)?.path)
    }

    @Test
    fun aListThatGoes_leavesOnlyWhatWasWrittenInIt() = runTest {
        dao.saveDownloaded(home, listOf(remote(home, "a"), remote(home, "b")), emptyList())
        rename("a", "mine")

        dao.replaceLists(ACCOUNT, listOf(list("lab")))

        assertEquals(TaskSyncStatus.LIST_GONE to "mine", tasks().single().let { it.syncStatus to it.title })
        assertEquals(listOf("lab"), dao.getLists(ACCOUNT).map { it.name })
    }

    @Test
    fun manyAtOnce_fitInItsQueries() = runTest {
        val many = List(1_500) { remote(home, "t$it") }
        dao.saveDownloaded(home, many, emptyList())
        dao.saveDownloaded(home, many.map { it.copy(etag = "2") }, emptyList())
        assertEquals(1_500, tasks().size)

        dao.saveDownloaded(home, emptyList(), gone = many.map { it.path })

        assertEquals(0, tasks().size)
    }

    private companion object {
        const val ACCOUNT = "ana@https://c"
    }
}
