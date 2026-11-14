package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

    @Query("SELECT * FROM bookmarks WHERE accountId = :accountId ORDER BY lastmodified DESC")
    fun observeAllBookmarks(accountId: String): Flow<List<BookmarkEntity>>

    /**
     * Bookmarks visible in the UI: everything except those soft-deleted offline (PENDING_DELETE),
     * which must vanish from the list at once while the row survives until the server confirms.
     */
    @Query(
        "SELECT * FROM bookmarks WHERE accountId = :accountId AND syncStatus != 'PENDING_DELETE' " +
            "ORDER BY lastmodified DESC"
    )
    fun observeVisibleBookmarks(accountId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE accountId = :accountId ORDER BY lastmodified DESC")
    suspend fun getAllBookmarks(accountId: String): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE id = :bookmarkId AND accountId = :accountId")
    suspend fun getBookmarkById(bookmarkId: Int, accountId: String): BookmarkEntity?

    @Query("SELECT MAX(lastmodified) FROM bookmarks WHERE accountId = :accountId")
    suspend fun getMaxLastModified(accountId: String): Long?

    @Upsert
    suspend fun upsertBookmarks(bookmarks: List<BookmarkEntity>)

    @Upsert
    suspend fun upsertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId AND accountId = :accountId")
    suspend fun deleteBookmark(bookmarkId: Int, accountId: String)

    @Query("DELETE FROM bookmarks WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM bookmarks")
    suspend fun deleteAll()

    // ── Offline-first sync (F3) ──

    /** All bookmarks with a pending mutation queued for the sync drain. */
    @Query(
        "SELECT * FROM bookmarks WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
    )
    suspend fun getPendingBookmarks(accountId: String): List<BookmarkEntity>

    @Query(
        "SELECT COUNT(*) FROM bookmarks WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
    )
    fun observePendingSyncCount(accountId: String): Flow<Int>

    /** F22: ids de los marcadores visibles que aún no han subido (para su etiqueta «Pending»). */
    @Query(
        "SELECT id FROM bookmarks WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE')"
    )
    fun observePendingBookmarkIds(accountId: String): Flow<List<Int>>

    /**
     * Reconcile a bookmark created offline: drop the temporary-id row and insert the real one.
     * A plain upsert can't do this — the PK differs, so the temp row would linger.
     */
    @Transaction
    suspend fun replacePendingBookmark(tempId: Int, accountId: String, newBookmark: BookmarkEntity) {
        deleteBookmark(tempId, accountId)
        upsertBookmark(newBookmark)
    }

    /**
     * Mark a pushed bookmark SYNCED (plan §5 — bookmarks carry no If-Match etag).
     *
     * QA17-07-02: `pendingFields` se limpia aquí; ya subió, así que lo apuntado deja de valer.
     */
    @Query(
        "UPDATE bookmarks SET syncStatus = 'SYNCED', pendingFields = NULL " +
            "WHERE id = :bookmarkId AND accountId = :accountId"
    )
    suspend fun markBookmarkAsSynced(bookmarkId: Int, accountId: String)

    /**
     * Ids of the account's SYNCED bookmarks. Used by the prune step to find rows that no longer
     * exist on the server. Only SYNCED rows are returned so offline-pending edits
     * (PENDING_CREATE / PENDING_UPDATE / PENDING_DELETE) are never eligible for pruning.
     */
    @Query("SELECT id FROM bookmarks WHERE accountId = :accountId AND syncStatus = 'SYNCED'")
    suspend fun getSyncedBookmarkIds(accountId: String): List<Int>

    /** Deletes the given bookmarks by id for one account (used to prune server-removed rows). */
    @Query("DELETE FROM bookmarks WHERE accountId = :accountId AND id IN (:ids)")
    suspend fun deleteBookmarksByIds(accountId: String, ids: List<Int>)
}
