package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.dao.FeedUnreadCount
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemMarks
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.model.response.news.*
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NewsSyncManagerTest {

    private lateinit var fakeNewsApi: FakeNewsApi
    private lateinit var fakeItemDao: FakeNewsItemDao
    private lateinit var fakeFeedDao: FakeNewsFeedDao
    private lateinit var fakeFolderDao: FakeNewsFolderDao
    private lateinit var syncManager: NewsSyncManager

    private val testAccountId = "test-account-id"

    @BeforeTest
    fun setup() {
        fakeNewsApi = FakeNewsApi()
        fakeItemDao = FakeNewsItemDao()
        fakeFeedDao = FakeNewsFeedDao()
        fakeFolderDao = FakeNewsFolderDao()
        syncManager = NewsSyncManager(
            newsApi = fakeNewsApi,
            newsItemDao = fakeItemDao,
            newsFeedDao = fakeFeedDao,
            newsFolderDao = fakeFolderDao,
            memory = NewsSyncMemory(MapSettings())
        )
    }

    // ==================== Starred by identity ====================

    private fun starredDto(id: Long) = NewsItemResponseDTO(items = listOf()).let { _ ->
        NewsItemDTO(id = id, guid = "g$id", guidHash = "h$id", feedId = 1, starred = true)
    }

    /** The server claims to have [starredCount] starred items and returns [serverIds] when the list is requested. */
    private fun givenServerStarred(serverIds: List<Long>, starredCount: Int = serverIds.size) {
        // Without lastModified the pull stops before reconciling anything.
        fakeItemDao.maxLastModified = 1_000L
        fakeNewsApi.feedsResponse = NewsFeedResponseDTO(feeds = emptyList(), starredCount = starredCount)
        fakeNewsApi.starredItemsResponse = NewsItemResponseDTO(items = serverIds.map { starredDto(it) })
    }

    @Test
    fun `only what the server no longer has loses its star`() = runTest {
        // The user removed the star from 7 on the web. The other two are still theirs.
        fakeItemDao.localStarredIds = listOf(7L, 8L, 9L)
        givenServerStarred(listOf(8L, 9L))

        syncManager.pullUpdates(testAccountId)

        assertEquals(expected = listOf(7L), actual = fakeItemDao.unstarred)
    }

    @Test
    fun `does not un-star by age`() = runTest {
        // Same count mismatch (3 local vs 2 server) but the extra one is the NEWEST. Trimming by date would
        // take 1 out, which is one of the good ones.
        fakeItemDao.localStarredIds = listOf(1L, 2L, 99L) // getStarredSyncedItemIds goes from oldest to newest
        givenServerStarred(listOf(1L, 2L))

        syncManager.pullUpdates(testAccountId)

        assertEquals(expected = listOf(99L), actual = fakeItemDao.unstarred)
    }

    @Test
    fun `if the starred list cannot be read nothing is touched`() = runTest {
        fakeItemDao.localStarredIds = listOf(1L, 2L, 3L)
        fakeItemDao.maxLastModified = 1_000L
        fakeNewsApi.feedsResponse = NewsFeedResponseDTO(feeds = emptyList(), starredCount = 1)
        fakeNewsApi.starredItemsResponse = null // the request blows up

        syncManager.pullUpdates(testAccountId)

        assertTrue(fakeItemDao.unstarred.isEmpty(), "with no data it cannot be decided; the stars belong to the user")
    }

    @Test
    fun `a partial response does not empty the starred list`() = runTest {
        // The server says 5 but only sends 2: pagination, a cut, whatever. Trusting it would delete 3.
        fakeItemDao.localStarredIds = listOf(1L, 2L, 3L, 4L, 5L, 6L)
        givenServerStarred(serverIds = listOf(1L, 2L), starredCount = 5)

        syncManager.pullUpdates(testAccountId)

        assertTrue(fakeItemDao.unstarred.isEmpty())
    }

    @Test
    fun `if the counts match it is not even asked`() = runTest {
        fakeItemDao.localStarredIds = listOf(1L, 2L)
        givenServerStarred(listOf(1L, 2L))

        syncManager.pullUpdates(testAccountId)

        assertEquals(expected = 0, actual = fakeNewsApi.getStarredItemsCalls, "one request too many on every pull")
        assertTrue(fakeItemDao.unstarred.isEmpty())
    }

    // ==================== Push Tests ====================

    @Test
    fun `the push does not overwrite a change made while uploading`() = runTest {
        // Between reading the pending rows, calling the server and marking SYNCED there is a window. If the
        // user touches the article again inside it, a blind mark would take their new change with it: it would
        // never upload and the next pull would revert it.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1).copy(readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )

        syncManager.pushPendingChanges(testAccountId)

        // It is marked with a guard, not blindly: it only becomes SYNCED if it is still in PENDING_READ.
        assertTrue(
            fakeItemDao.syncedGuarded.any { (ids, expected) ->
                ids == listOf(1L) && expected == NewsReadSyncStatus.PENDING_READ
            },
            "marking SYNCED has to be conditional on the state that was uploaded"
        )
    }

    @Test
    fun `an article with read AND star pending uploads both`() = runTest {
        // The normal case for an RSS reader: you star it and read it. With a single `syncStatus` column, the
        // second gesture would overwrite the first and the star would never upload.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(
                id = 1,
                readSyncStatus = NewsReadSyncStatus.PENDING_READ,
                starSyncStatus = NewsStarSyncStatus.PENDING_STAR
            )
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(expected = listOf(1L), actual = fakeNewsApi.markedReadIds)
        assertEquals(expected = listOf(1L), actual = fakeNewsApi.markedStarredIds, "the star was not uploaded")
    }

    @Test
    fun `uploading the read state does not mark the pending star as synced`() = runTest {
        // The negative pair: each axis is marked SYNCED on its own. If the push of the star fails, it cannot be
        // counted as good because the read one worked.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(
                id = 1,
                readSyncStatus = NewsReadSyncStatus.PENDING_READ,
                starSyncStatus = NewsStarSyncStatus.PENDING_STAR
            )
        )

        syncManager.pushPendingChanges(testAccountId)

        assertTrue(
            fakeItemDao.syncedGuarded.any { (ids, expected) -> ids == listOf(1L) && expected == NewsReadSyncStatus.PENDING_READ },
            "the compare-and-set of the read axis is missing"
        )
        assertTrue(
            fakeItemDao.syncedGuarded.any { (ids, expected) -> ids == listOf(1L) && expected == NewsStarSyncStatus.PENDING_STAR },
            "the compare-and-set of the starred axis is missing"
        )
    }

    @Test
    fun `what enters the queue while uploading is also uploaded`() = runTest {
        // Marking a large feed as read takes a while. The articles marked while the request is in flight come
        // in AFTER the snapshot of pending rows, and the attempt to upload them finds the lock taken and leaves
        // without doing anything: unless the first push looks again, they stay pending.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        // When the server accepts the first batch, the second one appears: that is what the
        // mark-as-read still running in the background does.
        fakeNewsApi.onMarkRead = {
            if (fakeItemDao.pendingSyncItems.none { it.id == 2L }) {
                fakeItemDao.pendingSyncItems = fakeItemDao.pendingSyncItems +
                    createTestItemEntity(id = 2, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
            }
        }

        val result = syncManager.pushPendingChanges(testAccountId)

        assertEquals(2, result.getOrNull(), "the row that arrived late also counts")
        assertEquals(listOf(1L, 2L), fakeNewsApi.markedReadIds, "the second batch never got uploaded")
        assertTrue(
            fakeItemDao.getPendingSyncItems(testAccountId).isEmpty(),
            "pending queue remains: the sync button would stay lit"
        )
    }

    @Test
    fun `the drain does not spin forever if a row never gets marked`() = runTest {
        // The safety net. If the compare-and-set leaves the row pending —the user touched it while the
        // request was in flight—, that row shows up in every snapshot. Without a cap, the loop never
        // ends and the push hangs holding the lock.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        // The user touches it again while the request is in flight, so the compare-and-set does not
        // apply and the row stays pending round after round.
        fakeItemDao.casNeverApplies = true

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(
            NewsSyncManager.MAX_PUSH_ROUNDS,
            fakeNewsApi.markReadCalls,
            "it has to stop at the cap, neither before nor after"
        )
    }

    @Test
    fun pushPendingChanges_noPending_returnsZero() = runTest {
        val result = syncManager.pushPendingChanges(testAccountId)
        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrNull())
    }

    @Test
    fun pushPendingChanges_pendingRead_callsApiAndMarksSync() = runTest {
        // Given: items pending read sync
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ),
            createTestItemEntity(id = 2, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )

        // When
        val result = syncManager.pushPendingChanges(testAccountId)

        // Then
        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull())
        assertEquals(listOf(1L, 2L), fakeNewsApi.markedReadIds)
        assertEquals(listOf(1L, 2L), fakeItemDao.syncStatusUpdatedIds)
    }

    @Test
    fun pushPendingChanges_pendingUnread_callsApiAndMarksSync() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 3, readSyncStatus = NewsReadSyncStatus.PENDING_UNREAD)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())
        assertEquals(listOf(3L), fakeNewsApi.markedUnreadIds)
    }

    @Test
    fun pushPendingChanges_pendingStar_callsApiAndMarksSync() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 4, starSyncStatus = NewsStarSyncStatus.PENDING_STAR)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())
        assertEquals(listOf(4L), fakeNewsApi.markedStarredIds)
    }

    @Test
    fun pushPendingChanges_pendingUnstar_callsApiAndMarksSync() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 5, starSyncStatus = NewsStarSyncStatus.PENDING_UNSTAR)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())
        assertEquals(listOf(5L), fakeNewsApi.markedUnstarredIds)
    }

    @Test
    fun pushPendingChanges_mixedPending_pushesAll() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ),
            createTestItemEntity(id = 2, readSyncStatus = NewsReadSyncStatus.PENDING_UNREAD),
            createTestItemEntity(id = 3, starSyncStatus = NewsStarSyncStatus.PENDING_STAR),
            createTestItemEntity(id = 4, starSyncStatus = NewsStarSyncStatus.PENDING_UNSTAR)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(4, result.getOrNull())
    }

    // ==================== The user's tap does not give up ====================

    @Test
    fun pushPendingChanges_waitForInFlight_waitsForTheInFlightPush() = runTest {
        // With the background push inside the API, a second push without the flag gives up at once (`tryLock`)
        // and returns success(0): the user taps the button and nothing uploads. With `waitForInFlight` it waits
        // in line.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        val gate = CompletableDeferred<Unit>()
        fakeNewsApi.markReadGate = gate

        val inFlight = async { syncManager.pushPendingChanges(testAccountId) }
        runCurrent()

        val givesUp = async { syncManager.pushPendingChanges(testAccountId) }
        runCurrent()
        assertTrue(
            givesUp.isCompleted,
            "the background push finds the lock and returns without doing anything"
        )
        assertEquals(0, givesUp.await().getOrNull())

        val waits = async { syncManager.pushPendingChanges(testAccountId, waitForInFlight = true) }
        runCurrent()
        assertFalse(
            waits.isCompleted,
            "the user's push has to wait its turn, not give up"
        )

        fakeNewsApi.markReadGate = null
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(inFlight.await().isSuccess)
        assertTrue(waits.await().isSuccess, "and in the end it really runs")
    }

    @Test
    fun pushPendingChanges_apiFails_returnsFailure() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        fakeNewsApi.shouldFail = true

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isFailure)
    }

    // ==================== Pull Tests ====================

    @Test
    fun pullUpdates_noLastModified_skipsItemPull() = runTest {
        fakeItemDao.maxLastModified = null

        val result = syncManager.pullUpdates(testAccountId)

        assertTrue(result.isSuccess)
        // Should not have called getUpdatedItems
        assertEquals(0, fakeNewsApi.getUpdatedItemsCallCount)
    }

    @Test
    fun pullUpdates_withLastModified_pullsDelta() = runTest {
        fakeItemDao.maxLastModified = 1000L
        fakeNewsApi.feedsResponse = NewsFeedResponseDTO(feeds = listOf(createTestFeedDTO(id = 1)))
        fakeNewsApi.updatedItemsResponse = NewsItemResponseDTO(
            items = listOf(
                createTestItemDTO(id = 10, lastModified = 2000L)
            )
        )

        val result = syncManager.pullUpdates(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, fakeNewsApi.getUpdatedItemsCallCount)
        assertEquals(1, fakeItemDao.upsertedItems.size)
    }

    @Test
    fun pullUpdates_refreshesFeedsAndFolders() = runTest {
        fakeItemDao.maxLastModified = 1000L
        fakeNewsApi.feedsResponse = NewsFeedResponseDTO(
            feeds = listOf(createTestFeedDTO(id = 1))
        )
        fakeNewsApi.foldersResponse = NewsFolderResponseDTO(
            folders = listOf(createTestFolderDTO(id = 1))
        )

        val result = syncManager.pullUpdates(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, fakeFeedDao.upsertedFeeds.size)
        assertEquals(1, fakeFolderDao.upsertedFolders.size)
    }

    // ==================== Full Sync Tests ====================

    @Test
    fun performFullSync_pushThenPull() = runTest {
        // Pending changes to push
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        fakeItemDao.maxLastModified = 1000L

        val result = syncManager.performFullSync(testAccountId)

        assertTrue(result.isSuccess)
        // Verify push happened
        assertEquals(listOf(1L), fakeNewsApi.markedReadIds)
        // Verify pull happened
        assertEquals(1, fakeNewsApi.getUpdatedItemsCallCount)
    }

    // ── Articles the server has purged ──

    private suspend fun syncWithUnread(local: Int, server: Int) {
        fakeItemDao.maxLastModified = 1L
        fakeItemDao.unreadCounts = listOf(FeedUnreadCount(feedId = 1, cnt = local))
        fakeNewsApi.feedsResponse = NewsFeedResponseDTO(feeds = listOf(createTestFeedDTO(1).copy(unreadCount = server)))
        syncManager.performFullSync(testAccountId).getOrThrow()
    }

    @Test
    fun `an article that arrives during the sync does not mark the oldest ones as read`() = runTest {
        // It is here and not in the counter, which was read before: seven against five. The server still has the
        // oldest one as unread, so nothing has been purged.
        fakeNewsApi.oldestUnreadResponse = NewsItemResponseDTO(items = listOf(createTestItemDTO(100)))

        syncWithUnread(local = 7, server = 5)

        assertEquals(listOf(1L to 100L), fakeItemDao.readBefore, "only what is older than that one")
    }

    @Test
    fun `with nothing unread on the server the whole feed is read here`() = runTest {
        syncWithUnread(local = 7, server = 0)

        assertEquals(listOf(1L to Long.MAX_VALUE), fakeItemDao.readBefore)
    }

    @Test
    fun `without knowing what the server has nothing is marked as read`() = runTest {
        fakeNewsApi.oldestUnreadResponse = null

        syncWithUnread(local = 7, server = 5)

        assertTrue(fakeItemDao.readBefore.isEmpty())
    }

    @Test
    fun `if the counters match the server is not asked`() = runTest {
        syncWithUnread(local = 5, server = 5)

        assertEquals(0, fakeNewsApi.oldestUnreadCalls)
    }

    @Test
    fun `whoever needs what has just changed waits for the running sync and does another`() = runTest {
        fakeItemDao.maxLastModified = 1L
        fakeNewsApi.getFeedsGate = CompletableDeferred()
        val running = launch { syncManager.performFullSync(testAccountId) }
        testScheduler.advanceUntilIdle()

        val skips = async { syncManager.performFullSync(testAccountId) }
        val waits = async { syncManager.performFullSync(testAccountId, waitForInFlight = true) }
        testScheduler.advanceUntilIdle()
        assertTrue(skips.isCompleted)
        assertFalse(waits.isCompleted)
        fakeNewsApi.getFeedsGate?.complete(Unit)
        joinAll(running, waits)

        assertEquals(2, fakeNewsApi.getUpdatedItemsCallCount)
    }

    @Test
    fun performFullSync_pushFails_stillPulls() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        fakeItemDao.maxLastModified = 1000L
        fakeNewsApi.shouldFailOnMarkRead = true

        val result = syncManager.performFullSync(testAccountId)

        // Pull should still succeed even if push failed
        assertTrue(result.isSuccess)
        assertEquals(1, fakeNewsApi.getUpdatedItemsCallCount)
    }

    // ==================== Test Helpers ====================

    private fun createTestItemEntity(
        id: Long,
        readSyncStatus: NewsReadSyncStatus = NewsReadSyncStatus.SYNCED,
        starSyncStatus: NewsStarSyncStatus = NewsStarSyncStatus.SYNCED
    ) = NewsItemEntity(
        id = id,
        guid = "guid-$id",
        guidHash = "hash-$id",
        url = "https://example.com/$id",
        title = "Item $id",
        author = "Author",
        pubDate = 1000L,
        body = "<p>Body</p>",
        enclosureMime = null,
        enclosureLink = null,
        mediaThumbnail = null,
        mediaDescription = null,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = 1000L,
        fingerprint = "fp-$id",
        rtl = false,
        accountId = testAccountId,
        readSyncStatus = readSyncStatus,
        starSyncStatus = starSyncStatus
    )

    private fun createTestItemDTO(id: Long, lastModified: Long = 1000L) = NewsItemDTO(
        id = id,
        guid = "guid-$id",
        guidHash = "hash-$id",
        url = "https://example.com/$id",
        title = "Item $id",
        author = "Author",
        pubDate = 1000L,
        body = "<p>Body</p>",
        enclosureMime = null,
        enclosureLink = null,
        mediaThumbnail = null,
        mediaDescription = null,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = lastModified,
        fingerprint = "fp-$id",
        rtl = false
    )

    private fun createTestFeedDTO(id: Long) = NewsFeedDTO(
        id = id,
        url = "https://feed.example.com/$id",
        title = "Feed $id",
        faviconLink = null,
        added = 1000L,
        folderId = null,
        unreadCount = 5,
        ordering = 0,
        link = null,
        pinned = false,
        updateErrorCount = 0,
        lastUpdateError = null
    )

    private fun createTestFolderDTO(id: Long) = NewsFolderDTO(
        id = id,
        name = "Folder $id"
    )
}

