package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.news.*
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import kotlinx.coroutines.CompletableDeferred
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
    displayName: String? = "Test User",
    email: String? = "test@example.com",
    appPassword: String = "app-password-123",
    avatarUrl: String? = null
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    displayName = displayName,
    email = email,
    appPassword = appPassword,
    avatarUrl = avatarUrl
)

fun testCredentials(
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    password: String = "password123",
    rememberCredentials: Boolean = true
) = SavedCredentials(
    serverUrl = serverUrl,
    username = username,
    password = password,
    rememberCredentials = rememberCredentials
)

// =============================================================================
// FakeAuthRepository
// =============================================================================

class FakeAuthRepository : AuthRepository {

    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    override fun currentSessionInfo(): SessionInfo? = null

    var loginDirectResult: AuthResult = AuthResult.Success(testAccount())
    var startLoginFlowResult: AuthResult = AuthResult.Success(testAccount())
    var pollLoginFlowResult: PollResponse? = null
    var createAccountResult: NextcloudAccount = testAccount()
    var verifyServerResult: Boolean = true
    var currentSession: NextcloudAccount? = null
    var validateSessionResult: Boolean = true
    var savedCredentials: SavedCredentials? = null
    /** Null = it is a Nextcloud and answers from the address it is asked at. */
    var validateServerResult: ServerValidationResult? = null
    var probeLoginEndpointResult: ServerValidationResult? = null

    fun validAt(serverUrl: String) = ServerValidationResult.Valid(
        serverUrl = serverUrl,
        version = "33.0.0",
        versionString = "33.0.0",
        productName = "Nextcloud",
    )

    val loginDirectCalls = mutableListOf<Triple<String, String, String>>()
    val startLoginFlowCalls = mutableListOf<String>()
    val pollLoginFlowCalls = mutableListOf<Pair<String, String>>()
    val saveSessionCalls = mutableListOf<NextcloudAccount>()
    val clearSessionCalls = mutableListOf<Unit>()
    val saveCredentialsCalls = mutableListOf<SavedCredentials>()
    val clearSavedCredentialsCalls = mutableListOf<Unit>()
    val validateServerCalls = mutableListOf<String>()
    val probeLoginEndpointCalls = mutableListOf<String>()

    /** Exchange of the one-time code for an app password. */
    val exchangeOneTimeCalls = mutableListOf<Triple<String, String, String>>()
    var exchangeOneTimeResult: Result<String> = Result.success("app-password-canjeada")

    override suspend fun exchangeOneTimePassword(
        serverUrl: String,
        loginName: String,
        oneTimePassword: String
    ): Result<String> {
        exchangeOneTimeCalls.add(Triple(serverUrl, loginName, oneTimePassword))
        return exchangeOneTimeResult
    }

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

    /**
     * The fake builds the account **from what the `PollResponse` carries**, like the real one: the
     * QR password is used AS IS as the app password, without exchanging it. Always returning a
     * fixed account would hide exactly that.
     */
    val createAccountCalls = mutableListOf<PollResponse>()
    var overrideCreatedAccount: NextcloudAccount? = null

    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String, ownsAppPassword: Boolean): NextcloudAccount {
        createAccountCalls.add(pollResponse)
        return overrideCreatedAccount ?: createAccountResult.copy(
            serverUrl = pollResponse.server.ifBlank { originalServerUrl },
            username = pollResponse.loginName,
            appPassword = pollResponse.appPassword,
            ownsAppPassword = ownsAppPassword
        )
    }

    override suspend fun validateServer(serverUrl: String): ServerValidationResult {
        validateServerCalls.add(serverUrl)
        return validateServerResult ?: validAt(serverUrl)
    }

    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult {
        probeLoginEndpointCalls.add(pollEndpointUrl)
        return probeLoginEndpointResult ?: validAt(pollEndpointUrl)
    }

    override suspend fun getCurrentSession(): NextcloudAccount? = currentSession

    /** A test can make saving the session fail. */
    var saveSessionResult: Result<Unit> = Result.success(Unit)

    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> {
        saveSessionCalls.add(account)
        if (saveSessionResult.isFailure) return saveSessionResult
        _sessionState.value = account
        return saveSessionResult
    }

    override suspend fun revokeAppPassword(account: NextcloudAccount) = Unit
    override suspend fun clearSession() {
        clearSessionCalls.add(Unit)
        _sessionState.value = null
    }

    var isAcceptedResult = true
    override suspend fun isAccepted(account: NextcloudAccount) = isAcceptedResult

    var localDataOwner: NextcloudAccount? = null
    override suspend fun localDataOwner(): NextcloudAccount? = localDataOwner
    override suspend fun isLocalDataFromAnotherAccount(account: NextcloudAccount) =
        localDataOwner?.let { it.username != account.username || it.serverUrl != account.serverUrl } ?: false
    override suspend fun setLocalDataOwner(account: NextcloudAccount?) { localDataOwner = account }


    /** If set, `validateSession` does not answer until it is completed: a server that cannot be reached. */
    var validateSessionGate: CompletableDeferred<Unit>? = null
    var validateSessionCalls = 0

    override suspend fun validateSession(): Boolean {
        validateSessionCalls++
        validateSessionGate?.await()
        return validateSessionResult
    }

    override suspend fun saveCredentials(credentials: SavedCredentials) {
        saveCredentialsCalls.add(credentials)
        savedCredentials = credentials
    }

    override suspend fun getSavedCredentials(): SavedCredentials? = savedCredentials

    override suspend fun clearSavedCredentials() {
        clearSavedCredentialsCalls.add(Unit)
        savedCredentials = null
    }
}

