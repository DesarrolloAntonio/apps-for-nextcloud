package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.dao.FeedUnreadCount
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.model.response.news.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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
            newsFolderDao = fakeFolderDao
        )
    }

    // ==================== Push Tests ====================

    @Test
    fun `el push no pisa un cambio hecho mientras subia`() = runTest {
        // DATA-15: entre leer los pendientes, llamar al servidor y marcar SYNCED hay una ventana.
        // Si el usuario vuelve a tocar el artículo ahí dentro, el marcado a ciegas se llevaba su
        // cambio nuevo por delante: nunca subía y al siguiente pull el servidor lo revertía.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1).copy(syncStatus = NewsSyncStatus.PENDING_READ)
        )

        syncManager.pushPendingChanges(testAccountId)

        // Se marca con guardia, no a ciegas: sólo pasa a SYNCED si sigue en PENDING_READ.
        assertTrue(
            fakeItemDao.syncedGuarded.any { (ids, expected) ->
                ids == listOf(1L) && expected == NewsSyncStatus.PENDING_READ
            },
            "el marcado a SYNCED tiene que ir condicionado al estado que se subió"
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
            createTestItemEntity(id = 1, syncStatus = NewsSyncStatus.PENDING_READ),
            createTestItemEntity(id = 2, syncStatus = NewsSyncStatus.PENDING_READ)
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
            createTestItemEntity(id = 3, syncStatus = NewsSyncStatus.PENDING_UNREAD)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())
        assertEquals(listOf(3L), fakeNewsApi.markedUnreadIds)
    }

    @Test
    fun pushPendingChanges_pendingStar_callsApiAndMarksSync() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 4, syncStatus = NewsSyncStatus.PENDING_STAR)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())
        assertEquals(listOf(4L), fakeNewsApi.markedStarredIds)
    }

    @Test
    fun pushPendingChanges_pendingUnstar_callsApiAndMarksSync() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 5, syncStatus = NewsSyncStatus.PENDING_UNSTAR)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())
        assertEquals(listOf(5L), fakeNewsApi.markedUnstarredIds)
    }

    @Test
    fun pushPendingChanges_mixedPending_pushesAll() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, syncStatus = NewsSyncStatus.PENDING_READ),
            createTestItemEntity(id = 2, syncStatus = NewsSyncStatus.PENDING_UNREAD),
            createTestItemEntity(id = 3, syncStatus = NewsSyncStatus.PENDING_STAR),
            createTestItemEntity(id = 4, syncStatus = NewsSyncStatus.PENDING_UNSTAR)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(4, result.getOrNull())
    }

    @Test
    fun pushPendingChanges_apiFails_returnsFailure() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, syncStatus = NewsSyncStatus.PENDING_READ)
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
            createTestItemEntity(id = 1, syncStatus = NewsSyncStatus.PENDING_READ)
        )
        fakeItemDao.maxLastModified = 1000L

        val result = syncManager.performFullSync(testAccountId)

        assertTrue(result.isSuccess)
        // Verify push happened
        assertEquals(listOf(1L), fakeNewsApi.markedReadIds)
        // Verify pull happened
        assertEquals(1, fakeNewsApi.getUpdatedItemsCallCount)
    }

    @Test
    fun performFullSync_pushFails_stillPulls() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, syncStatus = NewsSyncStatus.PENDING_READ)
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
        syncStatus: NewsSyncStatus = NewsSyncStatus.SYNCED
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
        syncStatus = syncStatus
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
    override suspend fun markFolderRead(folderId: Long, newestItemId: Long) {}
    override suspend fun getFeeds() = feedsResponse
    override suspend fun createFeed(url: String, folderId: Long?) = NewsFeedResponseDTO(feeds = emptyList())
    override suspend fun deleteFeed(feedId: Long) {}
    override suspend fun moveFeed(feedId: Long, folderId: Long?) {}
    override suspend fun renameFeed(feedId: Long, feedTitle: String) {}
    override suspend fun markFeedRead(feedId: Long, newestItemId: Long) {}
    override suspend fun getItems(batchSize: Int, offset: Long, type: Int, id: Long, getRead: Boolean, oldestFirst: Boolean) =
        NewsItemResponseDTO(items = emptyList())
    override suspend fun getUpdatedItems(lastModified: Long, type: Int, id: Long): NewsItemResponseDTO {
        getUpdatedItemsCallCount++
        return updatedItemsResponse
    }
    override suspend fun markItemRead(itemId: Long) {}
    override suspend fun markItemUnread(itemId: Long) {}
    override suspend fun markMultipleItemsRead(itemIds: List<Long>) {
        if (shouldFail || shouldFailOnMarkRead) throw Exception("API failure")
        markedReadIds.addAll(itemIds)
    }
    override suspend fun markMultipleItemsUnread(itemIds: List<Long>) {
        if (shouldFail) throw Exception("API failure")
        markedUnreadIds.addAll(itemIds)
    }
    override suspend fun markItemStarred(itemId: Long) {}
    override suspend fun markItemUnstarred(itemId: Long) {}
    override suspend fun markMultipleItemsStarred(itemIds: List<Long>) {
        if (shouldFail) throw Exception("API failure")
        markedStarredIds.addAll(itemIds)
    }
    override suspend fun markMultipleItemsUnstarred(itemIds: List<Long>) {
        if (shouldFail) throw Exception("API failure")
        markedUnstarredIds.addAll(itemIds)
    }
    override suspend fun markAllItemsRead(newestItemId: Long) {}
    override suspend fun getVersion() = NewsVersionDTO(version = "1.0")
    override suspend fun getStatus() = NewsStatusDTO(
        version = "1.0",
        warnings = NewsWarningsDTO(improperlyConfiguredCron = false, incorrectDbCharset = false)
    )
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
    override suspend fun updateReadStatus(itemId: Long, unread: Boolean, syncStatus: NewsSyncStatus) {}
    override suspend fun updateStarredStatus(itemId: Long, starred: Boolean, syncStatus: NewsSyncStatus) {}
    override suspend fun updateMultipleReadStatus(itemIds: List<Long>, unread: Boolean, syncStatus: NewsSyncStatus) {}
    override suspend fun updateMultipleStarredStatus(itemIds: List<Long>, starred: Boolean, syncStatus: NewsSyncStatus) {}
    override suspend fun updateSyncStatus(itemIds: List<Long>, syncStatus: NewsSyncStatus) {
        syncStatusUpdatedIds.addAll(itemIds)
    }

    /**
     * DATA-15: compare-and-set. Sólo pasa a SYNCED si la fila **sigue** en el estado que se subió;
     * si el usuario la tocó mientras volaba la petición, se queda pendiente. El fake tiene que
     * modelarlo o los tests no verían la diferencia.
     */
    val syncedGuarded = mutableListOf<Pair<List<Long>, NewsSyncStatus>>()
    override suspend fun markSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsSyncStatus,
        newStatus: NewsSyncStatus
    ) {
        syncedGuarded.add(itemIds to expected)
        val stillExpected = itemIds.filter { id ->
            pendingSyncItems.firstOrNull { it.id == id }?.syncStatus == expected
        }
        syncStatusUpdatedIds.addAll(stillExpected)
    }
    override suspend fun getMaxLastModified(accountId: String): Long? = maxLastModified
    override suspend fun getPendingSyncItems(accountId: String): List<NewsItemEntity> = pendingSyncItems
    override fun observePendingSyncCount(accountId: String): Flow<Int> = flowOf(pendingSyncItems.size)
    override fun observeUnreadCount(accountId: String): Flow<Int> = flowOf(0)
    override fun observeStarredCount(accountId: String): Flow<Int> = flowOf(0)
    override fun observeUnreadCountByFeed(accountId: String, feedId: Long): Flow<Int> = flowOf(0)
    override suspend fun markAllAsRead(accountId: String, newestItemId: Long, syncStatus: NewsSyncStatus) {}
    override suspend fun markFeedAsRead(accountId: String, feedId: Long, newestItemId: Long, syncStatus: NewsSyncStatus) {}
    override suspend fun markFolderAsRead(accountId: String, folderId: Long, newestItemId: Long, syncStatus: NewsSyncStatus) {}
    override suspend fun getUnreadCountByFeed(accountId: String): List<FeedUnreadCount> = emptyList()
    override suspend fun getUnreadSyncedItemIds(accountId: String, feedId: Long): List<Long> = emptyList()
    override suspend fun markItemsAsRead(itemIds: List<Long>) {}
    override suspend fun getSyncedStarredCount(accountId: String): Int = 0
    override suspend fun getStarredSyncedItemIds(accountId: String): List<Long> = emptyList()
    override suspend fun unstarItems(itemIds: List<Long>) {}
    override suspend fun deleteAll() {}
    override suspend fun deleteAllForAccount(accountId: String) {}
}