// ==================== Fake Implementations ====================

class FakeNewsApi : NewsApi {
    var shouldFail = false
    var shouldFailOnMarkRead = false
    var getUpdatedItemsCallCount = 0
    var markedReadIds = mutableListOf<Long>()
    var markedUnreadIds = mutableListOf<Long>()
    var markedStarredIds = mutableListOf<Long>()
    var markedUnstarredIds = mutableListOf<Long>()
    var updatedItemsResponse = NewsItemResponseDTO(items = emptyList())
    var feedsResponse = NewsFeedResponseDTO(feeds = emptyList())
    var foldersResponse = NewsFolderResponseDTO(folders = emptyList())

    override suspend fun getFolders() = foldersResponse
    override suspend fun createFolder(name: String) = NewsFolderResponseDTO(folders = emptyList())
    override suspend fun deleteFolder(folderId: Long) {}
    override suspend fun renameFolder(folderId: Long, name: String) {}

    override suspend fun getFeeds(): NewsFeedResponseDTO {
        getFeedsGate?.await()
        return feedsResponse
    }
    override suspend fun createFeed(url: String, folderId: Long?) = NewsFeedResponseDTO(feeds = emptyList())
    override suspend fun deleteFeed(feedId: Long) {}
    override suspend fun moveFeed(feedId: Long, folderId: Long?) {}
    override suspend fun renameFeed(feedId: Long, feedTitle: String) {}

