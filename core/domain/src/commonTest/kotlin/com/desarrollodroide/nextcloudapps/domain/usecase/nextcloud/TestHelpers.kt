package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.UserRepository
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.news.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

// =============================================================================
// Test data factories
// =============================================================================

fun testAccount(
    id: String = "test-account",
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    appPassword: String = "app-password-123"
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    appPassword = appPassword
)

fun testCredentials(
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    password: String = "password123"
) = SavedCredentials(
    serverUrl = serverUrl,
    username = username,
    password = password
)

// =============================================================================
// FakeAuthRepository
// =============================================================================

class FakeAuthRepository : AuthRepository {

    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    var currentSessionInfoResult: SessionInfo? = null
    override fun currentSessionInfo(): SessionInfo? = currentSessionInfoResult

    var loginDirectResult: AuthResult = AuthResult.Success(testAccount())
    var startLoginFlowResult: AuthResult = AuthResult.Success(testAccount())
    var pollLoginFlowResult: PollResponse? = null
    var createAccountResult: NextcloudAccount = testAccount()
    var verifyServerResult: Boolean = true
    var currentSession: NextcloudAccount? = null
    var validateSessionResult: Boolean = true
    var savedCredentials: SavedCredentials? = null

    val loginDirectCalls = mutableListOf<Triple<String, String, String>>()
    val startLoginFlowCalls = mutableListOf<String>()
    val pollLoginFlowCalls = mutableListOf<Pair<String, String>>()
    val saveSessionCalls = mutableListOf<NextcloudAccount>()
    val clearSessionCalls = mutableListOf<Unit>()
    val clearPersistedSessionCalls = mutableListOf<Unit>()
    val saveCredentialsCalls = mutableListOf<SavedCredentials>()
    val clearSavedCredentialsCalls = mutableListOf<Unit>()
    val verifyServerCalls = mutableListOf<String>()

    override suspend fun exchangeOneTimePassword(serverUrl: String, loginName: String, oneTimePassword: String) =
        Result.failure<String>(NotImplementedError())

    override suspend fun loginDirect(serverUrl: String, username: String, password: String): AuthResult {
        loginDirectCalls.add(Triple(serverUrl, username, password))
        return loginDirectResult
    }

    override suspend fun startLoginFlow(serverUrl: String): AuthResult {
        startLoginFlowCalls.add(serverUrl)
        return startLoginFlowResult
    }

    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? {
        pollLoginFlowCalls.add(pollEndpoint to token)
        return pollLoginFlowResult
    }

    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String): NextcloudAccount {
        return createAccountResult
    }

    override suspend fun verifyServer(serverUrl: String): Boolean {
        verifyServerCalls.add(serverUrl)
        return verifyServerResult
    }

    var validateServerResult: com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Valid(
            version = "33.0.2.2",
            versionString = "33.0.2",
            productName = "Nextcloud",
        )
    val validateServerCalls = mutableListOf<String>()

    override suspend fun validateServer(
        serverUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult {
        validateServerCalls.add(serverUrl)
        return validateServerResult
    }

    var probeLoginEndpointResult: com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Valid(
            version = "",
            versionString = "",
            productName = "",
        )
    val probeLoginEndpointCalls = mutableListOf<String>()

    override suspend fun probeLoginEndpoint(
        pollEndpointUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult {
        probeLoginEndpointCalls.add(pollEndpointUrl)
        return probeLoginEndpointResult
    }

    override suspend fun getCurrentSession(): NextcloudAccount? = currentSession

    /** DATA-44: un test puede hacer que guardar la sesión falle. */
    var saveSessionResult: Result<Unit> = Result.success(Unit)

    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> {
        saveSessionCalls.add(account)
        if (saveSessionResult.isFailure) return saveSessionResult
        _sessionState.value = account
        return saveSessionResult
    }

    override suspend fun clearSession() {
        clearSessionCalls.add(Unit)
        _sessionState.value = null
    }

    override suspend fun clearPersistedSession() {
        clearPersistedSessionCalls.add(Unit)
    }

    override suspend fun validateSession(): Boolean = validateSessionResult

    override suspend fun saveCredentials(credentials: SavedCredentials) {
        saveCredentialsCalls.add(credentials)
        savedCredentials = credentials
    }

    override suspend fun getSavedCredentials(): SavedCredentials? = savedCredentials

    override suspend fun clearSavedCredentials() {
        clearSavedCredentialsCalls.add(Unit)
        savedCredentials = null
    }

    override suspend fun updateRememberCredentialsState(remember: Boolean) {}
}

// =============================================================================
// Minimal FakeBoardRepository (only what SessionUseCase needs)
// =============================================================================

class FakeBoardRepository : BoardRepository {
    val clearLocalCacheCalls = mutableListOf<Unit>()
    val clearBoardsCacheCalls = mutableListOf<Unit>()

    /** COMMON-7: permite simular que un paso del logout revienta. */
    var clearLocalCacheThrows = false
    override suspend fun clearLocalCache() {
        clearLocalCacheCalls.add(Unit)
        if (clearLocalCacheThrows) throw RuntimeException("boom")
    }
    override suspend fun clearBoardsCache() { clearBoardsCacheCalls.add(Unit) }

    // Stubs for interface compliance
    override fun observeBoards(account: NextcloudAccount) = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observeBoard(account: NextcloudAccount, boardId: Int) = flowOf<com.desarrollodroide.nextcloudapps.model.deck.Board?>(null)
    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): com.desarrollodroide.nextcloudapps.model.deck.Board? = null
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override suspend fun mergeAndSaveBoards(serverBoards: List<com.desarrollodroide.nextcloudapps.model.deck.Board>) = Result.success(Unit)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int) = Result.success(false)
    override suspend fun hasPendingOperations() = false
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String) =
        Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest) =
        Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int) = Result.success(Unit)
    override suspend fun cloneBoard(account: NextcloudAccount, boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean) =
        Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun hasCachedBoards() = false
    override suspend fun getPendingCreateBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun getPendingUpdateBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun getPendingDeleteBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun replacePendingBoard(oldId: Int, newBoard: com.desarrollodroide.nextcloudapps.model.deck.Board) {}
    override suspend fun markBoardAsSynced(boardId: Int) {}

    /** QA-A5-01: ids a los que se les deshizo el borrado. */
    val borradosDeshechos = mutableListOf<Int>()
    override suspend fun undoPendingBoardDelete(boardId: Int) {
        borradosDeshechos += boardId
    }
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
    override suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String) =
        Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
    override suspend fun updateLabel(account: NextcloudAccount, boardId: Int, labelId: Int, title: String, color: String) =
        Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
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
// Minimal FakeNewsRepository (only what SessionUseCase needs)
// =============================================================================

