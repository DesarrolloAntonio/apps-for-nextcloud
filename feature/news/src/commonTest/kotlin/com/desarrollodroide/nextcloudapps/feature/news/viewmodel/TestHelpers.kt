package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.news.*
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

// =============================================================================
// Test Data Factories
// =============================================================================

fun testAccount(
    id: String = "test-account",
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    appPassword: String = "app-password-123",
    displayName: String? = "Test User"
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    appPassword = appPassword,
    displayName = displayName,
    isActive = true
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

// =============================================================================
// FakeAuthRepository (minimal for SessionUseCase)
// =============================================================================

class FakeAuthRepository : AuthRepository {
    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    override fun currentSessionInfo(): SessionInfo? = null

    var currentSession: NextcloudAccount? = null
    var validateSessionResult: Boolean = true

    override suspend fun getCurrentSession(): NextcloudAccount? = currentSession
    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> {
        _sessionState.value = account
        return Result.success(Unit)
    }
    override suspend fun clearSession() { _sessionState.value = null }
    override suspend fun clearPersistedSession() {}
    override suspend fun validateSession(): Boolean = validateSessionResult
    override suspend fun exchangeOneTimePassword(serverUrl: String, loginName: String, oneTimePassword: String) =
        Result.failure<String>(NotImplementedError())

    override suspend fun loginDirect(serverUrl: String, username: String, password: String): AuthResult = AuthResult.Success(testAccount())
    override suspend fun startLoginFlow(serverUrl: String): AuthResult = AuthResult.Success(testAccount())
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = null
    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String): NextcloudAccount = testAccount()
    override suspend fun verifyServer(serverUrl: String): Boolean = true
    override suspend fun validateServer(serverUrl: String): ServerValidationResult =
        ServerValidationResult.Valid("33.0.0", "33.0.0", "Nextcloud")
    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult =
        ServerValidationResult.Valid("33.0.0", "33.0.0", "Nextcloud")
    override suspend fun saveCredentials(credentials: SavedCredentials) {}
    override suspend fun getSavedCredentials(): SavedCredentials? = null
    override suspend fun clearSavedCredentials() {}
    override suspend fun updateRememberCredentialsState(remember: Boolean) {}
}

// =============================================================================
// MinimalFakeBoardRepository (only for SessionUseCase)
// =============================================================================

class MinimalFakeBoardRepository : BoardRepository {
    override suspend fun clearLocalCache() {}
    override suspend fun clearBoardsCache() {}
    override fun observeBoards(account: NextcloudAccount) = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observeBoard(account: NextcloudAccount, boardId: Int) = flowOf<com.desarrollodroide.nextcloudapps.model.deck.Board?>(null)
    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): com.desarrollodroide.nextcloudapps.model.deck.Board? = null
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override suspend fun mergeAndSaveBoards(serverBoards: List<com.desarrollodroide.nextcloudapps.model.deck.Board>) = Result.success(Unit)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int) = Result.success(false)
    override suspend fun hasPendingOperations() = false
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int) = Result.success(Unit)
    override suspend fun cloneBoard(account: NextcloudAccount, boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun hasCachedBoards() = false
    override suspend fun getPendingCreateBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun getPendingUpdateBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun getPendingDeleteBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun replacePendingBoard(oldId: Int, newBoard: com.desarrollodroide.nextcloudapps.model.deck.Board) {}
    override suspend fun markBoardAsSynced(boardId: Int) {}
    override suspend fun undoPendingBoardDelete(boardId: Int) {}
    override suspend fun deletePendingBoard(boardId: Int) {}
    override suspend fun getPendingCreateBoardsCount() = 0
    override suspend fun getPendingUpdateBoardsCount() = 0
    override suspend fun getPendingDeleteBoardsCount() = 0
    override fun observePendingCreateBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observePendingUpdateBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observePendingDeleteBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override suspend fun shareBoard(account: NextcloudAccount, boardId: Int, userName: String) = Result.success(Unit)
    override suspend fun removeUserFromBoard(account: NextcloudAccount, boardId: Int, aclId: Int) = Result.success(Unit)
    override suspend fun updateBoardPermissions(account: NextcloudAccount, boardId: Int, aclId: Int, canEdit: Boolean, canShare: Boolean, canManage: Boolean) = Result.success(Unit)
    override suspend fun transferBoardOwnership(account: NextcloudAccount, boardId: Int, newOwnerUid: String) = Result.success(Unit)
    override suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
    override suspend fun updateLabel(account: NextcloudAccount, boardId: Int, labelId: Int, title: String, color: String) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
    override suspend fun deleteLabel(account: NextcloudAccount, boardId: Int, labelId: Int) = Result.success(Unit)
    override suspend fun getPendingCreateLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun getPendingUpdateLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun getPendingDeleteLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun replacePendingLabel(oldId: Int, newLabel: com.desarrollodroide.nextcloudapps.model.deck.Label) {}
    override suspend fun markLabelAsSynced(labelId: Int) {}
    override suspend fun deletePendingLabel(labelId: Int) {}
    override fun observePendingCreateLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override fun observePendingUpdateLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override fun observePendingDeleteLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override suspend fun getBoardActivity(boardId: Int) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Activity>())
    override suspend fun getCardActivity(cardId: Int) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Activity>())
}