    /** The real starred list of the server (`type = 2`). `null` = the request fails. */
    var starredItemsResponse: NewsItemResponseDTO? = NewsItemResponseDTO(items = emptyList())
    var getStarredItemsCalls = 0

    /** The oldest unread article of a feed, on the server. `null` = the request fails. */
    var oldestUnreadResponse: NewsItemResponseDTO? = NewsItemResponseDTO(items = emptyList())
    var oldestUnreadCalls = 0
    var getFeedsGate: CompletableDeferred<Unit>? = null
    override suspend fun getItems(batchSize: Int, offset: Long, type: Int, id: Long, getRead: Boolean, oldestFirst: Boolean): NewsItemResponseDTO {
        if (type == 0 && batchSize == 1 && oldestFirst && !getRead) {
            oldestUnreadCalls++
            return oldestUnreadResponse ?: throw Exception("The server does not respond")
        }
        if (type != 2) return NewsItemResponseDTO(items = emptyList())
        getStarredItemsCalls++
        return starredItemsResponse ?: throw Exception("The server does not respond")
    }
    override suspend fun getUpdatedItems(lastModified: Long, type: Int, id: Long): NewsItemResponseDTO {
        getUpdatedItemsCallCount++
        return updatedItemsResponse
    }

    /** Hook to simulate more queue arriving while the push is uploading. */
    var onMarkRead: (() -> Unit)? = null

