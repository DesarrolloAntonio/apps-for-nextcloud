package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.dao.TasksDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTask
import com.desarrollodroide.nextcloudapps.network.api.tasks.TaskListTokenRefusedException
import com.desarrollodroide.nextcloudapps.network.api.tasks.TasksApi
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration.Companion.days

/**
 * Brings once what changed on the server.
 *
 * Each list has a token that changes with anything in it. With the one from the last time there is nothing to ask for;
 * with another one, the server tells what has changed since.
 */
internal class TasksDownload(
    private val tasksApi: TasksApi,
    private val tasksDao: TasksDao,
    private val session: SignOutGuard.Session,
    private val now: () -> Long
) {
    private val logger = Logger.withTag("TasksDownload")

    /** The paths where the server has been seen to have nothing. */
    private val empty = mutableSetOf<String>()

    /**
     * @param tokens the one of each list, by its path.
     * @return the first failure, if there was one.
     */
    suspend fun bringLists(accountId: String, tokens: Map<String, String?>): Exception? {
        var failure: Exception? = null
        for (list in tasksDao.getLists(accountId)) {
            session.ensureOpen()
            val token = tokens[list.path]
            if (token != null && token == list.token) continue
            // One list that fails does not leave the rest without their tasks.
            try {
                syncList(list, token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.e(e) { "Could not bring the list ${list.id}" }
                failure = failure ?: e
            }
        }
        return failure
    }

    /**
     * Looks for the ones that were not where they had to be, except where it has already been seen that there is
     * nothing. A list that has not changed is not brought, and what is decided about a missing task cannot be undone:
     * before that, it has to be sure that it is not there.
     *
     * @return the ones that were there after all.
     */
    suspend fun lookAgain(accountId: String): Set<Long> {
        val lists = tasksDao.getLists(accountId).associateBy { it.id }
        val missing = tasksDao.getTasksIn(accountId, listOf(TaskSyncStatus.MISSING))
            .filter { it.path != null && it.path !in empty }
        for ((listId, tasks) in missing.groupBy { it.serverListId }) {
            bring(lists[listId] ?: continue, tasks.mapNotNull { it.path })
        }
        return missing.filter { it.path !in empty }.map { it.id }.toSet()
    }

    private suspend fun syncList(list: TaskListEntity, serverToken: String?) {
        val token = list.token
        if (token == null || now() - list.fullCheckAt > FULL_CHECK_EVERY.inWholeMilliseconds) {
            checkWhole(list, serverToken)
            return
        }
        try {
            bringChanges(list, token, serverToken)
        } catch (_: TaskListTokenRefusedException) {
            checkWhole(list, serverToken)
        }
    }

    private suspend fun bringChanges(list: TaskListEntity, since: String, serverToken: String?) {
        var token = since
        do {
            val changes = tasksApi.getChanges(list.path, token)
            if (changes.token.isOlderThan(token)) {
                // The server was restored from a copy, or the list was made again: it has nothing to tell since then.
                checkWhole(list, serverToken)
                return
            }
            val local = tasksDao.getVersions(list.id).associateBy { it.path }
            val changed = changes.changed.filter { local[it.path]?.etag != it.etag }.map { it.path }
            // The ones that are told as gone are asked for as well: one that was deleted and put back is told so too.
            bring(list, changed + changes.gone)
            session.save { tasksDao.saveToken(list.id, changes.token) }
            if (!changes.complete && changes.token == token) {
                // It says that there is more and gives nothing to ask for it with.
                checkWhole(list, serverToken)
                return
            }
            token = changes.token
        } while (!changes.complete)
    }

    /**
     * Compares every task with the server. Once a week too, because it forgets the old changes without telling: it
     * would answer only the ones it remembers, and what was deleted before would stay here.
     */
    private suspend fun checkWhole(list: TaskListEntity, serverToken: String?) {
        val at = now()
        val remote = tasksApi.getAllRefs(list.path)
        val local = tasksDao.getVersions(list.id).associateBy { it.path }
        bring(list, remote.filter { local[it.path]?.etag != it.etag }.map { it.path })
        val paths = remote.map { it.path }.toSet()
        saveDownloaded(list, emptyList(), gone = local.keys.filter { it !in paths })
        // The one from before asking: whatever changed meanwhile is told next time.
        session.save { tasksDao.saveFullCheck(list.id, serverToken, at) }
    }

    /** Asks for [paths] and saves them. The ones that do not come do not exist. */
    private suspend fun bring(list: TaskListEntity, paths: List<String>) {
        for (batch in paths.distinct().chunked(BATCH)) {
            val tasks = tasksApi.getTasks(list.path, batch)
            val here = tasks.map { it.path }.toSet()
            saveDownloaded(list, tasks, gone = batch.filter { it !in here })
        }
    }

    private suspend fun saveDownloaded(list: TaskListEntity, tasks: List<RemoteTask>, gone: List<String>) {
        empty += gone
        session.save { tasksDao.saveDownloaded(list, tasks, gone) }
    }

    /** They look like `http://sabre.io/ns/sync/12`. One that does not is not compared. */
    private fun String.isOlderThan(other: String): Boolean {
        val mine = substringAfterLast('/').toLongOrNull() ?: return false
        val theirs = other.substringAfterLast('/').toLongOrNull() ?: return false
        return mine < theirs
    }

    private companion object {
        const val BATCH = 100

        /** The least a server may be told to remember its changes is seven days. */
        val FULL_CHECK_EVERY = 6.days
    }
}