// =============================================================================
// FakeNewsRepository
// =============================================================================

class FakeNewsRepository : NewsRepository {

    /** QA-A13-04. Lo que devuelve Room con el cuerpo entero, por id. */
    val fullItems = mutableMapOf<Long, NewsItem>()
    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long): NewsItem? = fullItems[itemId]

    /** QA17-02-06 */
    var fetchOlderItemsCalls = 0
    override suspend fun fetchOlderItems(account: NextcloudAccount): Result<Int> {
        fetchOlderItemsCalls++
        return Result.success(0)
    }
    // Observable flows (MutableStateFlows for dynamic test data)
    val foldersFlow = MutableStateFlow<List<NewsFolder>>(emptyList())
    val feedsFlow = MutableStateFlow<List<NewsFeed>>(emptyList())
    val itemsFlow = MutableStateFlow<List<NewsItem>>(emptyList())
    val unreadItemsFlow = MutableStateFlow<List<NewsItem>>(emptyList())
    val starredItemsFlow = MutableStateFlow<List<NewsItem>>(emptyList())
    val starredCountFlow = MutableStateFlow(0)

    // Configurable results
    var createFolderResult: Result<NewsFolder> = Result.success(testNewsFolder())
    var deleteFolderResult: Result<Unit> = Result.success(Unit)
    var renameFolderResult: Result<Unit> = Result.success(Unit)
    var createFeedResult: Result<NewsFeed> = Result.success(testNewsFeed())
    var deleteFeedResult: Result<Unit> = Result.success(Unit)
    var renameFeedResult: Result<Unit> = Result.success(Unit)
    var moveFeedResult: Result<Unit> = Result.success(Unit)
    /** Lo último que se pidió mover, para comprobar que llega el `folderId` bueno. */
    var lastMoveFeed: Pair<Long, Long?>? = null
    var markFeedReadResult: Result<Unit> = Result.success(Unit)
    var markItemReadResult: Result<Unit> = Result.success(Unit)
    var markItemUnreadResult: Result<Unit> = Result.success(Unit)
    var markItemStarredResult: Result<Unit> = Result.success(Unit)
    var markItemUnstarredResult: Result<Unit> = Result.success(Unit)
    var markAllItemsReadResult: Result<Unit> = Result.success(Unit)
    var toggleItemReadResult: Result<Unit> = Result.success(Unit)
    var toggleItemStarredResult: Result<Unit> = Result.success(Unit)
    var performInitialSyncResult: Result<Unit> = Result.success(Unit)
    var markMultipleItemsReadResult: Result<Unit> = Result.success(Unit)
    var markMultipleItemsUnreadResult: Result<Unit> = Result.success(Unit)

    // Call tracking
    val markItemReadCalls = mutableListOf<Long>()
    val markItemUnreadCalls = mutableListOf<Long>()
    val markItemStarredCalls = mutableListOf<Long>()
    val markItemUnstarredCalls = mutableListOf<Long>()
    val markAllItemsReadCalls = mutableListOf<Long>()
    val markFeedReadCalls = mutableListOf<Pair<Long, Long>>()
    val markFolderReadCalls = mutableListOf<Pair<Long, Long>>()
    val createFeedCalls = mutableListOf<Pair<String, Long?>>()
    val deleteFeedCalls = mutableListOf<Long>()
    val renameFeedCalls = mutableListOf<Pair<Long, String>>()
    val createFolderCalls = mutableListOf<String>()
    val deleteFolderCalls = mutableListOf<Long>()
    val renameFolderCalls = mutableListOf<Pair<Long, String>>()

    // Folder operations
    override suspend fun getFolders(account: NextcloudAccount) = Result.success(foldersFlow.value)
    override suspend fun createFolder(account: NextcloudAccount, name: String): Result<NewsFolder> {
        createFolderCalls.add(name)
        return createFolderResult
    }
    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit> {
        deleteFolderCalls.add(folderId)
        return deleteFolderResult
    }
    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String): Result<Unit> {
        renameFolderCalls.add(folderId to name)
        return renameFolderResult
    }
    override suspend fun markFolderRead(
        account: NextcloudAccount,
        folderId: Long,
        newestItemId: Long
    ): Result<Unit> {
        markFolderReadCalls.add(folderId to newestItemId)
        return Result.success(Unit)
    }

    // Feed operations
    override suspend fun getFeeds(account: NextcloudAccount) = Result.success(feedsFlow.value)
    override suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long?): Result<NewsFeed> {
        createFeedCalls.add(url to folderId)
        return createFeedResult
    }
    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long): Result<Unit> {
        deleteFeedCalls.add(feedId)
        return deleteFeedResult
    }
    override suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?): Result<Unit> {
        lastMoveFeed = feedId to folderId
        return moveFeedResult
    }
    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String): Result<Unit> {
        renameFeedCalls.add(feedId to feedTitle)
        return renameFeedResult
    }
    override suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long): Result<Unit> {
        markFeedReadCalls.add(feedId to newestItemId)
        return markFeedReadResult
    }

    // Item operations
    override suspend fun getItems(account: NextcloudAccount, batchSize: Int, offset: Long, type: NewsItemType, id: Long, getRead: Boolean, oldestFirst: Boolean) = Result.success(itemsFlow.value)
    override suspend fun getUnreadItems(account: NextcloudAccount) = Result.success(unreadItemsFlow.value)
    override suspend fun getStarredItems(account: NextcloudAccount) = Result.success(starredItemsFlow.value)
    override suspend fun getUpdatedItems(account: NextcloudAccount, lastModified: Long, type: NewsItemType, id: Long) = Result.success(emptyList<NewsItem>())
    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long): Result<Unit> {
        markItemReadCalls.add(itemId)
        return markItemReadResult
    }
    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long): Result<Unit> {
        markItemUnreadCalls.add(itemId)
        return markItemUnreadResult
    }
    override suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return markMultipleItemsReadResult
    }
    override suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return markMultipleItemsUnreadResult
    }
    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        markItemStarredCalls.add(itemId)
        return markItemStarredResult
    }
    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        markItemUnstarredCalls.add(itemId)
        return markItemUnstarredResult
    }
    override suspend fun markMultipleItemsStarred(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markMultipleItemsUnstarred(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long): Result<Unit> {
        markAllItemsReadCalls.add(newestItemId)
        return markAllItemsReadResult
    }

    /** QA-A4-01: alcance exacto. */
    val marcadosPorId = mutableListOf<Long>()
    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        marcadosPorId += itemIds
        return Result.success(Unit)
    }

    // Status operations
    override suspend fun getVersion(account: NextcloudAccount) = Result.success("15.3.0")
    override suspend fun getStatus(account: NextcloudAccount) = Result.success(NewsStatus("15.3.0", NewsWarnings(false, false)))

    // Flow operations
    override fun observeFolders(account: NextcloudAccount): Flow<List<NewsFolder>> = foldersFlow
    override fun observeFeeds(account: NextcloudAccount): Flow<List<NewsFeed>> = feedsFlow
    override fun observeItems(account: NextcloudAccount, type: NewsItemType, id: Long): Flow<List<NewsItem>> = itemsFlow
    override fun observeUnreadItems(account: NextcloudAccount): Flow<List<NewsItem>> = unreadItemsFlow
    override fun observeStarredItems(account: NextcloudAccount): Flow<List<NewsItem>> = starredItemsFlow
    override fun observeStarredCount(account: NextcloudAccount): Flow<Int> = starredCountFlow

    // Sync operations
    override suspend fun performInitialSync(account: NextcloudAccount, onProgress: ((itemsSynced: Int) -> Unit)?): Result<Unit> {
        return performInitialSyncResult
    }
    override suspend fun syncItems(account: NextcloudAccount, lastModified: Long) = Result.success(Unit)

    // Cache
    override suspend fun clearLocalCache() {}
}

