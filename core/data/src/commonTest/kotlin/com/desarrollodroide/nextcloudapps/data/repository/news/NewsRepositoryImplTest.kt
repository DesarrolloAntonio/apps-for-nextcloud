package com.desarrollodroide.nextcloudapps.data.repository.news

import com.desarrollodroide.nextcloudapps.data.database.dao.FeedUnreadCount
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.model.response.news.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewsRepositoryImplTest {

    private lateinit var fakeNewsApi: FakeNewsApi
    private lateinit var fakeItemDao: FakeNewsItemDao
    private lateinit var fakeFeedDao: FakeNewsFeedDao
    private lateinit var fakeFolderDao: FakeNewsFolderDao
    private lateinit var repository: NewsRepositoryImpl

    private val testAccount = NextcloudAccount(
        id = "test-id",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        appPassword = "pass",
        displayName = "Test User"
    )

    @BeforeTest
    fun setup() {
        fakeNewsApi = FakeNewsApi()
        fakeItemDao = FakeNewsItemDao()
        fakeFeedDao = FakeNewsFeedDao()
        fakeFolderDao = FakeNewsFolderDao()
        repository = NewsRepositoryImpl(
            newsApi = fakeNewsApi,
            newsItemDao = fakeItemDao,
            newsFeedDao = fakeFeedDao,
            newsFolderDao = fakeFolderDao
        )
    }

    // ==================== getFolders ====================

    @Test
    fun getFolders_success_returnsMappedFolders() = runTest {
        fakeFolderDao.foldersToReturn = listOf(
            createTestFolderEntity(id = 1, name = "Tech"),
            createTestFolderEntity(id = 2, name = "News")
        )

        val result = repository.getFolders(testAccount)

        assertTrue(result.isSuccess)
        val folders = result.getOrThrow()
        assertEquals(2, folders.size)
        assertEquals(1L, folders[0].id)
        assertEquals("Tech", folders[0].name)
        assertEquals(2L, folders[1].id)
        assertEquals("News", folders[1].name)
    }

    @Test
    fun getFolders_daoThrows_returnsFailure() = runTest {
        fakeFolderDao.shouldThrow = true

        val result = repository.getFolders(testAccount)

        assertTrue(result.isFailure)
    }

    // ==================== getFeeds ====================

    @Test
    fun getFeeds_success_returnsMappedFeeds() = runTest {
        fakeFeedDao.feedsToReturn = listOf(
            createTestFeedEntity(id = 1, title = "Ars Technica"),
            createTestFeedEntity(id = 2, title = "Hacker News")
        )

        val result = repository.getFeeds(testAccount)

        assertTrue(result.isSuccess)
        val feeds = result.getOrThrow()
        assertEquals(2, feeds.size)
        assertEquals(1L, feeds[0].id)
        assertEquals("Ars Technica", feeds[0].title)
        assertEquals(2L, feeds[1].id)
        assertEquals("Hacker News", feeds[1].title)
    }

    // ==================== createFolder ====================

    @Test
    fun createFolder_success_callsApiAndSavesToDao() = runTest {
        fakeNewsApi.createFolderResponse = NewsFolderResponseDTO(
            folders = listOf(NewsFolderDTO(id = 10, name = "New Folder"))
        )

        val result = repository.createFolder(testAccount, "New Folder")

        assertTrue(result.isSuccess)
        val folder = result.getOrThrow()
        assertEquals(10L, folder.id)
        assertEquals("New Folder", folder.name)
        // Verify API was called
        assertEquals("New Folder", fakeNewsApi.createFolderCalledWith)
        // Verify dao was updated
        assertEquals(1, fakeFolderDao.upsertedFolders.size)
        assertEquals(10L, fakeFolderDao.upsertedFolders[0].id)
    }

    // ==================== createFeed ====================

    @Test
    fun createFeed_success_callsApiAndSavesToDao() = runTest {
        fakeNewsApi.createFeedResponse = NewsFeedResponseDTO(
            feeds = listOf(
                NewsFeedDTO(
                    id = 20, url = "https://feed.example.com", title = "Example Feed",
                    faviconLink = null, added = 1000L, folderId = null,
                    unreadCount = 0, ordering = 0, link = null,
                    pinned = false, updateErrorCount = 0, lastUpdateError = null
                )
            )
        )

        val result = repository.createFeed(testAccount, "https://feed.example.com", null)

        assertTrue(result.isSuccess)
        val feed = result.getOrThrow()
        assertEquals(20L, feed.id)
        assertEquals("Example Feed", feed.title)
        // Verify API was called
        assertEquals("https://feed.example.com", fakeNewsApi.createFeedCalledWithUrl)
        // Verify dao was updated
        assertEquals(1, fakeFeedDao.upsertedFeeds.size)
        assertEquals(20L, fakeFeedDao.upsertedFeeds[0].id)
    }

    // ==================== deleteFeed ====================

    @Test
    fun deleteFeed_success_callsApiAndRemovesFromDao() = runTest {
        fakeFeedDao.feedsToReturn = listOf(
            createTestFeedEntity(id = 1, title = "Keep"),
            createTestFeedEntity(id = 2, title = "Delete Me")
        )

        val result = repository.deleteFeed(testAccount, feedId = 2)

        assertTrue(result.isSuccess)
        // Verify API was called
        assertEquals(2L, fakeNewsApi.deleteFeedCalledWith)
        // Verify dao deleteRemovedFeeds was called with remaining IDs (excluding deleted)
        assertEquals(1, fakeFeedDao.deleteRemovedFeedsCalls.size)
        assertEquals(listOf(1L), fakeFeedDao.deleteRemovedFeedsCalls[0])
    }

    // ==================== markItemRead ====================

    @Test
    fun markItemRead_updatesLocalDaoWithPendingStatus() = runTest {
        val result = repository.markItemRead(testAccount, itemId = 42)

        assertTrue(result.isSuccess)
        // Verify dao was called with correct params
        assertEquals(1, fakeItemDao.updateReadStatusCalls.size)
        val call = fakeItemDao.updateReadStatusCalls[0]
        assertEquals(42L, call.itemId)
        assertEquals(false, call.unread)
        assertEquals(NewsReadSyncStatus.PENDING_READ, call.syncStatus)
    }

    // ==================== markItemStarred ====================

    @Test
    fun markItemStarred_updatesLocalDaoWithPendingStatus() = runTest {
        val result = repository.markItemStarred(testAccount, itemId = 99)

        assertTrue(result.isSuccess)
        // Verify dao was called with correct params
        assertEquals(1, fakeItemDao.updateStarredStatusCalls.size)
        val call = fakeItemDao.updateStarredStatusCalls[0]
        assertEquals(99L, call.itemId)
        assertEquals(true, call.starred)
        assertEquals(NewsStarSyncStatus.PENDING_STAR, call.syncStatus)
    }

    // ==================== performInitialSync ====================

    @Test
    fun performInitialSync_success_savesFoldersAndFeedsAndItems() = runTest {
        fakeNewsApi.foldersResponse = NewsFolderResponseDTO(
            folders = listOf(NewsFolderDTO(id = 1, name = "Folder 1"))
        )
        fakeNewsApi.feedsResponse = NewsFeedResponseDTO(
            feeds = listOf(
                NewsFeedDTO(
                    id = 1, url = "https://feed.com", title = "Feed 1",
                    faviconLink = null, added = 1000L, folderId = 1,
                    unreadCount = 5, ordering = 0, link = null,
                    pinned = false, updateErrorCount = 0, lastUpdateError = null
                )
            )
        )
        fakeNewsApi.getItemsResponses = listOf(
            NewsItemResponseDTO(items = listOf(
                createTestItemDTO(id = 10),
                createTestItemDTO(id = 11)
            )),
            NewsItemResponseDTO(items = emptyList()) // End pagination
        )

        val progressValues = mutableListOf<Int>()
        val result = repository.performInitialSync(testAccount) { progressValues.add(it) }

        assertTrue(result.isSuccess)
        // Verify folders saved
        assertEquals(1, fakeFolderDao.upsertedFolders.size)
        assertEquals("Folder 1", fakeFolderDao.upsertedFolders[0].name)
        // Verify feeds saved
        assertEquals(1, fakeFeedDao.upsertedFeeds.size)
        assertEquals("Feed 1", fakeFeedDao.upsertedFeeds[0].title)
        // Verify items saved
        assertTrue(fakeItemDao.upsertedItems.isNotEmpty())
        // Verify progress callback was invoked
        assertTrue(progressValues.contains(0))
    }

    @Test
    fun performInitialSync_apiFailure_returnsError() = runTest {
        fakeNewsApi.shouldFail = true

        val result = repository.performInitialSync(testAccount)

        assertTrue(result.isFailure)
    }

    // ==================== fetchOlderItems ====================

    @Test
    fun fetchOlderItems_afterACutFirstSync_pagesOnFromTheOldestStoredItem() = runTest {
        // The first sync was cut with article 1000 as the oldest one stored.
        fakeItemDao.minItemId = 1000
        fakeNewsApi.getItemsResponses = listOf(
            NewsItemResponseDTO(items = (999L downTo 800L).map { createTestItemDTO(id = it) }),
            NewsItemResponseDTO(items = (799L downTo 750L).map { createTestItemDTO(id = it) })
        )

        val result = repository.fetchOlderItems(testAccount)

        assertEquals(250, result.getOrNull())
        assertEquals(250, fakeItemDao.upsertedItems.size)
        assertEquals(listOf(1000L, 800L), fakeNewsApi.getItemsOffsets)
    }

    @Test
    fun fetchOlderItems_whenTheFirstSyncWasComplete_asksOnceAndSavesNothing() = runTest {
        // The pair: with a complete download, all it costs is one request that comes back empty.
        fakeItemDao.minItemId = 500
        fakeNewsApi.getItemsResponses = listOf(NewsItemResponseDTO(items = emptyList()))

        val result = repository.fetchOlderItems(testAccount)

        assertEquals(0, result.getOrNull())
        assertEquals(listOf(500L), fakeNewsApi.getItemsOffsets)
        assertTrue(fakeItemDao.upsertedItems.isEmpty())
    }

    /**
     * The first sync was cut AFTER saving the feeds and BEFORE the first article. The ViewModel only
     * repeats the initial sync if there are no feeds either, so this was the only thing that could
     * complete it — and with zero articles it did nothing: News stayed empty forever (seen on the
     * emulator: 13 feeds, 0 articles).
     */
    @Test
    fun fetchOlderItems_withNothingStored_pagesFromTheNewest() = runTest {
        fakeItemDao.minItemId = null
        fakeNewsApi.getItemsResponses = listOf(
            NewsItemResponseDTO(items = (300L downTo 101L).map { createTestItemDTO(id = it) }),
            NewsItemResponseDTO(items = (100L downTo 51L).map { createTestItemDTO(id = it) })
        )

        val result = repository.fetchOlderItems(testAccount)

        assertEquals(250, result.getOrNull())
        assertEquals(listOf(0L, 101L), fakeNewsApi.getItemsOffsets)
    }

    // ==================== getVersion ====================

    @Test
    fun getVersion_success_returnsVersionString() = runTest {
        fakeNewsApi.versionResponse = NewsVersionDTO(version = "15.3.0")

        val result = repository.getVersion(testAccount)

        assertTrue(result.isSuccess)
        assertEquals("15.3.0", result.getOrThrow())
    }

    // ==================== clearLocalCache ====================

    @Test
    fun clearLocalCache_deletesAllDaos() = runTest {
        repository.clearLocalCache()

        assertTrue(fakeItemDao.deleteAllCalled)
        assertTrue(fakeFeedDao.deleteAllCalled)
        assertTrue(fakeFolderDao.deleteAllCalled)
    }

    // ==================== Test Helpers ====================

    private fun createTestFolderEntity(id: Long, name: String = "Folder $id") =
        NewsFolderEntity(id = id, name = name, accountId = testAccount.id)

    private fun createTestFeedEntity(id: Long, title: String = "Feed $id") =
        NewsFeedEntity(
            id = id, url = "https://feed.example.com/$id", title = title,
            faviconLink = null, added = 1000L, folderId = null,
            unreadCount = 5, ordering = 0, link = null,
            pinned = false, updateErrorCount = 0, lastUpdateError = null,
            accountId = testAccount.id
        )

    private fun createTestItemDTO(id: Long) = NewsItemDTO(
        id = id, guid = "guid-$id", guidHash = "hash-$id",
        url = "https://example.com/$id", title = "Item $id",
        author = "Author", pubDate = 1000L, body = "<p>Body</p>",
        enclosureMime = null, enclosureLink = null,
        mediaThumbnail = null, mediaDescription = null,
        feedId = 1L, unread = true, starred = false,
        lastModified = 1000L, fingerprint = "fp-$id", rtl = false
    )
}