// =============================================================================
// Minimal FakeBoardRepository (only for SessionUseCase.logout)
// =============================================================================

class MinimalFakeBoardRepository : BoardRepository {
    val clearLocalCacheCalls = mutableListOf<Unit>()
    val clearBoardsCacheCalls = mutableListOf<Unit>()

    override suspend fun clearLocalCache() { clearLocalCacheCalls.add(Unit) }
    override suspend fun clearBoardsCache() { clearBoardsCacheCalls.add(Unit) }

    // Stubs for interface compliance
    override fun observeBoards(account: NextcloudAccount) = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())

    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): com.desarrollodroide.nextcloudapps.model.deck.Board? = null
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override suspend fun mergeAndSaveBoards(serverBoards: List<com.desarrollodroide.nextcloudapps.model.deck.Board>) = Result.success(Unit)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int) = Result.success(false)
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

    override fun observePendingCreateBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observePendingUpdateBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observePendingDeleteBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override suspend fun shareBoard(account: NextcloudAccount, boardId: Int, participant: com.desarrollodroide.nextcloudapps.model.User) = Result.success(Unit)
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
// Minimal FakeNewsRepository (only for SessionUseCase.logout)
// =============================================================================

class MinimalFakeNewsRepository : NewsRepository {
    val clearLocalCacheCalls = mutableListOf<Unit>()

    override suspend fun clearLocalCache() { clearLocalCacheCalls.add(Unit) }

    override suspend fun createFolder(account: NextcloudAccount, name: String) = Result.failure<NewsFolder>(NotImplementedError())
    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long) = Result.success(Unit)
    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String) = Result.success(Unit)
    override suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long) = Result.success(Unit)

    override suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long?) = Result.failure<NewsFeed>(NotImplementedError())
    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long) = Result.success(Unit)
    override suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?) = Result.success(Unit)
    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String) = Result.success(Unit)
    override suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long) = Result.success(Unit)

    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)

    override suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long) = Result.success(Unit)
    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> =
        Result.success(Unit)
    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long) = null
    override suspend fun getStoredIds(account: NextcloudAccount, itemIds: List<Long>): Set<Long> = itemIds.toSet()

    override fun observeFolders(account: NextcloudAccount) = flowOf(emptyList<NewsFolder>())
    override fun observeFeeds(account: NextcloudAccount) = flowOf(emptyList<NewsFeed>())
    override fun observeItems(account: NextcloudAccount, type: NewsItemType, id: Long) = flowOf(emptyList<NewsItem>())
    override fun observeUnreadItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())

    override fun observeStarredCount(account: NextcloudAccount) = flowOf(0)
    override suspend fun performInitialSync(account: NextcloudAccount, onProgress: ((itemsSynced: Int) -> Unit)?) = Result.success(Unit)
}