class FakeNewsFeedDao : NewsFeedDao {
    /** DATA-33: los feeds de una carpeta borrada se mueven a la raíz, no se quedan huérfanos. */
    val movedToRoot = mutableListOf<Long>()
    override suspend fun moveFeedsToRoot(accountId: String, folderId: Long) {
        movedToRoot.add(folderId)
    }

    var upsertedFeeds = mutableListOf<NewsFeedEntity>()

    override fun observeFeeds(accountId: String) = flowOf(emptyList<NewsFeedEntity>())
    override fun observeFeedsByFolder(accountId: String, folderId: Long) = flowOf(emptyList<NewsFeedEntity>())
    override suspend fun getFeeds(accountId: String): List<NewsFeedEntity> = emptyList()
    override suspend fun upsertFeeds(feeds: List<NewsFeedEntity>) { upsertedFeeds.addAll(feeds) }
    override suspend fun deleteRemovedFeeds(accountId: String, serverIds: List<Long>) {}
    override suspend fun deleteAll() {}
    override suspend fun deleteAllForAccount(accountId: String) {}
}

class FakeNewsFolderDao : NewsFolderDao {
    var upsertedFolders = mutableListOf<NewsFolderEntity>()

    override fun observeFolders(accountId: String) = flowOf(emptyList<NewsFolderEntity>())
    override suspend fun getFolders(accountId: String): List<NewsFolderEntity> = emptyList()
    override suspend fun upsertFolders(folders: List<NewsFolderEntity>) { upsertedFolders.addAll(folders) }
    override suspend fun deleteRemovedFolders(accountId: String, serverIds: List<Long>) {}
    override suspend fun deleteAll() {}
    override suspend fun deleteAllForAccount(accountId: String) {}
}