// ==================== Fake Implementations ====================

private class FakeNewsApi : NewsApi {
    var shouldFail = false
    var foldersResponse = NewsFolderResponseDTO(folders = emptyList())
    var feedsResponse = NewsFeedResponseDTO(feeds = emptyList())
    var createFolderResponse = NewsFolderResponseDTO(folders = emptyList())
    var createFolderCalledWith: String? = null
    var createFeedResponse = NewsFeedResponseDTO(feeds = emptyList())
    var createFeedCalledWithUrl: String? = null
    var deleteFeedCalledWith: Long? = null
    var versionResponse = NewsVersionDTO(version = "1.0")
    var getItemsResponses = listOf(NewsItemResponseDTO(items = emptyList()))
    private var getItemsCallIndex = 0

    override suspend fun getFolders(): NewsFolderResponseDTO {
        if (shouldFail) throw Exception("API failure")
        return foldersResponse
    }

    override suspend fun createFolder(name: String): NewsFolderResponseDTO {
        if (shouldFail) throw Exception("API failure")
        createFolderCalledWith = name
        return createFolderResponse
    }

    override suspend fun deleteFolder(folderId: Long) {
        if (shouldFail) throw Exception("API failure")
    }

    override suspend fun renameFolder(folderId: Long, name: String) {
        if (shouldFail) throw Exception("API failure")
    }

