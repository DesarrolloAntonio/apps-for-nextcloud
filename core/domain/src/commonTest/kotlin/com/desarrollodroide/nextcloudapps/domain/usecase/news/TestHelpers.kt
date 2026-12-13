package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.news.NewsItemType
import com.desarrollodroide.nextcloudapps.model.news.NewsStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsWarnings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

// =============================================================================
// Test Data Factories
// =============================================================================

fun testAccount(
    id: String = "test-id",
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    appPassword: String = "test-password",
    displayName: String? = "Test User",
    isActive: Boolean = true
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    appPassword = appPassword,
    displayName = displayName,
    isActive = isActive
)

fun testNewsItem(
    id: Long = 1L,
    guid: String = "guid-$id",
    guidHash: String = "hash-$id",
    url: String? = "https://example.com/article/$id",
    title: String? = "Test Article $id",
    author: String? = "Author $id",
    pubDate: Long? = 1700000000L + id,
    body: String? = "<p>Body of article $id</p>",
    feedId: Long = 1L,
    unread: Boolean = true,
    starred: Boolean = false,
    lastModified: Long? = 1700000000L + id,
    fingerprint: String? = "fingerprint-$id",
    rtl: Boolean = false
) = NewsItem(
    id = id,
    guid = guid,
    guidHash = guidHash,
    url = url,
    title = title,
    author = author,
    pubDate = pubDate,
    body = body,
    feedId = feedId,
    unread = unread,
    starred = starred,
    lastModified = lastModified,
    fingerprint = fingerprint,
    rtl = rtl
)

fun testNewsFeed(
    id: Long = 1L,
    url: String = "https://example.com/feed/$id",
    title: String = "Test Feed $id",
    faviconLink: String? = null,
    added: Long = 1700000000L,
    folderId: Long? = null,
    unreadCount: Int = 5,
    ordering: Int = 0,
    link: String? = "https://example.com",
    pinned: Boolean = false
) = NewsFeed(
    id = id,
    url = url,
    title = title,
    faviconLink = faviconLink,
    added = added,
    folderId = folderId,
    unreadCount = unreadCount,
    ordering = ordering,
    link = link,
    pinned = pinned
)

fun testNewsFolder(
    id: Long = 1L,
    name: String = "Test Folder $id"
) = NewsFolder(
    id = id,
    name = name
)

fun testNewsStatus(
    version: String = "15.3.0",
    improperlyConfiguredCron: Boolean = false,
    incorrectDbCharset: Boolean = false
) = NewsStatus(
    version = version,
    warnings = NewsWarnings(
        improperlyConfiguredCron = improperlyConfiguredCron,
        incorrectDbCharset = incorrectDbCharset
    )
)

// =============================================================================
// Fake NewsRepository
// =============================================================================

class FakeNewsRepository : NewsRepository {