    /** Keeps the push **inside** the API until the test opens the gate. */
    var markReadGate: CompletableDeferred<Unit>? = null
    var markReadCalls = 0
    override suspend fun markMultipleItemsRead(itemIds: List<Long>) {
        if (shouldFail || shouldFailOnMarkRead) throw Exception("API failure")
        markReadCalls++
        markedReadIds.addAll(itemIds)
        onMarkRead?.invoke()
        markReadGate?.await()
    }
    override suspend fun markMultipleItemsUnread(itemIds: List<Long>) {
        if (shouldFail) throw Exception("API failure")
        markedUnreadIds.addAll(itemIds)
    }

    override suspend fun markMultipleItemsStarred(itemIds: List<Long>) {
        if (shouldFail) throw Exception("API failure")
        markedStarredIds.addAll(itemIds)
    }
    override suspend fun markMultipleItemsUnstarred(itemIds: List<Long>) {
        if (shouldFail) throw Exception("API failure")
        markedUnstarredIds.addAll(itemIds)
    }
}

class FakeNewsItemDao : NewsItemDao {
    var pendingSyncItems = listOf<NewsItemEntity>()
    var maxLastModified: Long? = null
    var upsertedItems = mutableListOf<NewsItemEntity>()
    var syncStatusUpdatedIds = mutableListOf<Long>()

