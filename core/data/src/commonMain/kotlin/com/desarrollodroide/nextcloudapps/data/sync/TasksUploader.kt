package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.dao.TasksDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.created
import com.desarrollodroide.nextcloudapps.data.database.mappers.edits
import com.desarrollodroide.nextcloudapps.data.tasks.IcsDate
import com.desarrollodroide.nextcloudapps.data.tasks.IcsFormatException
import com.desarrollodroide.nextcloudapps.data.tasks.Moment
import com.desarrollodroide.nextcloudapps.data.tasks.writeTaskFile
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTask
import com.desarrollodroide.nextcloudapps.network.api.tasks.TasksApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** @property failure the first one, of something that will be tried again. What waits for the user is not one. */
internal class TasksUpload(val uploaded: Int, val failure: Exception?)

/**
 * Sends the server what was changed here.
 *
 * Before each request it is written down what is sent and where. If the answer does not come, that is the only way to
 * know afterwards whether what is on the server is this change or somebody else's.
 */
@OptIn(ExperimentalTime::class)
internal class TasksUploader(
    private val tasksApi: TasksApi,
    private val tasksDao: TasksDao,
    private val now: () -> Long,
    private val deviceZone: () -> TimeZone
) {
    private val logger = Logger.withTag("TasksUploader")

    /**
     * @param which leaves out the ones that are not for now.
     * @param tell something the user should know, although there is nothing to answer.
     */
    suspend fun upload(
        accountId: String,
        which: (TaskEntity) -> Boolean,
        tell: suspend (UiText) -> Unit
    ): TasksUpload {
        val waiting = tasksDao.getTasksIn(accountId, WAITING).filter(which)
        if (waiting.isEmpty()) return TasksUpload(0, null)
        val lists = tasksDao.getLists(accountId)
        var uploaded = 0
        var failure: Exception? = null
        var unanswered = 0
        for (id in waiting.parentsFirst()) {
            try {
                if (upload(id, lists, tell)) uploaded++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.e(e) { "Could not upload the task $id" }
                failure = failure ?: e
                // The rest would not arrive either. Without an answer it may still be a thing of this one alone.
                if (e is HttpException && e.statusCode in SERVER_AWAY) break
                if (e !is HttpException && ++unanswered == MAX_UNANSWERED) break
            }
        }
        return TasksUpload(uploaded, failure)
    }

    /** A parent goes first: if it cannot be deleted, neither are the ones inside. */
    private fun List<TaskEntity>.parentsFirst(): List<Long> {
        val byUid = associateBy { it.listId to it.uid }
        fun depth(task: TaskEntity): Int = generateSequence(task) { below ->
            below.parentUid?.let { byUid[below.listId to it] }
        }.take(MAX_DEPTH).count()
        return sortedBy(::depth).map { it.id }
    }

    /** @return whether the server has everything of the task now. */
    private suspend fun upload(id: Long, lists: List<TaskListEntity>, tell: suspend (UiText) -> Unit): Boolean {
        var merges = 0
        repeat(MAX_STEPS) {
            val task = tasksDao.getTask(id) ?: return true
            if (task.syncStatus !in WAITING) return task.syncStatus == TaskSyncStatus.SYNCED
            when {
                // First of all, what became of the last request.
                task.sentPath != null -> uncancelled { findOut(task, lists, refusal = null) }
                task.syncStatus == TaskSyncStatus.PENDING_DELETE -> {
                    if (!task.isTimeToDelete()) return false
                    uncancelled { delete(task, lists)?.let { tell(it) } }
                }
                task.remoteIcs != null -> {
                    // Somebody is changing it all the time: better later.
                    if (++merges > MAX_MERGES) return false
                    tasksDao.change(id) { it.merged(moment()) }
                }
                else -> send(task, lists)
            }
        }
        return false
    }

    private fun moment() = Moment(IcsDate.of(Instant.fromEpochMilliseconds(now())), deviceZone())

    /** What has gone out is finished, although the screen that asked for it is closed. */
    private suspend fun uncancelled(block: suspend () -> Unit) = withContext(NonCancellable) { block() }

    private suspend fun send(task: TaskEntity, lists: List<TaskListEntity>) {
        val list = lists.firstOrNull { it.id == task.listId }
        val path = task.path
        val base = task.baseIcs
        when {
            list == null -> tasksDao.change(task.id) { it.copy(syncStatus = TaskSyncStatus.LIST_GONE) }
            path == null || base == null -> write(task) { ics ->
                request(task, lists, list.path + newFileName(), ics) { to -> tasksApi.saveTask(to, ics, etag = null) }
            }
            task.serverListId != task.listId -> {
                // With another name: in the new list there may be one like the one it had.
                request(task, lists, list.path + newFileName(), base) { to ->
                    tasksApi.moveTask(path, to)
                    // It is asked for: moving does not say which version it is now.
                    null
                }
            }
            else -> write(task) { ics ->
                request(task, lists, path, ics) { to -> tasksApi.saveTask(to, ics, task.etag) }
            }
        }
    }

    private suspend fun write(task: TaskEntity, send: suspend (ics: String) -> Unit) {
        val ics = try {
            writeTaskFile(task.baseIcs, task.edits, moment().at, task.created)
        } catch (e: IcsFormatException) {
            logger.e(e) { "The file of the task ${task.id} cannot be written" }
            tasksDao.change(task.id) { it.copy(syncStatus = TaskSyncStatus.REFUSED) }
            return
        }
        send(ics)
    }

    /**
     * Leaves [ics] in the path [to].
     *
     * @param request gives back the version there is now, or null if it is not known.
     */
    private suspend fun request(
        task: TaskEntity,
        lists: List<TaskListEntity>,
        to: String,
        ics: String,
        request: suspend (to: String) -> String?
    ) = uncancelled {
        val sent = tasksDao.change(task.id) { it.copy(sentIcs = ics, sentPath = to) } ?: return@uncancelled
        val refusal = try {
            val etag = request(to)
            if (etag != null) {
                tasksDao.change(task.id) { it.arrived(RemoteTask(to, etag, ics), lists.at(to)) }
                return@uncancelled
            }
            null
        } catch (e: HttpException) {
            if (e.mayComeBack()) throw e
            e
        }
        findOut(sent, lists, refusal)
    }

    /**
     * Looks at what the server has to know what became of the last request of [task]. A refusal does not say it: the
     * requests are repeated when their answer is lost, and then the second one runs into what the first one did.
     */
    private suspend fun findOut(task: TaskEntity, lists: List<TaskListEntity>, refusal: HttpException?) {
        val sentPath = task.sentPath ?: return
        val there = find(sentPath) ?: task.path?.takeIf { it != sentPath }?.let { find(it) }
        tasksDao.change(task.id) { row ->
            val unsent = row.copy(sentIcs = null, sentPath = null)
            val isDeleting = row.syncStatus == TaskSyncStatus.PENDING_DELETE
            when {
                there == null && task.path != null ->
                    if (isDeleting) null else unsent.copy(syncStatus = TaskSyncStatus.MISSING)
                there == null -> when {
                    isDeleting -> null
                    // The list may have it already in another file, or not be there any more: it is seen in the lists.
                    refusal?.statusCode in NOT_IN_THIS_LIST -> unsent.copy(syncStatus = TaskSyncStatus.MISSING)
                    refusal != null -> unsent.refused(refusal)
                    // Either it never got there, or somebody has already moved it from there.
                    else -> row.copy(syncStatus = TaskSyncStatus.MISSING)
                }
                there.path == sentPath && !(saysTheSame(there.ics, task.baseIcs) && task.path == sentPath) ->
                    row.arrived(there, lists.at(there.path))
                // It did not get to change anything.
                isDeleting || refusal == null || refusal.isAboutVersion && there.etag != task.etag ->
                    unsent.arrived(there, lists.at(there.path))
                else -> unsent.refused(refusal)
            }
        }
    }

    private suspend fun find(path: String): RemoteTask? = try {
        tasksApi.getTasks(path.substringBeforeLast('/') + "/", listOf(path)).firstOrNull()
    } catch (e: HttpException) {
        // The list itself is not there.
        if (e.statusCode == NOT_FOUND) null else throw e
    }

    /** Nextcloud answers that a task does not exist, and not that it is forbidden, when it can only be read. */
    private fun TaskEntity.refused(refusal: HttpException) = copy(
        syncStatus = if (refusal.statusCode in NOT_ALLOWED) TaskSyncStatus.NOT_ALLOWED else TaskSyncStatus.REFUSED
    )

    // ==================== Deleting ====================

    private suspend fun TaskEntity.isTimeToDelete(): Boolean {
        // Longer than it can be means that the clock was moved.
        if (heldUntil - now() in 1..MAX_HOLD) return false
        val parent = parentUid ?: return true
        return tasksDao.getTasksOfList(listId)
            .none { it.uid == parent && it.syncStatus == TaskSyncStatus.PENDING_DELETE }
    }

    /** @return what the user should know, if it could not be deleted. */
    private suspend fun delete(task: TaskEntity, lists: List<TaskListEntity>): UiText? {
        val path = task.path
        if (path == null) {
            tasksDao.change(task.id) { if (it.syncStatus == TaskSyncStatus.PENDING_DELETE) null else it }
            return null
        }
        val refusal = try {
            // With a newer version known, it is not the one the user wanted to delete.
            if (task.remoteIcs == null) tasksApi.deleteTask(path, task.etag)
            null
        } catch (e: HttpException) {
            if (e.mayComeBack()) throw e
            e
        }
        if (refusal != null || task.remoteIcs != null) {
            val there = find(path)
            if (there != null) {
                val isTheSame = task.remoteIcs == null && saysTheSame(there.ics, task.baseIcs)
                if (isTheSame && refusal?.isAboutVersion == true && there.etag != task.etag) {
                    tasksDao.change(task.id) { it.arrived(there, lists.at(path)) }
                    return null
                }
                keep(task, there, lists)
                val why = if (isTheSame) UiMessage.TASK_DELETE_REFUSED else UiMessage.TASK_CHANGED_NOT_DELETED
                return why.text(task.title)
            }
        }
        tasksDao.change(task.id) { if (it.syncStatus == TaskSyncStatus.PENDING_DELETE) null else it.toCreateAgain() }
        return null
    }

    /** It is not deleted, and neither are the ones inside it. */
    private suspend fun keep(task: TaskEntity, there: RemoteTask, lists: List<TaskListEntity>) {
        tasksDao.change(task.id) { it.keptWith(there, lists.at(there.path)) }
        tasksDao.changeSeveral(task.listId) { all ->
            all.inside(task).filter { it.syncStatus == TaskSyncStatus.PENDING_DELETE }.map { it.restored() }
        }
    }

    private fun List<TaskListEntity>.at(path: String): Long = first { path.startsWith(it.path) }.id

    private val HttpException.isAboutVersion: Boolean get() = statusCode == PRECONDITION_FAILED

    /** What is wrong now may be right later: the session, the server or that somebody has it locked. */
    private fun HttpException.mayComeBack() = statusCode in SERVER_AWAY || statusCode == LOCKED || statusCode >= 500

    @OptIn(ExperimentalUuidApi::class)
    private fun newFileName() = "${Uuid.random()}.ics"

    companion object {
        /** How long a deletion can be taken back: the seven seconds of the web, and a little more to be in time. */
        const val MAX_HOLD = 8_000L

        private val WAITING = listOf(TaskSyncStatus.PENDING, TaskSyncStatus.PENDING_DELETE)
        private const val MAX_STEPS = 10
        private const val MAX_MERGES = 2
        private const val MAX_DEPTH = 50
        private const val MAX_UNANSWERED = 2

        private const val NOT_FOUND = 404
        private const val PRECONDITION_FAILED = 412
        private const val LOCKED = 423
        private val SERVER_AWAY = setOf(401, 408, 429, 502, 503, 504)
        private val NOT_ALLOWED = setOf(403, 404)

        /** An old Nextcloud says with a 400 that the task is already in the list, and a newer one with a 409. */
        private val NOT_IN_THIS_LIST = setOf(400, 409)
    }
}

/** Every task inside [task], at any depth. */
internal fun List<TaskEntity>.inside(task: TaskEntity): List<TaskEntity> {
    val byParent = groupBy { it.parentUid }
    val found = linkedMapOf<Long, TaskEntity>()
    val left = ArrayDeque(listOf(task))
    while (left.isNotEmpty()) {
        for (child in byParent[left.removeFirst().uid].orEmpty()) {
            if (child.id != task.id && child.id !in found) {
                found[child.id] = child
                left += child
            }
        }
    }
    return found.values.toList()
}

/** One that was going to be deleted, and is not. */
internal fun TaskEntity.restored(): TaskEntity = copy(heldUntil = 0).settled()
