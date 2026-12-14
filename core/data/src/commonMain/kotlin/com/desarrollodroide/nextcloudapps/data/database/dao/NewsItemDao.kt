package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import kotlinx.coroutines.flow.Flow

/**
 * Projection for unread count per feed, used by reconciliation queries.
 */
data class FeedUnreadCount(
    val feedId: Long,
    val cnt: Int
)

@Dao
interface NewsItemDao {

    // === Observe (source of truth for UI) ===

    /**
     * The account-wide lists carry a **truncated** body.
     *
     * `SELECT *` on the three global queries loaded the whole `body` of every article: with a large
     * account that is ~9,500 articles and about 50 MB of bodies in memory, just to draw a
     * 100-character preview. 500 bytes is plenty for that preview even after stripping HTML tags. The
     * detail screen does **not** use this row: `selectItem` fetches the whole article by id (see
     * `NewsViewModel.selectItem`).
     */
    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId ORDER BY pubDate DESC")
    fun observeAllItems(accountId: String): Flow<List<NewsItemEntity>>

    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId AND unread = 1 ORDER BY pubDate DESC")
    fun observeUnreadItems(accountId: String): Flow<List<NewsItemEntity>>

    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId AND starred = 1 ORDER BY pubDate DESC")
    fun observeStarredItems(accountId: String): Flow<List<NewsItemEntity>>

    /**
     * Feed and folder, truncated like the global ones: a single feed can weigh just as much. With a
     * large account two feeds have ~5,400 and ~11,900 articles and 43 MB of bodies each; `SELECT *`
     * blew the 256 MB heap of a mid-range phone when opening them (OOM in `nativeGetText`).
     */
    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId AND feedId = :feedId ORDER BY pubDate DESC")
    fun observeItemsByFeed(accountId: String, feedId: Long): Flow<List<NewsItemEntity>>

    @Query("""
        SELECT ni.id, ni.guid, ni.guidHash, ni.url, ni.title, ni.author, ni.pubDate,
            substr(ni.body, 1, 500) AS body, ni.enclosureMime, ni.enclosureLink, ni.mediaThumbnail,
            ni.mediaDescription, ni.feedId, ni.unread, ni.starred, ni.lastModified, ni.fingerprint, ni.rtl,
            ni.accountId, ni.cachedAt, ni.readSyncStatus, ni.starSyncStatus
        FROM news_items ni
        INNER JOIN news_feeds nf ON ni.feedId = nf.id AND ni.accountId = nf.accountId
        WHERE ni.accountId = :accountId AND nf.folderId = :folderId
        ORDER BY ni.pubDate DESC
    """)
    fun observeItemsByFolder(accountId: String, folderId: Long): Flow<List<NewsItemEntity>>

    // === Single item ===

    @Query("SELECT * FROM news_items WHERE id = :itemId AND accountId = :accountId")
    suspend fun getItemById(itemId: Long, accountId: String): NewsItemEntity?

    // === Upsert from server ===

    @Upsert
    suspend fun upsertItems(items: List<NewsItemEntity>)

    // === Local state operations (optimistic update) ===

    // Each operation touches ONLY its own column. Marking as read can no longer erase a starred
    // change that is pending upload, or the other way round.

    @Query("UPDATE news_items SET unread = :unread, readSyncStatus = :syncStatus WHERE id = :itemId")
    suspend fun updateReadStatus(itemId: Long, unread: Boolean, syncStatus: NewsReadSyncStatus)

    @Query("UPDATE news_items SET starred = :starred, starSyncStatus = :syncStatus WHERE id = :itemId")
    suspend fun updateStarredStatus(itemId: Long, starred: Boolean, syncStatus: NewsStarSyncStatus)

    @Query("UPDATE news_items SET unread = :unread, readSyncStatus = :syncStatus WHERE id IN (:itemIds)")
    suspend fun updateMultipleReadStatus(itemIds: List<Long>, unread: Boolean, syncStatus: NewsReadSyncStatus)

    @Query("UPDATE news_items SET starred = :starred, starSyncStatus = :syncStatus WHERE id IN (:itemIds)")
    suspend fun updateMultipleStarredStatus(itemIds: List<Long>, starred: Boolean, syncStatus: NewsStarSyncStatus)

