package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.dao.TasksDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TasksAccountEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.sync.TasksSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTaskList
import com.desarrollodroide.nextcloudapps.network.api.tasks.TasksApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Uploads what was changed here and brings what changed on the server, in that order. One request after another, and as
 * few as possible: a small server takes a second for each one and chokes if they come together.
 *
 * See [TasksUploader] and [TasksDownload].
 *
 * @param signOutGuard the one of the whole module.
 */
@OptIn(ExperimentalTime::class)
class TasksSyncManager(
    private val tasksApi: TasksApi,
    private val tasksDao: TasksDao,
    private val signOutGuard: SignOutGuard,
    private val deviceZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : TasksSyncManagerContract {
    private val logger = Logger.withTag("TasksSyncManager")
    private val mutex = Mutex()
    private val uploader = TasksUploader(tasksApi, tasksDao, now, deviceZone)

    private val _notices = MutableStateFlow<List<UiText>>(emptyList())
    override val notices: StateFlow<List<UiText>> = _notices.asStateFlow()

    override fun noticesShown(shown: List<UiText>) = _notices.update { it - shown.toSet() }

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        tasksDao.observeCount(tasksAccountId(account), TaskSyncStatus.entries - TaskSyncStatus.SYNCED)

    override fun observeUploadCount(account: NextcloudAccount): Flow<Int> =
        tasksDao.observeCount(tasksAccountId(account), UPLOADED_ALONE)

    /** Together with the tables: a notice has the title of a task in it, and whoever signs in next would read it. */
    override suspend fun forget() = signOutGuard.clear {
        _notices.value = emptyList()
        tasksDao.clear()
    }

    override suspend fun sync(account: NextcloudAccount): Result<Unit> =
        sync(tasksAccountId(account), signOutGuard.begin())

    private suspend fun sync(accountId: String, session: SignOutGuard.Session): Result<Unit> = mutex.withLock {
        try {
            // It may have been waiting for its turn meanwhile.
            session.ensureOpen()
            val remote = getLists(accountId, session)
            session.save { tasksDao.replaceLists(accountId, remote.map { it.toEntity(accountId) }) }
            val upload = upload(accountId, session)
            val download = TasksDownload(tasksApi, tasksDao, session, now)
            val failure = download.bringLists(accountId, remote.associate { it.path to it.token })
            if (failure == null) {
                val back = download.lookAgain(accountId)
                val found = tasksDao.findMissing(accountId) + back
                // A change may have been waiting for something that has just come.
                upload(accountId, session) { it.remoteIcs != null || it.id in found }
            }
            (failure ?: upload.failure)?.let { Result.failure(it) } ?: Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(e) { "Could not bring the lists" }
            Result.failure(e)
        }
    }

    private suspend fun upload(
        accountId: String,
        session: SignOutGuard.Session,
        which: (TaskEntity) -> Boolean = { true }
    ): TasksUpload = uploader.upload(accountId, which) { notice -> session.save { _notices.update { it + notice } } }

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> {
        val accountId = tasksAccountId(account)
        val session = signOutGuard.begin()
        var uploaded = 0
        try {
            val first = mutex.withLock { upload(accountId, session) }
            first.failure?.let { return Result.failure(it) }
            uploaded += first.uploaded
            // This may be the last chance in a long time: nobody else may be here to send what has just been deleted.
            val left = tasksDao.getTasksIn(accountId, listOf(TaskSyncStatus.PENDING_DELETE))
                .maxOfOrNull { it.heldUntil - now() }
            if (left != null && left in 1..TasksUploader.MAX_HOLD) {
                delay(left)
                val rest = mutex.withLock { upload(accountId, session) }
                rest.failure?.let { return Result.failure(it) }
                uploaded += rest.uploaded
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }
        // Whether what is not there was moved or deleted is only known by looking at everything.
        if (tasksDao.getTasksIn(accountId, listOf(TaskSyncStatus.MISSING)).isEmpty()) return Result.success(uploaded)
        return sync(accountId, session).map { uploaded }
    }

    private suspend fun getLists(accountId: String, session: SignOutGuard.Session): List<RemoteTaskList> {
        val known = tasksDao.getHome(accountId)
        if (known != null) {
            try {
                return tasksApi.getLists(known)
            } catch (e: HttpException) {
                // The calendars are not where they were: they are looked for again.
                if (e.statusCode != NOT_FOUND) throw e
            }
        }
        val home = tasksApi.findHome()
        return tasksApi.getLists(home)
            .also { session.save { tasksDao.saveAccount(TasksAccountEntity(accountId, home)) } }
    }

    private companion object {
        val UPLOADED_ALONE = listOf(TaskSyncStatus.PENDING, TaskSyncStatus.PENDING_DELETE, TaskSyncStatus.MISSING)

        const val NOT_FOUND = 404
    }
}

internal fun tasksAccountId(account: NextcloudAccount): String = "${account.username}@${account.serverUrl}"
