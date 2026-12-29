package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TasksAccountEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.fieldsOf
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.sync.arrived
import com.desarrollodroide.nextcloudapps.data.sync.edited
import com.desarrollodroide.nextcloudapps.data.sync.hasWriting
import com.desarrollodroide.nextcloudapps.data.sync.settled
import com.desarrollodroide.nextcloudapps.data.sync.toCreateAgain
import com.desarrollodroide.nextcloudapps.data.sync.withWritingOf
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTask
import kotlinx.coroutines.flow.Flow

/** The version the device has of a task. */
data class TaskVersion(val id: Long, val path: String, val etag: String?)

@Dao
interface TasksDao {

    // ==================== What is shown ====================

    @Query("SELECT * FROM task_lists WHERE accountId = :accountId ORDER BY sortOrder, name COLLATE NOCASE, id")
    fun observeLists(accountId: String): Flow<List<TaskListEntity>>

    @Query("SELECT * FROM tasks WHERE accountId = :accountId AND readable = 1 AND syncStatus != 'PENDING_DELETE'")
    fun observeTasks(accountId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE accountId = :accountId AND syncStatus IN (:statuses) ORDER BY id")
    fun observeTasksIn(accountId: String, statuses: List<TaskSyncStatus>): Flow<List<TaskEntity>>

    @Query("SELECT COUNT(*) FROM tasks WHERE accountId = :accountId AND syncStatus IN (:statuses)")
    fun observeCount(accountId: String, statuses: List<TaskSyncStatus>): Flow<Int>

    // ==================== Changing ====================

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getTask(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE listId = :listId")
    suspend fun getTasksOfList(listId: Long): List<TaskEntity>

    @Query("SELECT * FROM task_lists WHERE id = :id")
    suspend fun getList(id: Long): TaskListEntity?

    /**
     * Changes the row as it is now, whatever it was when somebody read it.
     *
     * @param change gives back null to delete it.
     */
    @Transaction
    suspend fun change(id: Long, change: (TaskEntity) -> TaskEntity?): TaskEntity? {
        val task = getTask(id) ?: return null
        val changed = change(task)
        when {
            changed == null -> deleteTasks(listOf(id))
            changed == task -> Unit
            changed.path != null && changed.path != task.path -> return settleAt(changed.path, changed, task)
            else -> updateTask(changed)
        }
        return changed
    }

    /** The row of a task that gets to [path], where another row of it may already be: then only one is left. */
    @Transaction
    suspend fun settleAt(path: String, changed: TaskEntity, before: TaskEntity): TaskEntity {
        val other = getTasksAt(changed.accountId, listOf(path))
            .firstOrNull { it.path == path && it.id != changed.id }
        if (other == null || other.syncStatus == TaskSyncStatus.PENDING_DELETE) {
            if (other != null) deleteTasks(listOf(other.id))
            updateTask(changed)
            return changed
        }
        deleteTasks(listOf(changed.id))
        return other.withWritingOf(before).also { updateTask(it) }
    }

    /** The same with several of a list at once. [change] gives back only the ones that change. */
    @Transaction
    suspend fun changeSeveral(listId: Long, change: (List<TaskEntity>) -> List<TaskEntity>): List<TaskEntity> =
        changeSeveralIn(setOf(listId), change)

    @Transaction
    suspend fun changeSeveralIn(
        listIds: Set<Long>,
        change: (List<TaskEntity>) -> List<TaskEntity>
    ): List<TaskEntity> = change(listIds.flatMap { getTasksOfList(it) }).onEach { updateTask(it) }

    /** Adds what [copies] makes out of the tasks of a list, all at once. @return their ids, in the same order. */
    @Transaction
    suspend fun insertFrom(listId: Long, copies: (List<TaskEntity>) -> List<TaskEntity>): List<Long> =
        copies(getTasksOfList(listId)).map { insertTask(it) }

    /**
     * The user has deleted the list, and what was in it. The tasks that had been taken out of it, and the server did not
     * know yet, go on where they are.
     */
    @Transaction
    suspend fun forgetList(listId: Long) {
        deleteTasks(getTasksOfList(listId).map { it.id })
        for (task in getTasksTouching(listId)) change(task.id) { it.withoutList(listId) }
        deleteList(listId)
    }

    /**
     * Adds [task] and changes others of its list because of it, all at once. [change] is as in [changeSeveral], and it
     * is given the new one too.
     */
    @Transaction
    suspend fun insertAndChange(task: TaskEntity, change: (List<TaskEntity>) -> List<TaskEntity>): Long {
        val id = insertTask(task)
        changeSeveral(task.listId, change)
        return id
    }

    /**
     * Adds what [copy] makes of the task [id], and [change]s that one, all at once: with only one of the two, what is
     * written in it would be twice.
     */
    @Transaction
    suspend fun insertCopyAndChange(
        id: Long,
        copy: (TaskEntity) -> TaskEntity,
        change: (TaskEntity) -> TaskEntity?
    ) {
        val task = getTask(id) ?: return
        insertTask(copy(task))
        change(id, change)
    }

    // ==================== Uploading ====================

    @Query("SELECT * FROM tasks WHERE accountId = :accountId AND syncStatus IN (:statuses) ORDER BY id")
    suspend fun getTasksIn(accountId: String, statuses: List<TaskSyncStatus>): List<TaskEntity>

    // ==================== Downloading ====================

    @Query("SELECT home FROM tasks_accounts WHERE accountId = :accountId")
    suspend fun getHome(accountId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAccount(account: TasksAccountEntity)

    @Query("SELECT * FROM task_lists WHERE accountId = :accountId")
    suspend fun getLists(accountId: String): List<TaskListEntity>

    @Insert
    suspend fun insertList(list: TaskListEntity): Long

    @Update
    suspend fun updateList(list: TaskListEntity)

    @Query("DELETE FROM task_lists WHERE id = :listId")
    suspend fun deleteList(listId: Long)

    @Query("SELECT * FROM tasks WHERE listId = :listId OR serverListId = :listId")
    suspend fun getTasksTouching(listId: Long): List<TaskEntity>

    /**
     * Leaves the lists as the server has them. What the device knows about each one, and not the server, is kept, and
     * so is what was written in the tasks of a list that is not there any more.
     */
    @Transaction
    suspend fun replaceLists(accountId: String, remote: List<TaskListEntity>) {
        val local = getLists(accountId).associateBy { it.path }
        for (list in remote) {
            val known = local[list.path]
            if (known == null) insertList(list) else {
                val updated = list.copy(id = known.id, token = known.token, fullCheckAt = known.fullCheckAt)
                if (updated != known) updateList(updated)
            }
        }
        val paths = remote.map { it.path }.toSet()
        for (gone in local.values.filter { it.path !in paths }) {
            for (task in getTasksTouching(gone.id)) change(task.id) { it.withoutList(gone.id) }
            deleteList(gone.id)
        }
    }

    /** The last versions known of what the list has on the server, wherever the user wants it now. */
    @Query(
        "SELECT id, path, COALESCE(remoteEtag, etag) AS etag FROM tasks " +
            "WHERE serverListId = :listId AND path IS NOT NULL"
    )
    suspend fun getVersions(listId: Long): List<TaskVersion>

    @Query("SELECT * FROM tasks WHERE accountId = :accountId AND (path IN (:paths) OR sentPath IN (:paths))")
    suspend fun getTasksAt(accountId: String, paths: List<String>): List<TaskEntity>

    @Insert
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id IN (:ids)")
    suspend fun deleteTasks(ids: List<Long>)

    /**
     * Saves what the server has in [list]: [tasks], and nothing in the paths of [gone].
     *
     * A task with something to upload is not written over. The new version waits next to it, to be merged.
     */
    @Transaction
    suspend fun saveDownloaded(list: TaskListEntity, tasks: List<RemoteTask>, gone: List<String>) {
        for (batch in tasks.chunked(MAX_AT_ONCE)) {
            val known = getTasksAt(list.accountId, batch.map { it.path })
            for (task in batch) {
                val row = known.firstOrNull { it.path == task.path } ?: known.firstOrNull { it.sentPath == task.path }
                if (row != null) {
                    change(row.id) { it.arrived(task, list.id) }
                } else {
                    task.toEntity(list.accountId, list.id)?.let { insertTask(it) }
                }
            }
        }
        for (batch in gone.chunked(MAX_AT_ONCE)) {
            for (row in getTasksAt(list.accountId, batch).filter { it.path in batch }) {
                change(row.id) {
                    when (it.syncStatus) {
                        TaskSyncStatus.SYNCED, TaskSyncStatus.PENDING_DELETE -> null
                        TaskSyncStatus.GONE -> it
                        else -> it.copy(syncStatus = TaskSyncStatus.MISSING)
                    }
                }
            }
        }
    }

    /**
     * Once every list has come, what is not where it was has either moved to another list, and then what was written
     * goes on there, or been deleted, and then the user has to say. One that never got to the server goes again.
     *
     * @return the ones that have to be uploaded now.
     */
    @Transaction
    suspend fun findMissing(accountId: String): Set<Long> {
        val lists = getLists(accountId)
        val found = mutableSetOf<Long>()
        // The ones without a place are looked for too: it may be back, or somebody may have created it first.
        for (task in getMissing(accountId)) {
            val other = getOther(accountId, task.uid, task.id)
            val isMissing = task.syncStatus == TaskSyncStatus.MISSING || task.syncStatus == TaskSyncStatus.GONE
            if (other == null && !isMissing) continue
            when {
                other == null -> change(task.id) {
                    when {
                        // It was refused, and not because it is there already.
                        it.path == null && it.sentPath == null -> it.copy(syncStatus = TaskSyncStatus.REFUSED)
                        it.path == null -> it.copy(sentIcs = null, sentPath = null).settled()
                        // It may be where it was last sent, and that has not been looked at yet.
                        it.sentPath != null -> it.copy(syncStatus = TaskSyncStatus.PENDING)
                        it.hasWriting -> it.copy(syncStatus = TaskSyncStatus.GONE)
                        else -> null
                    }
                }
                other.syncStatus == TaskSyncStatus.SYNCED -> {
                    deleteTasks(listOf(other.id))
                    updateTask(task.movedTo(other, lists))
                }
                // It came to its new list before it was known to have left this one, and the user has gone on there.
                else -> {
                    deleteTasks(listOf(task.id))
                    updateTask(other.withWritingOf(task))
                }
            }
            found += task.id
        }
        return found
    }

    @Query(
        "SELECT * FROM tasks WHERE accountId = :accountId AND syncStatus NOT IN ('SYNCED', 'PENDING_DELETE') " +
            "AND (path IS NULL OR syncStatus IN ('MISSING', 'GONE')) ORDER BY id"
    )
    suspend fun getMissing(accountId: String): List<TaskEntity>

    /** The same task in another row, if there is one that is not being deleted. */
    @Query(
        "SELECT * FROM tasks WHERE accountId = :accountId AND uid = :uid AND id != :id AND path IS NOT NULL " +
            "AND syncStatus != 'PENDING_DELETE' ORDER BY syncStatus = 'SYNCED' DESC, id LIMIT 1"
    )
    suspend fun getOther(accountId: String, uid: String, id: Long): TaskEntity?

    @Query("UPDATE task_lists SET token = :token WHERE id = :listId")
    suspend fun saveToken(listId: Long, token: String?)

    @Query("UPDATE task_lists SET token = :token, fullCheckAt = :at WHERE id = :listId")
    suspend fun saveFullCheck(listId: Long, token: String?, at: Long)

    // ==================== Signing out ====================

    @Query("DELETE FROM tasks")
    suspend fun clearTasks()

    @Query("DELETE FROM task_lists")
    suspend fun clearLists()

    @Query("DELETE FROM tasks_accounts")
    suspend fun clearAccounts()

    @Transaction
    suspend fun clear() {
        clearTasks()
        clearLists()
        clearAccounts()
    }

    companion object {
        /** SQLite does not take any number of values in a query. */
        const val MAX_AT_ONCE = 400
    }
}

/** The row of a task when [goneListId], where it is or where it was going to be, is not there any more. */
private fun TaskEntity.withoutList(goneListId: Long): TaskEntity? = when {
    // It never got to go in: it stays where it was.
    serverListId != null && serverListId != goneListId ->
        copy(listId = serverListId, parentUid = baseIcs?.let(::fieldsOf)?.parentUid).edited()
    syncStatus == TaskSyncStatus.SYNCED || syncStatus == TaskSyncStatus.PENDING_DELETE -> null
    // The user had already taken it out of there.
    listId != goneListId -> toCreateAgain()
    path != null && !hasWriting -> null
    else -> toCreateAgain().copy(syncStatus = TaskSyncStatus.LIST_GONE)
}

/** The row of a task that somebody has taken to where [there] is. */
private fun TaskEntity.movedTo(there: TaskEntity, lists: List<TaskListEntity>): TaskEntity {
    // Where it was the last time anything was known of it.
    val from = serverListId ?: lists.firstOrNull { sentPath?.startsWith(it.path) == true }?.id
    return copy(
        path = there.path,
        serverListId = there.serverListId,
        // Unless it was taken to another one here too.
        listId = if (listId == from || lists.none { it.id == listId }) there.listId else listId,
        baseIcs = if (path == null) sentIcs ?: baseIcs else baseIcs,
        remoteIcs = there.baseIcs,
        remoteEtag = there.etag,
        sentIcs = null,
        sentPath = null,
        syncStatus = TaskSyncStatus.PENDING
    )
}