    /**
     * Marks SYNCED **only if the row is still in the state that was uploaded**.
     *
     * The push takes time: the pending rows are read, the server is called and then they are marked
     * as synced. If in that window the user touches the article again (marks it unread, or stars it),
     * its row becomes `PENDING_UNREAD`/`PENDING_STAR`… and a blind mark afterwards would set it to
     * **SYNCED anyway**, erasing the new change: it would never be uploaded and on the next pull the
     * server would revert it on screen. The `AND syncStatus = :expected` condition is a
     * compare-and-set: if someone changed the row while we were in flight, it is not touched and
     * stays pending for the next push.
     */
    @Query("UPDATE news_items SET readSyncStatus = :newStatus WHERE id IN (:itemIds) AND readSyncStatus = :expected")
    suspend fun markReadSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsReadSyncStatus,
        newStatus: NewsReadSyncStatus = NewsReadSyncStatus.SYNCED
    )

    /** The counterpart of [markReadSyncedIfUnchanged] for the starred axis. */
    @Query("UPDATE news_items SET starSyncStatus = :newStatus WHERE id IN (:itemIds) AND starSyncStatus = :expected")
    suspend fun markStarSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsStarSyncStatus,
        newStatus: NewsStarSyncStatus = NewsStarSyncStatus.SYNCED
    )

    @Query("UPDATE news_items SET unread = 0, readSyncStatus = :syncStatus WHERE accountId = :accountId AND unread = 1 AND id <= :newestItemId")
    suspend fun markAllAsRead(accountId: String, newestItemId: Long, syncStatus: NewsReadSyncStatus)

    /**
     * Marks **exactly** these articles as read.
     *
     * In *Starred* and in a search there is no feed or folder, so "mark all read" fell back to
     * [markAllAsRead], which cuts by id over the WHOLE account — and the dialog promised "every
     * article in "Starred"". No way back. Here the list of ids IS the scope.
     */
    @Query("UPDATE news_items SET unread = 0, readSyncStatus = :syncStatus WHERE accountId = :accountId AND unread = 1 AND id IN (:itemIds)")
    suspend fun markPendingRead(accountId: String, itemIds: List<Long>, syncStatus: NewsReadSyncStatus)

    @Query("UPDATE news_items SET unread = 0, readSyncStatus = :syncStatus WHERE accountId = :accountId AND feedId = :feedId AND unread = 1 AND id <= :newestItemId")
    suspend fun markFeedAsRead(accountId: String, feedId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus)

    @Query("""
        UPDATE news_items SET unread = 0, readSyncStatus = :syncStatus
        WHERE accountId = :accountId AND unread = 1 AND id <= :newestItemId
        AND feedId IN (SELECT id FROM news_feeds WHERE accountId = :accountId AND folderId = :folderId)
    """)
    suspend fun markFolderAsRead(accountId: String, folderId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus)

    // === Sync queries ===

    @Query("SELECT MAX(lastModified) FROM news_items WHERE accountId = :accountId")
    suspend fun getMaxLastModified(accountId: String): Long?

    /** The oldest stored article: [NewsRepository.fetchOlderItems] continues from there. */
    @Query("SELECT MIN(id) FROM news_items WHERE accountId = :accountId")
    suspend fun getMinItemId(accountId: String): Long?

    /** Pending means having something to upload on **either** of the two axes. */
    @Query("""
        SELECT * FROM news_items
        WHERE accountId = :accountId AND (readSyncStatus != 'SYNCED' OR starSyncStatus != 'SYNCED')
    """)
    suspend fun getPendingSyncItems(accountId: String): List<NewsItemEntity>

    @Query("""
        SELECT COUNT(*) FROM news_items
        WHERE accountId = :accountId AND (readSyncStatus != 'SYNCED' OR starSyncStatus != 'SYNCED')
    """)
    fun observePendingSyncCount(accountId: String): Flow<Int>

    // === Counts ===

    @Query("SELECT COUNT(*) FROM news_items WHERE accountId = :accountId AND unread = 1")
    fun observeUnreadCount(accountId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM news_items WHERE accountId = :accountId AND starred = 1")
    fun observeStarredCount(accountId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM news_items WHERE accountId = :accountId AND feedId = :feedId AND unread = 1")
    fun observeUnreadCountByFeed(accountId: String, feedId: Long): Flow<Int>

    // === Reconciliation ===

    /**
     * Get the count of locally unread items per feed (excluding items with pending sync).
     * Used to reconcile local counts with server-reported unreadCount.
     */
    @Query("""
        SELECT feedId, COUNT(*) AS cnt
        FROM news_items
        WHERE accountId = :accountId AND unread = 1 AND readSyncStatus = 'SYNCED'
        GROUP BY feedId
    """)
    suspend fun getUnreadCountByFeed(accountId: String): List<FeedUnreadCount>

    /**
     * Get IDs of unread SYNCED items for a feed, ordered oldest first.
     * Used by SyncManager to compute which items to mark as read during reconciliation.
     */
    @Query("""
        SELECT id FROM news_items
        WHERE accountId = :accountId AND feedId = :feedId AND unread = 1 AND readSyncStatus = 'SYNCED'
        ORDER BY pubDate ASC
    """)
    suspend fun getUnreadSyncedItemIds(accountId: String, feedId: Long): List<Long>

    /**
     * Mark specific items as read (used by reconciliation).
     */
    @Query("UPDATE news_items SET unread = 0 WHERE id IN (:itemIds)")
    suspend fun markItemsAsRead(itemIds: List<Long>)

    /**
     * Get total count of locally starred SYNCED items.
     */
    @Query("SELECT COUNT(*) FROM news_items WHERE accountId = :accountId AND starred = 1 AND starSyncStatus = 'SYNCED'")
    suspend fun getSyncedStarredCount(accountId: String): Int

    /**
     * Get IDs of starred SYNCED items, ordered oldest first.
     * Used by SyncManager to compute which items to unstar during reconciliation.
     */
    @Query("""
        SELECT id FROM news_items
        WHERE accountId = :accountId AND starred = 1 AND starSyncStatus = 'SYNCED'
        ORDER BY pubDate ASC
    """)
    suspend fun getStarredSyncedItemIds(accountId: String): List<Long>

    /**
     * Unstar specific items (used by reconciliation).
     */
    @Query("UPDATE news_items SET starred = 0 WHERE id IN (:itemIds)")
    suspend fun unstarItems(itemIds: List<Long>)

    // === Cleanup ===

    @Query("DELETE FROM news_items WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM news_items")
    suspend fun deleteAll()
}