    override suspend fun markFolderRead(folderId: Long, newestItemId: Long) {}

    override suspend fun getFeeds(): NewsFeedResponseDTO {
        if (shouldFail) throw Exception("API failure")
        return feedsResponse
    }

    override suspend fun createFeed(url: String, folderId: Long?): NewsFeedResponseDTO {
        if (shouldFail) throw Exception("API failure")
        createFeedCalledWithUrl = url
        return createFeedResponse
    }

    override suspend fun deleteFeed(feedId: Long) {
        if (shouldFail) throw Exception("API failure")
        deleteFeedCalledWith = feedId
    }

    override suspend fun moveFeed(feedId: Long, folderId: Long?) {}
    override suspend fun renameFeed(feedId: Long, feedTitle: String) {}
    override suspend fun markFeedRead(feedId: Long, newestItemId: Long) {}

    val getItemsOffsets = mutableListOf<Long>()

    override suspend fun getItems(
        batchSize: Int, offset: Long, type: Int, id: Long, getRead: Boolean, oldestFirst: Boolean
    ): NewsItemResponseDTO {
        if (shouldFail) throw Exception("API failure")
        getItemsOffsets.add(offset)
        val response = getItemsResponses.getOrElse(getItemsCallIndex) {
            NewsItemResponseDTO(items = emptyList())
        }
        getItemsCallIndex++
        return response
    }

