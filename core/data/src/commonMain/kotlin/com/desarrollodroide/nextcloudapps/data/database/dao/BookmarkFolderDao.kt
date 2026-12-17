package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.hasTheSameEditAs
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkFolderDao {

    /**
     * Folders visible in the UI: everything except those soft-deleted offline (PENDING_DELETE),
     * which must vanish from the tree at once while the row survives until the server confirms.
     */
    @Query(
        "SELECT * FROM bookmark_folders WHERE accountId = :accountId AND syncStatus != 'PENDING_DELETE' " +
            "ORDER BY title ASC"
    )
    fun observeVisibleFolders(accountId: String): Flow<List<BookmarkFolderEntity>>

    @Query("SELECT * FROM bookmark_folders WHERE accountId = :accountId ORDER BY title ASC")
    suspend fun getFolders(accountId: String): List<BookmarkFolderEntity>

    /**
     * Ids of the SYNCED folders of an account: the only ones that can be pruned.
     *
     * A folder with a pending local mutation (created, renamed or deleted offline) is never a
     * candidate: pruning it would destroy work that has not reached the server yet.
     */
    @Query("SELECT id FROM bookmark_folders WHERE accountId = :accountId AND syncStatus = 'SYNCED'")
    suspend fun getSyncedFolderIds(accountId: String): List<Int>

    /** Deletes the given folders of an account (pruning what no longer exists on the server). */
    @Query("DELETE FROM bookmark_folders WHERE accountId = :accountId AND id IN (:ids)")
    suspend fun deleteFoldersByIds(accountId: String, ids: List<Int>)

    @Query("SELECT * FROM bookmark_folders WHERE id = :folderId AND accountId = :accountId")
    suspend fun getFolderById(folderId: Int, accountId: String): BookmarkFolderEntity?

    @Upsert
    suspend fun upsertFolders(folders: List<BookmarkFolderEntity>)

    @Upsert
    suspend fun upsertFolder(folder: BookmarkFolderEntity)

    @Query("DELETE FROM bookmark_folders WHERE id = :folderId AND accountId = :accountId")
    suspend fun deleteFolder(folderId: Int, accountId: String)

    @Query("DELETE FROM bookmark_folders")
    suspend fun deleteAll()

    // ── Offline-first sync ──

    /** All folders with a pending mutation queued for the sync drain. */
    @Query(
        "SELECT * FROM bookmark_folders WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
    )
    suspend fun getPendingFolders(accountId: String): List<BookmarkFolderEntity>

    @Query(
        "SELECT COUNT(*) FROM bookmark_folders WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
    )
    fun observePendingSyncCount(accountId: String): Flow<Int>

    /**
     * Reconcile a folder created offline: drop the temporary-id row and insert the real one.
     * A plain upsert can't do this — the PK differs, so the temp row would linger.
     */
    @Transaction
    suspend fun replacePendingFolder(sent: BookmarkFolderEntity, server: BookmarkFolderEntity) {
        val row = getFolderById(sent.id, sent.accountId)
        deleteFolder(sent.id, sent.accountId)
        upsertFolder(
            when {
                // Deleted while it was going up.
                row == null -> server.copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE)
                row.hasTheSameEditAs(sent) -> server
                else -> server.copy(
                    title = row.title,
                    parentFolder = row.parentFolder,
                    syncStatus = BookmarksSyncStatus.PENDING_UPDATE
                )
            }
        )
    }

    /** The server has [sent]. What has been changed since then is still waiting to go up. */
    @Transaction
    suspend fun markUploaded(sent: BookmarkFolderEntity) {
        if (getFolderById(sent.id, sent.accountId)?.hasTheSameEditAs(sent) == true) {
            markFolderAsSynced(sent.id, sent.accountId)
        }
    }

    /** The server does not take [sent]: the row goes back to what the [server] has. See [BookmarkDao.undoRefused]. */
    @Transaction
    suspend fun undoRefused(sent: BookmarkFolderEntity, server: BookmarkFolderEntity) {
        if (getFolderById(sent.id, sent.accountId)?.hasTheSameEditAs(sent) == true) upsertFolder(server)
    }

    /** To be used through [markUploaded], which checks that there is nothing newer. */
    @Query("UPDATE bookmark_folders SET syncStatus = 'SYNCED' WHERE id = :folderId AND accountId = :accountId")
    suspend fun markFolderAsSynced(folderId: Int, accountId: String)
}