    override fun observeAllItems(accountId: String) = flowOf(emptyList<NewsItemEntity>())
    override fun observeUnreadItems(accountId: String) = flowOf(emptyList<NewsItemEntity>())
    override fun observeStarredItems(accountId: String) = flowOf(emptyList<NewsItemEntity>())
    override fun observeItemsByFeed(accountId: String, feedId: Long) = flowOf(emptyList<NewsItemEntity>())
    override fun observeItemsByFolder(accountId: String, folderId: Long) = flowOf(emptyList<NewsItemEntity>())
    override suspend fun getItemById(itemId: Long, accountId: String): NewsItemEntity? = null
    override suspend fun upsertItems(items: List<NewsItemEntity>) { upsertedItems.addAll(items) }
    override suspend fun updateReadStatus(itemId: Long, unread: Boolean, syncStatus: NewsReadSyncStatus) {}
    override suspend fun updateStarredStatus(itemId: Long, starred: Boolean, syncStatus: NewsStarSyncStatus) {}
    override suspend fun updateMultipleReadStatus(itemIds: List<Long>, unread: Boolean, syncStatus: NewsReadSyncStatus) {}

    /**
     * Compare-and-set. It only becomes SYNCED if the row **is still** in the state that was
     * uploaded; if the user touched it while the request was in flight, it stays pending. The fake
     * has to model it or the tests would not see the difference.
     *
     * Each axis has its own column, so uploading "read" does not touch the pending star.
     */
    val syncedGuarded = mutableListOf<Pair<List<Long>, Enum<*>>>()