    /** QA-A13-04 */
    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long): NewsItem? = null

    // --- Configurable results ---
    var getFoldersResult: Result<List<NewsFolder>> = Result.success(emptyList())
    var createFolderResult: Result<NewsFolder> = Result.success(testNewsFolder())
    var deleteFolderResult: Result<Unit> = Result.success(Unit)
    var renameFolderResult: Result<Unit> = Result.success(Unit)
    var markFolderReadResult: Result<Unit> = Result.success(Unit)

    var getFeedsResult: Result<List<NewsFeed>> = Result.success(emptyList())
    var createFeedResult: Result<NewsFeed> = Result.success(testNewsFeed())
    var deleteFeedResult: Result<Unit> = Result.success(Unit)
    var moveFeedResult: Result<Unit> = Result.success(Unit)
    var renameFeedResult: Result<Unit> = Result.success(Unit)
    var markFeedReadResult: Result<Unit> = Result.success(Unit)

    var getItemsResult: Result<List<NewsItem>> = Result.success(emptyList())
    var getUnreadItemsResult: Result<List<NewsItem>> = Result.success(emptyList())
    var getStarredItemsResult: Result<List<NewsItem>> = Result.success(emptyList())
    var getUpdatedItemsResult: Result<List<NewsItem>> = Result.success(emptyList())
    var markItemReadResult: Result<Unit> = Result.success(Unit)
    var markItemUnreadResult: Result<Unit> = Result.success(Unit)
    var markMultipleItemsReadResult: Result<Unit> = Result.success(Unit)
    var markMultipleItemsUnreadResult: Result<Unit> = Result.success(Unit)
    var markItemStarredResult: Result<Unit> = Result.success(Unit)
    var markItemUnstarredResult: Result<Unit> = Result.success(Unit)
    var markMultipleItemsStarredResult: Result<Unit> = Result.success(Unit)
    var markMultipleItemsUnstarredResult: Result<Unit> = Result.success(Unit)
    var markAllItemsReadResult: Result<Unit> = Result.success(Unit)

    var getVersionResult: Result<String> = Result.success("15.3.0")
    var getStatusResult: Result<NewsStatus> = Result.success(testNewsStatus())

    var performInitialSyncResult: Result<Unit> = Result.success(Unit)
    var syncItemsResult: Result<Unit> = Result.success(Unit)

    // --- Flow sources ---
    var observeFoldersFlow: Flow<List<NewsFolder>> = flowOf(emptyList())
    var observeFeedsFlow: Flow<List<NewsFeed>> = flowOf(emptyList())
    var observeItemsFlow: Flow<List<NewsItem>> = flowOf(emptyList())
    var observeUnreadItemsFlow: Flow<List<NewsItem>> = flowOf(emptyList())
    var observeStarredItemsFlow: Flow<List<NewsItem>> = flowOf(emptyList())
    var observeStarredCountFlow: Flow<Int> = flowOf(0)

    // --- Call tracking ---
    val getFoldersCalls = mutableListOf<NextcloudAccount>()
    val createFolderCalls = mutableListOf<Pair<NextcloudAccount, String>>()
    val deleteFolderCalls = mutableListOf<Pair<NextcloudAccount, Long>>()
    val renameFolderCalls = mutableListOf<Triple<NextcloudAccount, Long, String>>()
    val markFolderReadCalls = mutableListOf<Triple<NextcloudAccount, Long, Long>>()

    val getFeedsCalls = mutableListOf<NextcloudAccount>()
    val createFeedCalls = mutableListOf<Triple<NextcloudAccount, String, Long?>>()
    val deleteFeedCalls = mutableListOf<Pair<NextcloudAccount, Long>>()
    val moveFeedCalls = mutableListOf<Triple<NextcloudAccount, Long, Long?>>()
    val renameFeedCalls = mutableListOf<Triple<NextcloudAccount, Long, String>>()
    val markFeedReadCalls = mutableListOf<Triple<NextcloudAccount, Long, Long>>()

    data class GetItemsCall(
        val account: NextcloudAccount,
        val batchSize: Int,
        val offset: Long,
        val type: NewsItemType,
        val id: Long,
        val getRead: Boolean,
        val oldestFirst: Boolean
    )
    val getItemsCalls = mutableListOf<GetItemsCall>()
    val getUnreadItemsCalls = mutableListOf<NextcloudAccount>()
    val getStarredItemsCalls = mutableListOf<NextcloudAccount>()
    val getUpdatedItemsCalls = mutableListOf<Triple<NextcloudAccount, Long, NewsItemType>>()
    val markItemReadCalls = mutableListOf<Pair<NextcloudAccount, Long>>()
    val markItemUnreadCalls = mutableListOf<Pair<NextcloudAccount, Long>>()
    val markMultipleItemsReadCalls = mutableListOf<Pair<NextcloudAccount, List<Long>>>()
    val markMultipleItemsUnreadCalls = mutableListOf<Pair<NextcloudAccount, List<Long>>>()
    val markItemStarredCalls = mutableListOf<Pair<NextcloudAccount, Long>>()
    val markItemUnstarredCalls = mutableListOf<Pair<NextcloudAccount, Long>>()
    val markMultipleItemsStarredCalls = mutableListOf<Pair<NextcloudAccount, List<Long>>>()
    val markMultipleItemsUnstarredCalls = mutableListOf<Pair<NextcloudAccount, List<Long>>>()
    val markAllItemsReadCalls = mutableListOf<Pair<NextcloudAccount, Long>>()

    val getVersionCalls = mutableListOf<NextcloudAccount>()
    val getStatusCalls = mutableListOf<NextcloudAccount>()
    val performInitialSyncCalls = mutableListOf<NextcloudAccount>()
    val syncItemsCalls = mutableListOf<Pair<NextcloudAccount, Long>>()
    val clearLocalCacheCalls = mutableListOf<Unit>()

    // --- Folder operations ---

    override suspend fun getFolders(account: NextcloudAccount): Result<List<NewsFolder>> {
        getFoldersCalls.add(account)
        return getFoldersResult
    }

    override suspend fun createFolder(account: NextcloudAccount, name: String): Result<NewsFolder> {
        createFolderCalls.add(account to name)
        return createFolderResult
    }

    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit> {
        deleteFolderCalls.add(account to folderId)
        return deleteFolderResult
    }

    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String): Result<Unit> {
        renameFolderCalls.add(Triple(account, folderId, name))
        return renameFolderResult
    }

    override suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long): Result<Unit> {
        markFolderReadCalls.add(Triple(account, folderId, newestItemId))
        return markFolderReadResult
    }

    // --- Feed operations ---

    override suspend fun getFeeds(account: NextcloudAccount): Result<List<NewsFeed>> {
        getFeedsCalls.add(account)
        return getFeedsResult
    }

    override suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long?): Result<NewsFeed> {
        createFeedCalls.add(Triple(account, url, folderId))
        return createFeedResult
    }

    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long): Result<Unit> {
        deleteFeedCalls.add(account to feedId)
        return deleteFeedResult
    }

    override suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?): Result<Unit> {
        moveFeedCalls.add(Triple(account, feedId, folderId))
        return moveFeedResult
    }

    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String): Result<Unit> {
        renameFeedCalls.add(Triple(account, feedId, feedTitle))
        return renameFeedResult
    }

    override suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long): Result<Unit> {
        markFeedReadCalls.add(Triple(account, feedId, newestItemId))
        return markFeedReadResult
    }

    // --- Item operations ---

    override suspend fun getItems(
        account: NextcloudAccount,
        batchSize: Int,
        offset: Long,
        type: NewsItemType,
        id: Long,
        getRead: Boolean,
        oldestFirst: Boolean
    ): Result<List<NewsItem>> {
        getItemsCalls.add(GetItemsCall(account, batchSize, offset, type, id, getRead, oldestFirst))
        return getItemsResult
    }

    override suspend fun getUnreadItems(account: NextcloudAccount): Result<List<NewsItem>> {
        getUnreadItemsCalls.add(account)
        return getUnreadItemsResult
    }

    override suspend fun getStarredItems(account: NextcloudAccount): Result<List<NewsItem>> {
        getStarredItemsCalls.add(account)
        return getStarredItemsResult
    }

    override suspend fun getUpdatedItems(
        account: NextcloudAccount,
        lastModified: Long,
        type: NewsItemType,
        id: Long
    ): Result<List<NewsItem>> {
        getUpdatedItemsCalls.add(Triple(account, lastModified, type))
        return getUpdatedItemsResult
    }

    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long): Result<Unit> {
        markItemReadCalls.add(account to itemId)
        return markItemReadResult
    }

    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long): Result<Unit> {
        markItemUnreadCalls.add(account to itemId)
        return markItemUnreadResult
    }

    override suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        markMultipleItemsReadCalls.add(account to itemIds)
        return markMultipleItemsReadResult
    }

    override suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        markMultipleItemsUnreadCalls.add(account to itemIds)
        return markMultipleItemsUnreadResult
    }

    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        markItemStarredCalls.add(account to itemId)
        return markItemStarredResult
    }

    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        markItemUnstarredCalls.add(account to itemId)
        return markItemUnstarredResult
    }

    override suspend fun markMultipleItemsStarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        markMultipleItemsStarredCalls.add(account to itemIds)
        return markMultipleItemsStarredResult
    }

    override suspend fun markMultipleItemsUnstarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        markMultipleItemsUnstarredCalls.add(account to itemIds)
        return markMultipleItemsUnstarredResult
    }

    override suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long): Result<Unit> {
        markAllItemsReadCalls.add(account to newestItemId)
        return markAllItemsReadResult
    }

    /** QA-A4-01: alcance exacto. */
    val marcadosPorId = mutableListOf<Long>()
    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        marcadosPorId += itemIds
        return Result.success(Unit)
    }

    // --- Status operations ---

    override suspend fun getVersion(account: NextcloudAccount): Result<String> {
        getVersionCalls.add(account)
        return getVersionResult
    }

    override suspend fun getStatus(account: NextcloudAccount): Result<NewsStatus> {
        getStatusCalls.add(account)
        return getStatusResult
    }

    // --- Flow operations ---

    override fun observeFolders(account: NextcloudAccount): Flow<List<NewsFolder>> = observeFoldersFlow
    override fun observeFeeds(account: NextcloudAccount): Flow<List<NewsFeed>> = observeFeedsFlow
    override fun observeItems(account: NextcloudAccount, type: NewsItemType, id: Long): Flow<List<NewsItem>> = observeItemsFlow
    override fun observeUnreadItems(account: NextcloudAccount): Flow<List<NewsItem>> = observeUnreadItemsFlow
    override fun observeStarredItems(account: NextcloudAccount): Flow<List<NewsItem>> = observeStarredItemsFlow
    override fun observeStarredCount(account: NextcloudAccount): Flow<Int> = observeStarredCountFlow

    // --- Sync ---

    override suspend fun performInitialSync(
        account: NextcloudAccount,
        onProgress: ((itemsSynced: Int) -> Unit)?
    ): Result<Unit> {
        performInitialSyncCalls.add(account)
        return performInitialSyncResult
    }

    override suspend fun syncItems(account: NextcloudAccount, lastModified: Long): Result<Unit> {
        syncItemsCalls.add(account to lastModified)
        return syncItemsResult
    }

    // --- Cache ---

    override suspend fun clearLocalCache() {
        clearLocalCacheCalls.add(Unit)
    }
}

