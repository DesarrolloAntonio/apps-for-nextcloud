package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkTagDao {

    /**
     * Tags visible in the UI: everything except those soft-deleted offline (PENDING_DELETE), which
     * must vanish from the sidebar at once while the row survives until the server confirms.
     */
    @Query(
        "SELECT * FROM bookmark_tags WHERE accountId = :accountId AND syncStatus != 'PENDING_DELETE' " +
            "ORDER BY name ASC"
    )
    fun observeTags(accountId: String): Flow<List<BookmarkTagEntity>>

    @Query("SELECT * FROM bookmark_tags WHERE accountId = :accountId ORDER BY name ASC")
    suspend fun getTags(accountId: String): List<BookmarkTagEntity>

    @Query("SELECT * FROM bookmark_tags WHERE name = :name AND accountId = :accountId")
    suspend fun getTagByName(name: String, accountId: String): BookmarkTagEntity?

    @Upsert
    suspend fun upsertTags(tags: List<BookmarkTagEntity>)

    @Upsert
    suspend fun upsertTag(tag: BookmarkTagEntity)

    @Query("DELETE FROM bookmark_tags WHERE name = :name AND accountId = :accountId")
    suspend fun deleteTag(name: String, accountId: String)

    @Query("DELETE FROM bookmark_tags WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM bookmark_tags")
    suspend fun deleteAll()

    // ── Offline-first sync (F3.3) ──

    /** All tags with a pending mutation queued for the sync drain (rename or delete). */
    @Query(
        "SELECT * FROM bookmark_tags WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
    )
    suspend fun getPendingTags(accountId: String): List<BookmarkTagEntity>

    @Query(
        "SELECT COUNT(*) FROM bookmark_tags WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
    )
    fun observePendingSyncCount(accountId: String): Flow<Int>

    /** Soft-delete a tag offline: hidden from the sidebar, kept until the server confirms. */
    @Query("UPDATE bookmark_tags SET syncStatus = 'PENDING_DELETE' WHERE name = :name AND accountId = :accountId")
    suspend fun markTagPendingDelete(name: String, accountId: String)

    /** Mark a pushed tag SYNCED and clear the remembered original name. */
    @Query(
        "UPDATE bookmark_tags SET syncStatus = 'SYNCED', pendingOldName = NULL " +
            "WHERE name = :name AND accountId = :accountId"
    )
    suspend fun markTagAsSynced(name: String, accountId: String)

    /**
     * Reconcile an offline rename. `name` is the PK, so this can't be an in-place UPDATE: drop the
     * old-name row and insert the new-name one (which carries pendingOldName). Mirrors
     * [BookmarkFolderDao.replacePendingFolder]'s transactional swap.
     */
    @Transaction
    suspend fun renamePendingTag(oldName: String, accountId: String, newTag: BookmarkTagEntity) {
        deleteTag(oldName, accountId)
        upsertTag(newTag)
    }
}