    /** The compare-and-set never gets to apply (the user touches the row at the same time). */
    var casNeverApplies = false

    override suspend fun markReadSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsReadSyncStatus,
        newStatus: NewsReadSyncStatus
    ) {
        syncedGuarded.add(itemIds to expected)
        if (casNeverApplies) return
        val affected = itemIds.filter { id ->
            pendingSyncItems.firstOrNull { it.id == id }?.readSyncStatus == expected
        }
        syncStatusUpdatedIds.addAll(affected)
        // The row is no longer really pending. Without this, `getPendingSyncItems` would keep
        // returning it and the drain could not tell "queue remains" from "no queue".
        pendingSyncItems = pendingSyncItems.map {
            if (it.id in affected) it.copy(readSyncStatus = newStatus) else it
        }
    }

    override suspend fun markStarSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsStarSyncStatus,
        newStatus: NewsStarSyncStatus
    ) {
        syncedGuarded.add(itemIds to expected)
        val affected = itemIds.filter { id ->
            pendingSyncItems.firstOrNull { it.id == id }?.starSyncStatus == expected
        }
        syncStatusUpdatedIds.addAll(affected)
        pendingSyncItems = pendingSyncItems.map {
            if (it.id in affected) it.copy(starSyncStatus = newStatus) else it
        }
    }
    override suspend fun getMaxLastModified(accountId: String): Long? = maxLastModified
    override suspend fun hasItems(accountId: String) = true
    override suspend fun getPendingSyncItems(accountId: String): List<NewsItemMarks> =
        pendingSyncItems.filter {
            it.readSyncStatus != NewsReadSyncStatus.SYNCED || it.starSyncStatus != NewsStarSyncStatus.SYNCED
        }.map { NewsItemMarks(it.id, it.unread, it.starred, it.readSyncStatus, it.starSyncStatus) }

    override suspend fun getPendingAmong(itemIds: List<Long>) =
        getPendingSyncItems("").filter { it.id in itemIds }
    override fun observePendingSyncCount(accountId: String): Flow<Int> = flowOf(pendingSyncItems.size)

    override fun observeStarredCount(accountId: String): Flow<Int> = flowOf(0)

    override suspend fun markAllAsRead(accountId: String, newestItemId: Long, syncStatus: NewsReadSyncStatus) {}
    override suspend fun markFeedAsRead(accountId: String, feedId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus) {}
    override suspend fun markFolderAsRead(accountId: String, folderId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus) {}
    var unreadCounts = listOf<FeedUnreadCount>()
    override suspend fun getUnreadCountByFeed(accountId: String): List<FeedUnreadCount> = unreadCounts
    /** Feed and id below which its articles were marked as read. */
    val readBefore = mutableListOf<Pair<Long, Long>>()
    override suspend fun markFeedReadBefore(accountId: String, feedId: Long, oldestId: Long) {
        readBefore += feedId to oldestId
    }
    override suspend fun getStoredIds(accountId: String, itemIds: List<Long>): List<Long> = itemIds
    /** Ids marked with an exact scope. */
    val readByExactIds = mutableListOf<Long>()
    override suspend fun markPendingRead(
        accountId: String,
        itemIds: List<Long>,
        syncStatus: NewsReadSyncStatus
    ) {
        readByExactIds += itemIds
    }
    /** SYNCED starred items the phone has, and which ones ended up losing their star. */
    var localStarredIds = listOf<Long>()
    val unstarred = mutableListOf<Long>()

    override suspend fun getStarredSyncedItemIds(accountId: String): List<Long> = localStarredIds
    override suspend fun unstarItems(itemIds: List<Long>) { unstarred.addAll(itemIds) }
    override suspend fun deleteAll() {}
}