// =============================================================================
// FakeNewsPreferencesRepository
// =============================================================================

class FakeNewsPreferencesRepository : NewsPreferencesRepository {
    private val _showThumbnails = MutableStateFlow(true)
    private val _dimReadArticles = MutableStateFlow(true)
    private val _imagePosition = MutableStateFlow("RIGHT")
    private val _imageSize = MutableStateFlow("COMPACT")
    private val _folderTapBehavior = MutableStateFlow("ENTIRE_ROW")
    private val _markReadOnOpen = MutableStateFlow(true)
    private val _markReadOnScroll = MutableStateFlow(false)
    private val _openInExternalBrowser = MutableStateFlow(false)
    private val _refreshOnOpen = MutableStateFlow(false)
    private val _sortNewestFirst = MutableStateFlow(true)
    private val _sortOption = MutableStateFlow("NEWEST_FIRST")
    private val _swipeLeftAction = MutableStateFlow("STAR")
    private val _swipeRightAction = MutableStateFlow("MARK_READ")

    override fun getShowThumbnails(): StateFlow<Boolean> = _showThumbnails
    override suspend fun setShowThumbnails(enabled: Boolean) { _showThumbnails.value = enabled }
    override fun getDimReadArticles(): StateFlow<Boolean> = _dimReadArticles
    override suspend fun setDimReadArticles(enabled: Boolean) { _dimReadArticles.value = enabled }