    override suspend fun getUpdatedItems(lastModified: Long, type: Int, id: Long) =
        NewsItemResponseDTO(items = emptyList())

    override suspend fun markItemRead(itemId: Long) {}
    override suspend fun markItemUnread(itemId: Long) {}
    override suspend fun markMultipleItemsRead(itemIds: List<Long>) {}
    override suspend fun markMultipleItemsUnread(itemIds: List<Long>) {}
    override suspend fun markItemStarred(itemId: Long) {}
    override suspend fun markItemUnstarred(itemId: Long) {}
    override suspend fun markMultipleItemsStarred(itemIds: List<Long>) {}
    override suspend fun markMultipleItemsUnstarred(itemIds: List<Long>) {}
    override suspend fun markAllItemsRead(newestItemId: Long) {}

    override suspend fun getVersion() = versionResponse

    override suspend fun getStatus() = NewsStatusDTO(
        version = "1.0",
        warnings = NewsWarningsDTO(improperlyConfiguredCron = false, incorrectDbCharset = false)
    )
}

private data class ReadStatusCall(val itemId: Long, val unread: Boolean, val syncStatus: NewsReadSyncStatus)
private data class StarredStatusCall(val itemId: Long, val starred: Boolean, val syncStatus: NewsStarSyncStatus)