class FakeNewsFeedDao : NewsFeedDao {
    /** The feeds of a deleted folder are moved to the root, they do not stay orphaned. */
    val movedToRoot = mutableListOf<Long>()
    override suspend fun moveFeedsToRoot(accountId: String, folderId: Long) {
        movedToRoot.add(folderId)
    }

    var upsertedFeeds = mutableListOf<NewsFeedEntity>()

    override fun observeFeeds(accountId: String) = flowOf(emptyList<NewsFeedEntity>())

    override suspend fun getFeeds(accountId: String): List<NewsFeedEntity> = emptyList()
    override suspend fun upsertFeeds(feeds: List<NewsFeedEntity>) { upsertedFeeds.addAll(feeds) }
    override suspend fun deleteRemovedFeeds(accountId: String, serverIds: List<Long>) {}
    override suspend fun deleteAll() {}
}

class FakeNewsFolderDao : NewsFolderDao {
    var upsertedFolders = mutableListOf<NewsFolderEntity>()

    override fun observeFolders(accountId: String) = flowOf(emptyList<NewsFolderEntity>())
    override suspend fun getFolders(accountId: String): List<NewsFolderEntity> = emptyList()
    override suspend fun upsertFolders(folders: List<NewsFolderEntity>) { upsertedFolders.addAll(folders) }
    override suspend fun deleteRemovedFolders(accountId: String, serverIds: List<Long>) {}
    override suspend fun deleteAll() {}
}
