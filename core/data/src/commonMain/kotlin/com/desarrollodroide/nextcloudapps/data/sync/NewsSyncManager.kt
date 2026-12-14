package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Manages synchronization of News offline changes with the server.
 *
 * Responsibilities:
 * 1. **Push**: Send pending read/starred state changes to the API.
 * 2. **Pull**: Fetch delta updates from the server (items modified since last sync).
 * 3. **Full sync**: Push then pull in one call.
 *
 * The SyncManager does NOT own any coroutine scope — the caller (ViewModel or UseCase)
 * decides when and how often to call these functions.
 */
class NewsSyncManager(
    private val newsApi: NewsApi,
    private val newsItemDao: NewsItemDao,
    private val newsFeedDao: NewsFeedDao,
    private val newsFolderDao: NewsFolderDao
) : NewsSyncManagerContract {
    private val logger = Logger.withTag("NewsSyncManager")

    internal companion object {
        /** `type` of the News API: 0 feed, 1 folder, 2 starred, 3 all. */
        private const val STARRED_ITEMS_TYPE = 2

        /** Cap on the rounds of [drainPendingChanges]. See why there. */
        const val MAX_PUSH_ROUNDS = 5
    }
    /**
     * ONE lock for both the push and the full sync.
     *
     * There used to be two, `syncMutex` and `pushMutex`, and each path took its own: a pull-to-refresh
     * and a background push could drain **the same queue at once** and upload every pending change
     * twice. With a single one, whoever arrives second skips its turn, which is what each path already
     * did on its own.
     */
    private val syncMutex = Mutex()

    // ==================== Push ====================

    /**
     * Push all pending local state changes (read/unread/star/unstar) to the server.
     * On success, marks the items as SYNCED in Room.
     * Uses a Mutex to prevent duplicate concurrent pushes.
     *
     * @param waitForInFlight wait for the push that is already running instead of giving up.
     *
     * Background pushes (switching feed, coming back to the screen) give up if they find the lock
     * taken, and that is fine: the one inside will pick up their work. But when the caller is
     * **the user tapping the button**, giving up is lying — `success(0)` came back at once, the
     * spinner stopped and the queue was still full, so the button stayed there and tapping it again
     * did nothing either. With `waitForInFlight` the tap waits its turn and then looks at the queue
     * again, which is what the user believes they are asking for.
     *
     * @return the number of items successfully synced.
     */
    override suspend fun pushPendingChanges(accountId: String, waitForInFlight: Boolean): Result<Int> {
        if (waitForInFlight) {
            return syncMutex.withLock { drainPendingChanges(accountId) }
        }
        if (!syncMutex.tryLock()) {
            logger.d { "Push already in progress, skipping duplicate" }
            return Result.success(0)
        }
        return try {
            drainPendingChanges(accountId)
        } finally {
            syncMutex.unlock()
        }
    }

    /**
     * Pushes, and **looks again** at whether more queue came in meanwhile.
     *
     * `pushPendingChangesInternal` works on the snapshot it took when it started. If new rows arrive
     * while it uploads —marking a large feed as read generates hundreds and takes a while— those rows
     * were left out: whoever tried to upload them found the lock taken and left with a `success(0)`
     * without a trace, and nobody went back for them. Result: the sync button stayed lit forever with
     * unuploaded changes behind it.
     *
     * Now whoever holds the lock does not release it until the queue is empty. Whoever finds it taken
     * can keep leaving without doing anything, because it knows the one inside will pick up its work.
     *
     * The round cap is a net, not an optimization: if a row never gets to `SYNCED` —the
     * compare-and-set leaves it pending when the user touches it while the request is in flight— it
     * would keep showing up in every snapshot and this would spin forever.
     */
    private suspend fun drainPendingChanges(accountId: String): Result<Int> {
        var total = 0
        repeat(MAX_PUSH_ROUNDS) { round ->
            val result = pushPendingChangesInternal(accountId)
            val synced = result.getOrElse { return Result.failure(it) }
            if (synced == 0) return Result.success(total)
            total += synced
            if (round == MAX_PUSH_ROUNDS - 1) {
                logger.w {
                    "Push hit the cap of $MAX_PUSH_ROUNDS rounds with the queue still pending"
                }
            }
        }
        return Result.success(total)
    }

    private suspend fun pushPendingChangesInternal(accountId: String): Result<Int> {
        val pending = newsItemDao.getPendingSyncItems(accountId)
        if (pending.isEmpty()) {
            logger.d { "No pending changes to push" }
            return Result.success(0)
        }

        // The same row can be in two lists at once (read AND newly starred). Before it was impossible by
        // construction, and that is why one of the two changes was lost.
        val pendingRead = pending
            .filter { it.readSyncStatus == NewsReadSyncStatus.PENDING_READ }
            .map { it.id }
        val pendingUnread = pending
            .filter { it.readSyncStatus == NewsReadSyncStatus.PENDING_UNREAD }
            .map { it.id }
        val pendingStar = pending
            .filter { it.starSyncStatus == NewsStarSyncStatus.PENDING_STAR }
            .map { it.id }
        val pendingUnstar = pending
            .filter { it.starSyncStatus == NewsStarSyncStatus.PENDING_UNSTAR }
            .map { it.id }

        var synced = 0

        return try {
            if (pendingRead.isNotEmpty()) {
                logger.d { "Pushing ${pendingRead.size} PENDING_READ items" }
                newsApi.markMultipleItemsRead(pendingRead)
                // compare-and-set: do not overwrite what the user touched while we were uploading.
                newsItemDao.markReadSyncedIfUnchanged(pendingRead, NewsReadSyncStatus.PENDING_READ)
                synced += pendingRead.size
            }
            if (pendingUnread.isNotEmpty()) {
                logger.d { "Pushing ${pendingUnread.size} PENDING_UNREAD items" }
                newsApi.markMultipleItemsUnread(pendingUnread)
                // compare-and-set: do not overwrite what the user touched while we were uploading.
                newsItemDao.markReadSyncedIfUnchanged(pendingUnread, NewsReadSyncStatus.PENDING_UNREAD)
                synced += pendingUnread.size
            }
            if (pendingStar.isNotEmpty()) {
                logger.d { "Pushing ${pendingStar.size} PENDING_STAR items" }
                newsApi.markMultipleItemsStarred(pendingStar)
                // compare-and-set: do not overwrite what the user touched while we were uploading.
                newsItemDao.markStarSyncedIfUnchanged(pendingStar, NewsStarSyncStatus.PENDING_STAR)
                synced += pendingStar.size
            }
            if (pendingUnstar.isNotEmpty()) {
                logger.d { "Pushing ${pendingUnstar.size} PENDING_UNSTAR items" }
                newsApi.markMultipleItemsUnstarred(pendingUnstar)
                // compare-and-set: do not overwrite what the user touched while we were uploading.
                newsItemDao.markStarSyncedIfUnchanged(pendingUnstar, NewsStarSyncStatus.PENDING_UNSTAR)
                synced += pendingUnstar.size
            }

            logger.d { "Push complete: $synced items synced" }
            Result.success(synced)
        } catch (e: Exception) {
            logger.e(e) { "Push failed after syncing $synced items" }
            Result.failure(e)
        }
    }

    // ==================== Pull ====================

    /**
     * Pull delta updates from the server: updated items, feeds, and folders.
     * Uses `getUpdatedItems(lastModified)` for items and full refresh for feeds/folders.
     */
    override suspend fun pullUpdates(accountId: String): Result<Unit> {
        return try {
            val lastModified = newsItemDao.getMaxLastModified(accountId) ?: 0L

            if (lastModified == 0L) {
                logger.d { "No lastModified found — skipping delta pull (initial sync needed)" }
                return Result.success(Unit)
            }

            // Order matters: folders → feeds → items (same as performInitialSync)
            // because news_items has FK CASCADE to news_feeds, and REPLACE strategy
            // triggers DELETE+INSERT which cascade-deletes child items.
            // By upserting feeds BEFORE items, the cascade only deletes stale items
            // that will be re-inserted in the delta pull.

            // 1. Refresh folders first (feeds have FK to folders)
            val foldersResponse = newsApi.getFolders()
            val folderEntities = foldersResponse.folders.map { it.toEntity(accountId) }
            newsFolderDao.upsertFolders(folderEntities)
            newsFolderDao.deleteRemovedFolders(accountId, folderEntities.map { it.id })

            // 2. Refresh feeds (upsert before items to avoid cascade-deleting delta items)
            val feedsResponse = newsApi.getFeeds()
            val feedEntities = feedsResponse.feeds.map { it.toEntity(accountId) }
            newsFeedDao.upsertFeeds(feedEntities)
            newsFeedDao.deleteRemovedFeeds(accountId, feedEntities.map { it.id })

            // 3. Pull delta items last (after feeds are settled)
            logger.d { "Pulling delta: items updated since $lastModified" }
            val response = newsApi.getUpdatedItems(lastModified = lastModified)
            if (response.items.isNotEmpty()) {
                // Exclude items that have pending local changes to avoid overwriting
                // their syncStatus (PENDING_READ/UNREAD/STAR/UNSTAR → SYNCED)
                val pendingIds = newsItemDao.getPendingSyncItems(accountId).map { it.id }.toSet()
                val safeItems = response.items
                    .map { it.toEntity(accountId) }
                    .filter { it.id !in pendingIds }
                if (safeItems.isNotEmpty()) {
                    newsItemDao.upsertItems(safeItems)
                }
                logger.d { "Delta pull: upserted ${safeItems.size} items (skipped ${response.items.size - safeItems.size} with pending changes)" }
            } else {
                logger.d { "Delta pull: no updated items" }
            }

            // 4. Reconcile counts: if local counts exceed server counts,
            // mark oldest excess items as read/unstarred. This fixes stale counts when
            // the delta pull doesn't cover all state changes.
            reconcileUnreadCounts(accountId, feedEntities)
            reconcileStarredCount(accountId, feedsResponse.starredCount)

            logger.d { "Pull complete: ${folderEntities.size} folders, ${feedEntities.size} feeds" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Pull failed" }
            Result.failure(e)
        }
    }

    // ==================== Reconciliation ====================

    /**
     * Reconcile local unread counts with server-reported values.
     * For each feed where local unread (SYNCED only) exceeds the server count,
     * mark the oldest excess items as read. Items with pending sync are excluded
     * so we don't overwrite the user's local actions.
     *
     * Uses a two-step approach (fetch IDs then batch update) to avoid
     * LIMIT-in-subquery which can behave inconsistently across SQLite versions.
     */
    private suspend fun reconcileUnreadCounts(
        accountId: String,
        feedEntities: List<com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity>
    ) {
        val localCounts = newsItemDao.getUnreadCountByFeed(accountId)
            .associate { it.feedId to it.cnt }
        val serverCounts = feedEntities.associate { it.id to it.unreadCount }


        var reconciled = 0
        for ((feedId, serverCount) in serverCounts) {
            val localCount = localCounts[feedId] ?: 0
            if (localCount > serverCount) {
                // Get all unread SYNCED item IDs sorted oldest first
                val allUnreadIds = newsItemDao.getUnreadSyncedItemIds(accountId, feedId)
                // Drop the newest serverCount items → mark the rest as read
                val excessCount = allUnreadIds.size - serverCount
                if (excessCount > 0) {
                    val idsToMarkRead = allUnreadIds.take(excessCount)
                    // Batch in chunks of 500 to avoid SQLite variable limit
                    idsToMarkRead.chunked(500).forEach { chunk ->
                        newsItemDao.markItemsAsRead(chunk)
                    }
                    reconciled += idsToMarkRead.size
                    logger.d { "Reconciled feed $feedId: local=$localCount → server=$serverCount (marked ${idsToMarkRead.size} as read)" }
                }
            }
        }
        if (reconciled > 0) {
            logger.d { "Reconciliation complete: marked $reconciled items as read across feeds" }
        }
    }

    /**
     * Removing stars **by identity**, never by age.
     *
     * Before, this compared two numbers —how many starred items I have, how many the server says— and
     * if mine was larger it **un-starred the N oldest**. The counter says *how many*, not *which*:
     * someone's starred list is something they have curated by hand, and the app trimmed it by date at
     * the first discrepancy. And there are many innocent discrepancies: an article purged on the
     * server, a partial pull, a deleted feed.
     *
     * Now the real list is requested (`type = 2` is "starred" in the News API) and only what the server
     * effectively no longer has loses its star. With three brakes: if the request fails nothing is
     * touched, if what arrives does not match the server's counter neither (it was a partial
     * response), and rows with changes pending upload are never touched.
     */
    private suspend fun reconcileStarredCount(accountId: String, serverStarredCount: Int) {
        val localStarredIds = newsItemDao.getStarredSyncedItemIds(accountId)
        if (localStarredIds.size <= serverStarredCount) return

        val serverStarredIds = try {
            newsApi.getItems(batchSize = -1, type = STARRED_ITEMS_TYPE, getRead = true)
                .items.map { it.id }.toSet()
        } catch (e: Exception) {
            logger.w(e) { "Could not read the starred list; no star is removed" }
            return
        }

        // A half response would make it look as if the user had un-starred half their list.
        if (serverStarredIds.size != serverStarredCount) {
            logger.w {
                "The starred list (${serverStarredIds.size}) does not match the server counter " +
                    "($serverStarredCount): partial response, nothing is touched"
            }
            return
        }

        val idsToUnstar = localStarredIds.filter { it !in serverStarredIds }
        if (idsToUnstar.isNotEmpty()) {
            idsToUnstar.chunked(500).forEach { chunk ->
                newsItemDao.unstarItems(chunk)
            }
            logger.d { "Reconciled starred: ${idsToUnstar.size} are no longer on the server" }
        }
    }

    // ==================== Full sync ====================

    /**
     * Perform a full sync cycle: push pending changes first, then pull updates.
     * This is the recommended method for regular sync triggers (pull-to-refresh, periodic).
     */
    override suspend fun performFullSync(accountId: String): Result<Unit> {
        if (!syncMutex.tryLock()) {
            logger.d { "Sync already in progress, skipping duplicate for account $accountId" }
            return Result.success(Unit)
        }
        return try {
            logger.d { "Starting full sync for account $accountId" }

            // 1. Push local changes first (so the server has our state before we pull)
            // Internal (no lock): performFullSync already holds the syncMutex.
            val pushResult = pushPendingChangesInternal(accountId)
            if (pushResult.isFailure) {
                logger.w { "Push failed, continuing with pull anyway" }
                // We still pull even if push fails — user should see latest server state
            }

            // 2. Pull server updates
            val pullResult = pullUpdates(accountId)
            if (pullResult.isFailure) {
                return pullResult
            }

            logger.d { "Full sync complete" }
            Result.success(Unit)
        } finally {
            syncMutex.unlock()
        }
    }

    // ==================== Observable state ====================

    /**
     * Observe the count of items pending sync (not yet pushed to server).
     */
    override fun observePendingSyncCount(accountId: String): Flow<Int> {
        return newsItemDao.observePendingSyncCount(accountId)
    }
}
