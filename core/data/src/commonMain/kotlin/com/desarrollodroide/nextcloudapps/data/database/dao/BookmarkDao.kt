package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.hasTheSameEditAs
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.withEditsSince
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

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

    @Upsert
    suspend fun upsertBookmarks(bookmarks: List<BookmarkEntity>)

    @Upsert
    suspend fun upsertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId AND accountId = :accountId")
    suspend fun deleteBookmark(bookmarkId: Int, accountId: String)

    @Query("DELETE FROM bookmarks")
    suspend fun deleteAll()

    // ── Offline-first sync ──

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

    /** Ids of the visible bookmarks that have not been uploaded yet (for their "Pending" label). */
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
    suspend fun replacePendingBookmark(sent: BookmarkEntity, server: BookmarkEntity) {
        val row = getBookmarkById(sent.id, sent.accountId)
        deleteBookmark(sent.id, sent.accountId)
        if (row != null) {
            upsertBookmark(server.withEditsSince(sent, row))
        } else if (getBookmarkById(server.id, server.accountId) == null) {
            // Deleted while it was going up. If the server has answered with a bookmark that was already here (it keeps
            // one per address), that one was not what was deleted.
            upsertBookmark(server.copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE))
        }
    }

    /** The server has [sent]. What has been edited since then is still waiting to go up. */
    @Transaction
    suspend fun markUploaded(sent: BookmarkEntity) {
        if (getBookmarkById(sent.id, sent.accountId)?.hasTheSameEditAs(sent) == true) {
            markBookmarkAsSynced(sent.id, sent.accountId)
        }
    }

    /**
     * The server does not take [sent]: the row goes back to what the [server] has, or goes away if it is null. Unless it
     * has been edited since then, and then that edit will have its own answer.
     */
    @Transaction
    suspend fun undoRefused(sent: BookmarkEntity, server: BookmarkEntity?) {
        if (getBookmarkById(sent.id, sent.accountId)?.hasTheSameEditAs(sent) != true) return
        if (server == null) deleteBookmark(sent.id, sent.accountId) else upsertBookmark(server)
    }

    /**
     * `pendingFields` is cleared here: it has been uploaded, so what was recorded no longer applies. To be used through
     * [markUploaded], which checks that there is nothing newer.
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

    /** Deletes the given bookmarks of an account (pruning what no longer exists on the server). */
    @Query("DELETE FROM bookmarks WHERE accountId = :accountId AND id IN (:ids)")
    suspend fun deleteBookmarksByIds(accountId: String, ids: List<Int>)

    /** One more visit to [url]: the list of the server does not change its hash for this, so it would not bring it. */
    @Query("UPDATE bookmarks SET clickcount = clickcount + 1 WHERE url = :url AND accountId = :accountId")
    suspend fun countClick(url: String, accountId: String)
}