private class FakeNewsItemDao : NewsItemDao {
    var upsertedItems = mutableListOf<NewsItemEntity>()
    var updateReadStatusCalls = mutableListOf<ReadStatusCall>()
    var updateStarredStatusCalls = mutableListOf<StarredStatusCall>()
    var deleteAllCalled = false

    override fun observeAllItems(accountId: String) = flowOf(emptyList<NewsItemEntity>())
    override fun observeUnreadItems(accountId: String) = flowOf(emptyList<NewsItemEntity>())
    override fun observeStarredItems(accountId: String) = flowOf(emptyList<NewsItemEntity>())
    override fun observeItemsByFeed(accountId: String, feedId: Long) = flowOf(emptyList<NewsItemEntity>())
    override fun observeItemsByFolder(accountId: String, folderId: Long) = flowOf(emptyList<NewsItemEntity>())
    override suspend fun getItemById(itemId: Long, accountId: String): NewsItemEntity? = null
    override suspend fun upsertItems(items: List<NewsItemEntity>) { upsertedItems.addAll(items) }

    override suspend fun updateReadStatus(itemId: Long, unread: Boolean, syncStatus: NewsReadSyncStatus) {
        updateReadStatusCalls.add(ReadStatusCall(itemId, unread, syncStatus))
    }

    override suspend fun updateStarredStatus(itemId: Long, starred: Boolean, syncStatus: NewsStarSyncStatus) {
        updateStarredStatusCalls.add(StarredStatusCall(itemId, starred, syncStatus))
    }

    override suspend fun updateMultipleReadStatus(itemIds: List<Long>, unread: Boolean, syncStatus: NewsReadSyncStatus) {}
    override suspend fun updateMultipleStarredStatus(itemIds: List<Long>, starred: Boolean, syncStatus: NewsStarSyncStatus) {}