// =============================================================================
// Fake NewsPreferencesRepository
// =============================================================================

class FakeNewsPreferencesRepository : NewsPreferencesRepository {

    // --- Backing StateFlows ---
    private val _showThumbnails = MutableStateFlow(true)
    private val _dimReadArticles = MutableStateFlow(false)
    private val _imagePosition = MutableStateFlow("right")
    private val _imageSize = MutableStateFlow("compact")
    private val _folderTapBehavior = MutableStateFlow("entireRow")
    private val _markReadOnOpen = MutableStateFlow(true)
    private val _markReadOnScroll = MutableStateFlow(false)
    private val _openInExternalBrowser = MutableStateFlow(false)
    private val _refreshOnOpen = MutableStateFlow(true)
    private val _sortNewestFirst = MutableStateFlow(true)
    private val _sortOption = MutableStateFlow("newestFirst")
    private val _swipeLeftAction = MutableStateFlow("star")
    private val _swipeRightAction = MutableStateFlow("markRead")

    // --- Call tracking ---
    val setShowThumbnailsCalls = mutableListOf<Boolean>()
    val setDimReadArticlesCalls = mutableListOf<Boolean>()
    val setImagePositionCalls = mutableListOf<String>()
    val setImageSizeCalls = mutableListOf<String>()
    val setFolderTapBehaviorCalls = mutableListOf<String>()
    val setMarkReadOnOpenCalls = mutableListOf<Boolean>()
    val setMarkReadOnScrollCalls = mutableListOf<Boolean>()
    val setOpenInExternalBrowserCalls = mutableListOf<Boolean>()
    val setRefreshOnOpenCalls = mutableListOf<Boolean>()
    val setSortNewestFirstCalls = mutableListOf<Boolean>()
    val setSortOptionCalls = mutableListOf<String>()
    val setSwipeLeftActionCalls = mutableListOf<String>()
    val setSwipeRightActionCalls = mutableListOf<String>()