    /** COMMON-31: «ocultar carpetas vacías», que antes no se guardaba. */
    private val _hideEmptyFolders = MutableStateFlow(false)
    val setHideEmptyFoldersCalls = mutableListOf<Boolean>()
    override fun getHideEmptyFolders(): StateFlow<Boolean> = _hideEmptyFolders
    override suspend fun setHideEmptyFolders(enabled: Boolean) {
        setHideEmptyFoldersCalls.add(enabled)
        _hideEmptyFolders.value = enabled
    }
    override fun getImagePosition(): StateFlow<String> = _imagePosition
    override suspend fun setImagePosition(position: String) { _imagePosition.value = position }
    override fun getImageSize(): StateFlow<String> = _imageSize
    override suspend fun setImageSize(size: String) { _imageSize.value = size }
    override fun getFolderTapBehavior(): StateFlow<String> = _folderTapBehavior
    override suspend fun setFolderTapBehavior(behavior: String) { _folderTapBehavior.value = behavior }
    override fun getMarkReadOnOpen(): StateFlow<Boolean> = _markReadOnOpen
    override suspend fun setMarkReadOnOpen(enabled: Boolean) { _markReadOnOpen.value = enabled }
    override fun getMarkReadOnScroll(): StateFlow<Boolean> = _markReadOnScroll
    override suspend fun setMarkReadOnScroll(enabled: Boolean) { _markReadOnScroll.value = enabled }
    override fun getOpenInExternalBrowser(): StateFlow<Boolean> = _openInExternalBrowser
    override suspend fun setOpenInExternalBrowser(enabled: Boolean) { _openInExternalBrowser.value = enabled }
    override fun getRefreshOnOpen(): StateFlow<Boolean> = _refreshOnOpen
    override suspend fun setRefreshOnOpen(enabled: Boolean) { _refreshOnOpen.value = enabled }
    override fun getSortNewestFirst(): StateFlow<Boolean> = _sortNewestFirst
    override suspend fun setSortNewestFirst(enabled: Boolean) { _sortNewestFirst.value = enabled }
    override fun getSortOption(): StateFlow<String> = _sortOption
    override suspend fun setSortOption(option: String) { _sortOption.value = option }
    override fun getSwipeLeftAction(): StateFlow<String> = _swipeLeftAction
    override suspend fun setSwipeLeftAction(action: String) { _swipeLeftAction.value = action }
    override fun getSwipeRightAction(): StateFlow<String> = _swipeRightAction
    override suspend fun setSwipeRightAction(action: String) { _swipeRightAction.value = action }
}

