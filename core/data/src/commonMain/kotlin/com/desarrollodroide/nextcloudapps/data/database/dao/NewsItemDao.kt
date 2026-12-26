package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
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

/** How an article is marked and what of it is waiting to go up. Without the body: there can be thousands of them. */
data class NewsItemMarks(
    val id: Long,
    val unread: Boolean,
    val starred: Boolean,
    val readSyncStatus: NewsReadSyncStatus,
    val starSyncStatus: NewsStarSyncStatus
)

@Dao
interface NewsItemDao {

    // === Observe (source of truth for UI) ===

    /**
     * The account-wide lists carry a **truncated** body.
     *
     * The whole `body` of every article of a large account is tens of MB in memory, just to draw a
     * 100-character preview. 500 characters are plenty for it even after stripping HTML tags. The detail
     * screen does **not** use this row: `selectItem` fetches the whole article by id (see
     * `NewsViewModel.selectItem`).
     */
    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId ORDER BY pubDate DESC")
    fun observeAllItems(accountId: String): Flow<List<NewsItemEntity>>

    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId AND unread = 1 ORDER BY pubDate DESC")
    fun observeUnreadItems(accountId: String): Flow<List<NewsItemEntity>>

    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId AND starred = 1 ORDER BY pubDate DESC")
    fun observeStarredItems(accountId: String): Flow<List<NewsItemEntity>>

    /**
     * Feed and folder, truncated like the global ones: a single feed can weigh just as much, enough to
     * run out of memory on a mid-range phone.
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

    /** Which of these articles are still stored. */
    @Query("SELECT id FROM news_items WHERE accountId = :accountId AND id IN (:itemIds)")
    suspend fun getStoredIds(accountId: String, itemIds: List<Long>): List<Long>

    // === Upsert from server ===

    /** It writes over everything: what comes from the server is saved with [saveUpdates] and [saveMissing]. */
    @Upsert
    suspend fun upsertItems(items: List<NewsItemEntity>)

    /** Saves the articles that have changed on the server. */
    @Transaction
    suspend fun saveUpdates(items: List<NewsItemEntity>) = upsertItems(keepingPending(items))

    /**
     * Saves a page of the download of all the articles: only the ones that are not here. The ones that are have been
     * kept up to date since they came, and the page can be from before the last thing marked in them.
     *
     * [getMaxLastModified] stays where it was, because the page says nothing of what has changed in the others.
     */
    @Transaction
    suspend fun saveMissing(accountId: String, page: List<NewsItemEntity>) {
        val stored = getStoredIds(accountId, page.map { it.id }).toSet()
        val lastChange = getMaxLastModified(accountId)
        val missing = page.filter { it.id !in stored }.map { item ->
            val date = item.lastModified
            if (date == null || lastChange == null) item else item.copy(lastModified = minOf(date, lastChange))
        }
        upsertItems(missing)
    }

    /** What the user has marked and is waiting to go up is not undone; the rest of the article is updated. */
    private suspend fun keepingPending(items: List<NewsItemEntity>): List<NewsItemEntity> {
        // In chunks because SQLite has a limit on variables per statement.
        val pending = items.chunked(500).flatMap { chunk -> getPendingAmong(chunk.map { it.id }) }.associateBy { it.id }
        return items.map { item ->
            val mine = pending[item.id] ?: return@map item
            val isReadPending = mine.readSyncStatus != NewsReadSyncStatus.SYNCED
            val isStarPending = mine.starSyncStatus != NewsStarSyncStatus.SYNCED
            item.copy(
                unread = if (isReadPending) mine.unread else item.unread,
                starred = if (isStarPending) mine.starred else item.starred,
                readSyncStatus = mine.readSyncStatus,
                starSyncStatus = mine.starSyncStatus
            )
        }
    }

    // === Local state operations (optimistic update) ===

    // Each operation touches ONLY its own column. Marking as read does not erase a starred change
    // that is pending upload, or the other way round.