    /**
     * Compare-and-set. It only becomes SYNCED if the row is **still** in the state that was uploaded;
     * if the user touched it while the request was in flight, it stays pending. The fake has to model
     * it or the tests would not see the difference.
     */
    val syncedGuarded = mutableListOf<Pair<List<Long>, Enum<*>>>()
    override suspend fun markReadSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsReadSyncStatus,
        newStatus: NewsReadSyncStatus
    ) {
        syncedGuarded.add(itemIds to expected)
    }

    override suspend fun markStarSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsStarSyncStatus,
        newStatus: NewsStarSyncStatus
    ) {
        syncedGuarded.add(itemIds to expected)
    }
    override suspend fun getMaxLastModified(accountId: String): Long? = null
    var minItemId: Long? = null
    override suspend fun getMinItemId(accountId: String): Long? = minItemId
    override suspend fun getPendingSyncItems(accountId: String) = emptyList<NewsItemEntity>()
    override fun observePendingSyncCount(accountId: String): Flow<Int> = flowOf(0)
    override fun observeUnreadCount(accountId: String): Flow<Int> = flowOf(0)
    override fun observeStarredCount(accountId: String): Flow<Int> = flowOf(0)
    override fun observeUnreadCountByFeed(accountId: String, feedId: Long): Flow<Int> = flowOf(0)
    override suspend fun markAllAsRead(accountId: String, newestItemId: Long, syncStatus: NewsReadSyncStatus) {}
    override suspend fun markFeedAsRead(accountId: String, feedId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus) {}
    override suspend fun markFolderAsRead(accountId: String, folderId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus) {}
    override suspend fun getUnreadCountByFeed(accountId: String): List<FeedUnreadCount> = emptyList()
    override suspend fun getUnreadSyncedItemIds(accountId: String, feedId: Long): List<Long> = emptyList()
    override suspend fun markItemsAsRead(itemIds: List<Long>) {}
    /** Ids marked with an exact scope. */
    val readByExactIds = mutableListOf<Long>()
    override suspend fun markPendingRead(
        accountId: String,
        itemIds: List<Long>,
        syncStatus: NewsReadSyncStatus
    ) {
        readByExactIds += itemIds
    }
    override suspend fun getSyncedStarredCount(accountId: String): Int = 0
    override suspend fun getStarredSyncedItemIds(accountId: String): List<Long> = emptyList()
    override suspend fun unstarItems(itemIds: List<Long>) {}
    override suspend fun deleteAll() { deleteAllCalled = true }
    override suspend fun deleteAllForAccount(accountId: String) {}
}

private class FakeNewsFeedDao : NewsFeedDao {
    /** The feeds of a deleted folder are moved to the root, they do not stay orphaned. */
    val movedToRoot = mutableListOf<Long>()
    override suspend fun moveFeedsToRoot(accountId: String, folderId: Long) {
        movedToRoot.add(folderId)
    }

    var upsertedFeeds = mutableListOf<NewsFeedEntity>()
    var feedsToReturn = emptyList<NewsFeedEntity>()
    var deleteRemovedFeedsCalls = mutableListOf<List<Long>>()
    var deleteAllCalled = false

    override fun observeFeeds(accountId: String) = flowOf(emptyList<NewsFeedEntity>())
    override fun observeFeedsByFolder(accountId: String, folderId: Long) = flowOf(emptyList<NewsFeedEntity>())
    override suspend fun getFeeds(accountId: String): List<NewsFeedEntity> = feedsToReturn
    override suspend fun upsertFeeds(feeds: List<NewsFeedEntity>) { upsertedFeeds.addAll(feeds) }
    override suspend fun deleteRemovedFeeds(accountId: String, serverIds: List<Long>) {
        deleteRemovedFeedsCalls.add(serverIds)
    }
    override suspend fun deleteAll() { deleteAllCalled = true }
    override suspend fun deleteAllForAccount(accountId: String) {}
}

private class FakeNewsFolderDao : NewsFolderDao {
    var upsertedFolders = mutableListOf<NewsFolderEntity>()
    var foldersToReturn = emptyList<NewsFolderEntity>()
    var shouldThrow = false
    var deleteAllCalled = false

    override fun observeFolders(accountId: String) = flowOf(emptyList<NewsFolderEntity>())

    override suspend fun getFolders(accountId: String): List<NewsFolderEntity> {
        if (shouldThrow) throw Exception("DAO failure")
        return foldersToReturn
    }

    override suspend fun upsertFolders(folders: List<NewsFolderEntity>) { upsertedFolders.addAll(folders) }
    override suspend fun deleteRemovedFolders(accountId: String, serverIds: List<Long>) {}
    override suspend fun deleteAll() { deleteAllCalled = true }
    override suspend fun deleteAllForAccount(accountId: String) {}
}