// =============================================================================
// FakeNewsSyncManager
// =============================================================================

class FakeNewsSyncManager : NewsSyncManagerContract {
    var pushPendingResult: Result<Int> = Result.success(0)
    var fullSyncResult: Result<Unit> = Result.success(Unit)
    var pullUpdatesResult: Result<Unit> = Result.success(Unit)
    val pendingSyncCountFlow = MutableStateFlow(0)

    val pushPendingCalls = mutableListOf<String>()
    val fullSyncCalls = mutableListOf<String>()

    /** AND-727: qué valor de `waitForInFlight` trajo cada llamada, en orden. */
    val pushPendingWaitFlags = mutableListOf<Boolean>()

    /**
     * Si se rellena, el push se **queda colgado** hasta que el test lo complete. Sirve para tener
     * un push «en vuelo» de verdad y comprobar qué hace el indicador mientras tanto (AND-727).
     *
     * Con la puerta puesta, la fake imita el cerrojo del [NewsSyncManager] de verdad, que es lo
     * único que hace interesante al caso: el que se encuentra un push en vuelo **se rinde y vuelve
     * en el acto** con `success(0)` salvo que traiga `waitForInFlight`. Sin esto, en el test los
     * dos pushes se quedaban esperando la misma puerta y no se reproducía nada.
     */
    var pushGate: CompletableDeferred<Unit>? = null
    private var pushInFlight = false

    override suspend fun pushPendingChanges(accountId: String, waitForInFlight: Boolean): Result<Int> {
        pushPendingCalls.add(accountId)
        pushPendingWaitFlags.add(waitForInFlight)
        val gate = pushGate
        if (gate != null) {
            if (pushInFlight && !waitForInFlight) return Result.success(0)
            pushInFlight = true
            try {
                gate.await()
            } finally {
                pushInFlight = false
            }
        }
        return pushPendingResult
    }

    override suspend fun pullUpdates(accountId: String): Result<Unit> = pullUpdatesResult

    override suspend fun performFullSync(accountId: String): Result<Unit> {
        fullSyncCalls.add(accountId)
        return fullSyncResult
    }

    override fun observePendingSyncCount(accountId: String): Flow<Int> = pendingSyncCountFlow
}
