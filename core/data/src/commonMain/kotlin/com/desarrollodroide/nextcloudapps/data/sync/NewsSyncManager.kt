package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFeedDTO
import kotlinx.coroutines.CancellationException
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
    private val newsFolderDao: NewsFolderDao,
    private val memory: NewsSyncMemory
) : NewsSyncManagerContract {
    private val logger = Logger.withTag("NewsSyncManager")

    internal companion object {
        /** `type` of the News API: 0 feed, 1 folder, 2 starred, 3 all. */
        private const val FEED_ITEMS_TYPE = 0
        const val STARRED_ITEMS_TYPE = 2

        /** Cap on the rounds of [drainPendingChanges]. See why there. */
        const val MAX_PUSH_ROUNDS = 5

        /**
         * The server marks the articles one by one, so a long queue in a single request can run out of time, and it
         * would start from zero on every attempt. In pieces, what has gone up is done.
         */
        const val PUSH_BATCH = 200
    }

    /**
     * ONE lock for both the push and the full sync.
     *
     * With one for each, a pull-to-refresh and a background push could drain the same queue at once and
     * upload every pending change twice. Whoever arrives second skips its turn.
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
     * Background pushes (switching feed, coming back to the screen) give up if they find the lock taken:
     * the one inside will pick up their work. When it is **the user tapping the button**, giving up would
     * report success with the queue still full, so it waits its turn and then looks at the queue again.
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
     * `pushPendingChangesInternal` works on the snapshot it took when it started, and new rows can arrive
     * while it uploads. Whoever holds the lock does not release it until the queue is empty, so whoever
     * finds it taken can leave without doing anything.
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
        val session = memory.signOutGuard.begin()
        val pending = newsItemDao.getPendingSyncItems(accountId)
        if (pending.isEmpty()) {
            logger.d { "No pending changes to push" }
            return Result.success(0)
        }

        // The same row can be in two lists at once (read AND newly starred).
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
            // Each piece is marked as soon as it is up, and only the rows that are still as they went
            // (compare-and-set): what the user has touched meanwhile goes in the next round.
            pendingRead.chunked(PUSH_BATCH).forEach { ids ->
                newsApi.markMultipleItemsRead(ids)
                newsItemDao.markReadSyncedIfUnchanged(ids, NewsReadSyncStatus.PENDING_READ)
                synced += ids.size
            }
            pendingUnread.chunked(PUSH_BATCH).forEach { ids ->
                newsApi.markMultipleItemsUnread(ids)
                newsItemDao.markReadSyncedIfUnchanged(ids, NewsReadSyncStatus.PENDING_UNREAD)
                synced += ids.size
            }
            pendingStar.chunked(PUSH_BATCH).forEach { ids ->
                session.saveIfOpen { memory.starsToCheck += ids }
                newsApi.markMultipleItemsStarred(ids)
                newsItemDao.markStarSyncedIfUnchanged(ids, NewsStarSyncStatus.PENDING_STAR)
                synced += ids.size
            }
            pendingUnstar.chunked(PUSH_BATCH).forEach { ids ->
                newsApi.markMultipleItemsUnstarred(ids)
                newsItemDao.markStarSyncedIfUnchanged(ids, NewsStarSyncStatus.PENDING_UNSTAR)
                memory.starsToCheck -= ids.toSet()
                memory.starsOnlyHere -= ids.toSet()
                synced += ids.size
            }

            logger.d { "Push complete: $synced items synced" }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e(e) { "Push failed after syncing $synced items" }
            Result.failure(e)
        }
    }

    // ==================== Pull ====================

    /**
     * Brings the articles changed since the last time, and the folders and feeds as they are now.
     */
    internal suspend fun pullUpdates(accountId: String): Result<Unit> = suspendRunCatching {
        val session = memory.signOutGuard.begin()
        val lastModified = newsItemDao.getMaxLastModified(accountId)
        if (lastModified == null && newsFeedDao.getFeeds(accountId).isEmpty()) {
            logger.d { "Nothing stored: the initial sync is needed" }
            return Result.success(Unit)
        }

        // The articles are asked for before the feeds and saved after them. That way an article without its feed
        // is of one that has just been deleted. The other way round it could be of a new one, and be refused.
        val updated = lastModified?.let { newsApi.getUpdatedItems(lastModified = it).items }.orEmpty()
        val feedsResponse = newsApi.refreshSubscriptions(accountId, newsFolderDao, newsFeedDao, session)
        val feedIds = feedsResponse.feeds.map { it.id }.toSet()
        session.saveIfOpen {
            newsItemDao.saveUpdates(updated.filter { it.feedId in feedIds }.map { it.toEntity(accountId) })
        }
        // The server has just said how these are, stars included.
        memory.starsToCheck -= updated.map { it.id }.toSet()

        // What the server has purged does not come among the updated ones.
        markPurgedAsRead(accountId, feedsResponse.feeds)
        reconcileStarredCount(accountId, feedsResponse.starredCount, session)

        logger.d { "Pull complete: ${feedIds.size} feeds, ${updated.size} updated articles" }
    }.onFailure { e -> logger.e(e) { "Pull failed" } }

    // ==================== Reconciliation ====================

    /**
     * What is read or unread elsewhere comes with the delta. What does not come is what the server has DELETED: it purges
     * the oldest articles of each feed, and here they would stay unread forever.
     *
     * The counters only say where to look, never which ones: articles that arrive while the sync is running are
     * already here and not in the counter, and the oldest ones would be marked as read in their place. So the server is
     * asked for the oldest one it still has unread, and only the ones before it are marked.
     */
    private suspend fun markPurgedAsRead(accountId: String, feeds: List<NewsFeedDTO>) {
        val localCounts = newsItemDao.getUnreadCountByFeed(accountId).associate { it.feedId to it.cnt }
        feeds.filter { (localCounts[it.id] ?: 0) > it.unreadCount }.forEach { feed ->
            val oldestUnread = try {
                newsApi.getItems(
                    batchSize = 1, type = FEED_ITEMS_TYPE, id = feed.id, getRead = false, oldestFirst = true
                ).items.firstOrNull()?.id
            } catch (e: Exception) {
                logger.w(e) { "Could not read the oldest unread article of feed ${feed.id}; nothing is marked" }
                return@forEach
            }
            newsItemDao.markFeedReadBefore(accountId, feed.id, oldestUnread ?: Long.MAX_VALUE)
        }
    }

    /**
     * Removing stars **by identity**, never by age.
     *
     * The server's counter says *how many*, not *which*, and there are innocent discrepancies: an article
     * purged on the server, a partial pull, a deleted feed. Trimming by date would remove stars the user put by
     * hand.
     *
     * So the real list is requested (`type = 2` is "starred" in the News API) and only what the server
     * effectively no longer has loses its star. With three brakes: nothing is touched if the request fails or
     * if what arrives does not match the server's counter (a partial response), and rows with changes pending
     * upload are never touched.
     *
     * A star put here on an article that the server has purged is accepted and forgotten: the server says nothing of
     * it, neither among the changes nor in the list. That one stays, because it is the only one there is.
     */
    private suspend fun reconcileStarredCount(
        accountId: String,
        serverStarredCount: Int,
        session: SignOutGuard.Session
    ) {
        val localStarredIds = newsItemDao.getStarredSyncedItemIds(accountId).toSet()
        val toCheck = memory.starsToCheck
        if (toCheck.isEmpty() && (localStarredIds - memory.starsOnlyHere).size <= serverStarredCount) return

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

        val onlyHere = (memory.starsOnlyHere + toCheck).intersect(localStarredIds) - serverStarredIds
        session.saveIfOpen { memory.starsOnlyHere = onlyHere }
        memory.starsToCheck -= toCheck

        val idsToUnstar = localStarredIds - serverStarredIds - onlyHere
        idsToUnstar.chunked(500).forEach { newsItemDao.unstarItems(it) }
        logger.d { "Stars: ${idsToUnstar.size} are no longer on the server, ${onlyHere.size} are only here" }
    }

    // ==================== Full sync ====================

    /**
     * Perform a full sync cycle: push pending changes first, then pull updates.
     * This is the recommended method for regular sync triggers (pull-to-refresh, periodic).
     *
     * @param waitForInFlight if another one is running, wait and do it again instead of leaving it to that one: what
     *   has just been done on the server may have missed it.
     */
    override suspend fun performFullSync(accountId: String, waitForInFlight: Boolean): Result<Unit> {
        if (waitForInFlight) return syncMutex.withLock { pushAndPull(accountId) }
        if (!syncMutex.tryLock()) {
            logger.d { "Sync already in progress, skipping duplicate for account $accountId" }
            return Result.success(Unit)
        }
        return try {
            pushAndPull(accountId)
        } finally {
            syncMutex.unlock()
        }
    }

    private suspend fun pushAndPull(accountId: String): Result<Unit> {
        logger.d { "Starting full sync for account $accountId" }

        // 1. Push local changes first (so the server has our state before we pull)
        // Internal (no lock): performFullSync already holds the syncMutex.
        val pushResult = pushPendingChangesInternal(accountId)
        if (pushResult.isFailure) {
            logger.w { "Push failed, continuing with pull anyway" }
            // We still pull even if push fails — user should see latest server state
        }

        // 2. Pull server updates
        return pullUpdates(accountId).onSuccess { logger.d { "Full sync complete" } }
    }

    // ==================== Observable state ====================

    /**
     * Observe the count of items pending sync (not yet pushed to server).
     */
    override fun observePendingSyncCount(accountId: String): Flow<Int> {
        return newsItemDao.observePendingSyncCount(accountId)
    }
}
