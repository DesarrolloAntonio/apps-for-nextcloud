package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkFolderDao {

    @Query("SELECT * FROM bookmark_folders WHERE accountId = :accountId ORDER BY title ASC")
    fun observeFolders(accountId: String): Flow<List<BookmarkFolderEntity>>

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
     * Ids de las carpetas SINCRONIZADAS de una cuenta: las únicas podables.
     *
     * DATA-8. Una carpeta con mutación local pendiente (creada, renombrada o borrada sin red)
     * nunca es candidata: podarla destruiría trabajo que aún no ha llegado al servidor.
     */
    @Query("SELECT id FROM bookmark_folders WHERE accountId = :accountId AND syncStatus = 'SYNCED'")
    suspend fun getSyncedFolderIds(accountId: String): List<Int>

    /** Borra las carpetas indicadas de una cuenta (poda de lo que ya no existe en el servidor). */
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

    @Query("DELETE FROM bookmark_folders WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM bookmark_folders")
    suspend fun deleteAll()

    // ── Offline-first sync (F3.2) ──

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
    suspend fun replacePendingFolder(tempId: Int, accountId: String, newFolder: BookmarkFolderEntity) {
        deleteFolder(tempId, accountId)
        upsertFolder(newFolder)
    }

    /** Mark a pushed folder SYNCED (blind push — folders carry no If-Match etag). */
    @Query("UPDATE bookmark_folders SET syncStatus = 'SYNCED' WHERE id = :folderId AND accountId = :accountId")
    suspend fun markFolderAsSynced(folderId: Int, accountId: String)
}