    // --- Display Settings ---

    override fun getShowThumbnails(): StateFlow<Boolean> = _showThumbnails
    override suspend fun setShowThumbnails(enabled: Boolean) {
        setShowThumbnailsCalls.add(enabled)
        _showThumbnails.value = enabled
    }

    override fun getDimReadArticles(): StateFlow<Boolean> = _dimReadArticles
    override suspend fun setDimReadArticles(enabled: Boolean) {
        setDimReadArticlesCalls.add(enabled)
        _dimReadArticles.value = enabled
    }

    /** COMMON-31: «ocultar carpetas vacías», que antes no se guardaba. */
    private val _hideEmptyFolders = MutableStateFlow(false)
    val setHideEmptyFoldersCalls = mutableListOf<Boolean>()
    override fun getHideEmptyFolders(): StateFlow<Boolean> = _hideEmptyFolders
    override suspend fun setHideEmptyFolders(enabled: Boolean) {
        setHideEmptyFoldersCalls.add(enabled)
        _hideEmptyFolders.value = enabled
    }

    override fun getImagePosition(): StateFlow<String> = _imagePosition
    override suspend fun setImagePosition(position: String) {
        setImagePositionCalls.add(position)
        _imagePosition.value = position
    }

    override fun getImageSize(): StateFlow<String> = _imageSize
    override suspend fun setImageSize(size: String) {
        setImageSizeCalls.add(size)
        _imageSize.value = size
    }