class FakeNewsRepository : NewsRepository {

    /** QA-A13-04 */
    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long): NewsItem? = null
    val clearLocalCacheCalls = mutableListOf<Unit>()

    override suspend fun clearLocalCache() { clearLocalCacheCalls.add(Unit) }

    // Stubs for other methods
    override suspend fun getFolders(account: NextcloudAccount) = Result.success(emptyList<NewsFolder>())
    override suspend fun createFolder(account: NextcloudAccount, name: String) = Result.failure<NewsFolder>(NotImplementedError())
    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long) = Result.success(Unit)
    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String) = Result.success(Unit)
    override suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long) = Result.success(Unit)
    override suspend fun getFeeds(account: NextcloudAccount) = Result.success(emptyList<NewsFeed>())
    override suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long?) = Result.failure<NewsFeed>(NotImplementedError())
    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long) = Result.success(Unit)
    override suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?) = Result.success(Unit)
    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String) = Result.success(Unit)
    override suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long) = Result.success(Unit)
    override suspend fun getItems(account: NextcloudAccount, batchSize: Int, offset: Long, type: NewsItemType, id: Long, getRead: Boolean, oldestFirst: Boolean) = Result.success(emptyList<NewsItem>())
    override suspend fun getUnreadItems(account: NextcloudAccount) = Result.success(emptyList<NewsItem>())
    override suspend fun getStarredItems(account: NextcloudAccount) = Result.success(emptyList<NewsItem>())
    override suspend fun getUpdatedItems(account: NextcloudAccount, lastModified: Long, type: NewsItemType, id: Long) = Result.success(emptyList<NewsItem>())
    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markMultipleItemsStarred(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markMultipleItemsUnstarred(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long) = Result.success(Unit)

    /** QA-A4-01: alcance exacto. */
    val marcadosPorId = mutableListOf<Long>()
    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        marcadosPorId += itemIds
        return Result.success(Unit)
    }
    override suspend fun getVersion(account: NextcloudAccount) = Result.success("15.3.0")
    override suspend fun getStatus(account: NextcloudAccount) = Result.success(NewsStatus("15.3.0", NewsWarnings(false, false)))
    override fun observeFolders(account: NextcloudAccount) = flowOf(emptyList<NewsFolder>())
    override fun observeFeeds(account: NextcloudAccount) = flowOf(emptyList<NewsFeed>())
    override fun observeItems(account: NextcloudAccount, type: NewsItemType, id: Long) = flowOf(emptyList<NewsItem>())
    override fun observeUnreadItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())
    override fun observeStarredItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())
    override fun observeStarredCount(account: NextcloudAccount) = flowOf(0)
    override suspend fun performInitialSync(account: NextcloudAccount, onProgress: ((itemsSynced: Int) -> Unit)?) = Result.success(Unit)
    override suspend fun syncItems(account: NextcloudAccount, lastModified: Long) = Result.success(Unit)
}

// =============================================================================
// FakeUserRepository
// =============================================================================

class FakeUserRepository : UserRepository {

    var searchUsersResult: Result<List<User>> = Result.success(emptyList())
    val searchUsersCalls = mutableListOf<Triple<NextcloudAccount, String, Int>>()

    override suspend fun searchUsers(account: NextcloudAccount, query: String, limit: Int): Result<List<User>> {
        searchUsersCalls.add(Triple(account, query, limit))
        return searchUsersResult
    }
}