    @Query("UPDATE news_items SET unread = :unread, readSyncStatus = :syncStatus WHERE id = :itemId")
    suspend fun updateReadStatus(itemId: Long, unread: Boolean, syncStatus: NewsReadSyncStatus)

    @Query("UPDATE news_items SET starred = :starred, starSyncStatus = :syncStatus WHERE id = :itemId")
    suspend fun updateStarredStatus(itemId: Long, starred: Boolean, syncStatus: NewsStarSyncStatus)

    @Query("UPDATE news_items SET unread = :unread, readSyncStatus = :syncStatus WHERE id IN (:itemIds)")
    suspend fun updateMultipleReadStatus(itemIds: List<Long>, unread: Boolean, syncStatus: NewsReadSyncStatus)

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
     * In *Starred* and in a search there is no feed or folder to cut by, and [markAllAsRead] cuts by id
     * over the WHOLE account. Here the list of ids IS the scope.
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

    /**
     * The date of the last change there is here. It is read for every page that is downloaded: the `+` leaves the
     * index of the account aside, which would go through all the articles, and the one of the date gives it straight
     * away.
     */
    @Query("""
        SELECT lastModified FROM news_items
        WHERE +accountId = :accountId AND lastModified IS NOT NULL
        ORDER BY lastModified DESC LIMIT 1
    """)
    suspend fun getMaxLastModified(accountId: String): Long?

    @Query("SELECT EXISTS (SELECT 1 FROM news_items WHERE accountId = :accountId)")
    suspend fun hasItems(accountId: String): Boolean

    /** Pending means having something to upload on **either** of the two axes. */
    @Query("""
        SELECT id, unread, starred, readSyncStatus, starSyncStatus FROM news_items
        WHERE accountId = :accountId AND (readSyncStatus != 'SYNCED' OR starSyncStatus != 'SYNCED')
    """)
    suspend fun getPendingSyncItems(accountId: String): List<NewsItemMarks>

    /** The ones of [itemIds] that have something pending. */
    @Query("""
        SELECT id, unread, starred, readSyncStatus, starSyncStatus FROM news_items
        WHERE id IN (:itemIds) AND (readSyncStatus != 'SYNCED' OR starSyncStatus != 'SYNCED')
    """)
    suspend fun getPendingAmong(itemIds: List<Long>): List<NewsItemMarks>

    @Query("""
        SELECT COUNT(*) FROM news_items
        WHERE accountId = :accountId AND (readSyncStatus != 'SYNCED' OR starSyncStatus != 'SYNCED')
    """)
    fun observePendingSyncCount(accountId: String): Flow<Int>

    // === Counts ===

    @Query("SELECT COUNT(*) FROM news_items WHERE accountId = :accountId AND starred = 1")
    fun observeStarredCount(accountId: String): Flow<Int>

    // === Reconciliation ===

    /**
     * Count of locally unread items per feed (excluding items with pending sync), to reconcile them with the
     * `unreadCount` of the server.
     */
    @Query("""
        SELECT feedId, COUNT(*) AS cnt
        FROM news_items
        WHERE accountId = :accountId AND unread = 1 AND readSyncStatus = 'SYNCED'
        GROUP BY feedId
    """)
    suspend fun getUnreadCountByFeed(accountId: String): List<FeedUnreadCount>

    /** The unread articles of a feed that are older than [oldestId]. Never the ones with a change waiting to go up. */
    @Query("""
        UPDATE news_items SET unread = 0
        WHERE accountId = :accountId AND feedId = :feedId AND unread = 1 AND readSyncStatus = 'SYNCED' AND id < :oldestId
    """)
    suspend fun markFeedReadBefore(accountId: String, feedId: Long, oldestId: Long)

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
     * Unstar specific items (used by reconciliation). Not the ones starred again while it was running.
     */
    @Query("UPDATE news_items SET starred = 0 WHERE id IN (:itemIds) AND starSyncStatus = 'SYNCED'")
    suspend fun unstarItems(itemIds: List<Long>)

    // === Cleanup ===

    @Query("DELETE FROM news_items")
    suspend fun deleteAll()
}