    // --- Navigation Settings ---

    override fun getFolderTapBehavior(): StateFlow<String> = _folderTapBehavior
    override suspend fun setFolderTapBehavior(behavior: String) {
        setFolderTapBehaviorCalls.add(behavior)
        _folderTapBehavior.value = behavior
    }

    // --- Reading Settings ---

    override fun getMarkReadOnOpen(): StateFlow<Boolean> = _markReadOnOpen
    override suspend fun setMarkReadOnOpen(enabled: Boolean) {
        setMarkReadOnOpenCalls.add(enabled)
        _markReadOnOpen.value = enabled
    }

    override fun getMarkReadOnScroll(): StateFlow<Boolean> = _markReadOnScroll
    override suspend fun setMarkReadOnScroll(enabled: Boolean) {
        setMarkReadOnScrollCalls.add(enabled)
        _markReadOnScroll.value = enabled
    }

    override fun getOpenInExternalBrowser(): StateFlow<Boolean> = _openInExternalBrowser
    override suspend fun setOpenInExternalBrowser(enabled: Boolean) {
        setOpenInExternalBrowserCalls.add(enabled)
        _openInExternalBrowser.value = enabled
    }

    // --- Sync Settings ---

    override fun getRefreshOnOpen(): StateFlow<Boolean> = _refreshOnOpen
    override suspend fun setRefreshOnOpen(enabled: Boolean) {
        setRefreshOnOpenCalls.add(enabled)
        _refreshOnOpen.value = enabled
    }

    // --- Article Settings ---

    override fun getSortNewestFirst(): StateFlow<Boolean> = _sortNewestFirst
    override suspend fun setSortNewestFirst(enabled: Boolean) {
        setSortNewestFirstCalls.add(enabled)
        _sortNewestFirst.value = enabled
    }

    override fun getSortOption(): StateFlow<String> = _sortOption
    override suspend fun setSortOption(option: String) {
        setSortOptionCalls.add(option)
        _sortOption.value = option
    }

    override fun getSwipeLeftAction(): StateFlow<String> = _swipeLeftAction
    override suspend fun setSwipeLeftAction(action: String) {
        setSwipeLeftActionCalls.add(action)
        _swipeLeftAction.value = action
    }

    override fun getSwipeRightAction(): StateFlow<String> = _swipeRightAction
    override suspend fun setSwipeRightAction(action: String) {
        setSwipeRightActionCalls.add(action)
        _swipeRightAction.value = action
    }
}
