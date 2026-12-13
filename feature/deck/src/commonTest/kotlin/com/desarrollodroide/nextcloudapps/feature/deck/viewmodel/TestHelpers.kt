package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.UserRepository
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.deck.*
import com.desarrollodroide.nextcloudapps.model.news.*
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import kotlinx.coroutines.CompletableDeferred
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
    displayName: String? = "Test User",
    appPassword: String = "app-password-123"
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    displayName = displayName,
    email = null,
    appPassword = appPassword,
    avatarUrl = null
)

fun testBoard(
    id: Int = 1,
    title: String = "Test Board",
    color: String = "0087C5",
    archived: Boolean = false,
    labels: List<Label> = emptyList(),
    users: List<Owner> = emptyList(),
    stacks: List<Stack> = emptyList()
) = Board(
    id = id,
    title = title,
    owner = Owner("testuser", "testuser", "Test User"),
    color = color,
    archived = archived,
    labels = labels,
    acl = emptyList(),
    permissions = Permissions(true, true, true, true),
    users = users,
    stacks = stacks,
    lastModified = 1000L
)

fun testStack(
    id: Int = 10,
    title: String = "Test Stack",
    boardId: Int = 1,
    order: Int = 0,
    cards: List<Card> = emptyList()
) = Stack(
    id = id,
    title = title,
    boardId = boardId,
    lastModified = 1000L,
    cards = cards,
    order = order
)

fun testCard(
    id: Int = 1,
    title: String = "Test Card",
    description: String? = null,
    stackId: Int = 10,
    order: Int = 0,
    archived: Boolean = false,
    done: String? = null,
    duedate: String? = null,
    owner: String = "testuser",
    lastModified: Long = 1000L,
    createdAt: Long = 1000L
) = Card(
    id = id,
    title = title,
    description = description,
    stackId = stackId,
    order = order,
    archived = archived,
    done = done,
    duedate = duedate,
    owner = owner,
    lastModified = lastModified,
    createdAt = createdAt
)

fun testLabel(
    id: Int = 1,
    title: String = "Test Label",
    color: String = "31CC7C",
    boardId: Int = 1
) = Label(id = id, title = title, color = color, boardId = boardId)

// =============================================================================
// FakeAuthRepository
// =============================================================================

class FakeAuthRepository : AuthRepository {
    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    override fun currentSessionInfo(): SessionInfo? = null

    var currentSession: NextcloudAccount? = null
    var validateSessionResult: Boolean = true

    fun setSessionState(account: NextcloudAccount?) {
        _sessionState.value = account
        currentSession = account
    }

    override suspend fun getCurrentSession(): NextcloudAccount? = currentSession
    override suspend fun validateSession(): Boolean = validateSessionResult
    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> = Result.success(Unit)
    override suspend fun clearSession() { _sessionState.value = null; currentSession = null }
    override suspend fun clearPersistedSession() {}
    override suspend fun exchangeOneTimePassword(serverUrl: String, loginName: String, oneTimePassword: String) =
        Result.failure<String>(NotImplementedError())

    override suspend fun loginDirect(serverUrl: String, username: String, password: String) =
        AuthResult.Error("Not implemented in fake")
    override suspend fun startLoginFlow(serverUrl: String) =
        AuthResult.Error("Not implemented in fake")
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = null
    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String) =
        testAccount()
    override suspend fun verifyServer(serverUrl: String) = true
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
// FakeBoardRepository
// =============================================================================

class FakeBoardRepository : BoardRepository {
    val boardsFlow = MutableStateFlow<List<Board>>(emptyList())
    var boardById: Board? = null
    var createBoardResult: Result<Board> = Result.success(testBoard())
    var updateBoardResult: Result<Board> = Result.success(testBoard())
    var deleteBoardResult: Result<Unit> = Result.success(Unit)
    var cloneBoardResult: Result<Board> = Result.success(testBoard())
    var fetchBoardsResult: Result<List<Board>> = Result.success(emptyList())
    var refreshBoardResult: Result<Boolean> = Result.success(true)
    /** Si está puesto, `refreshBoard` no contesta hasta que se complete: una red lenta o caída. */
    var refreshBoardGate: CompletableDeferred<Unit>? = null
    var shareBoardResult: Result<Unit> = Result.success(Unit)
    var activityResult: Result<List<Activity>> = Result.success(emptyList())
    var createLabelResult: Result<Label> = Result.success(testLabel())

    val createBoardCalls = mutableListOf<Pair<String, String>>() // title, color
    val deleteBoardCalls = mutableListOf<Int>()
    val updateBoardCalls = mutableListOf<Pair<Int, UpdateBoardRequest>>()

    override fun observeBoards(account: NextcloudAccount) = boardsFlow
    override fun observeBoard(account: NextcloudAccount, boardId: Int) = flowOf(boardById)
    override suspend fun getBoard(account: NextcloudAccount, boardId: Int) = boardById
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount) = fetchBoardsResult
    override suspend fun mergeAndSaveBoards(serverBoards: List<Board>) = Result.success(Unit)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int): Result<Boolean> {
        refreshBoardGate?.await()
        return refreshBoardResult
    }
    override suspend fun hasPendingOperations() = false
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board> {
        createBoardCalls.add(title to color)
        return createBoardResult
    }
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest): Result<Board> {
        updateBoardCalls.add(boardId to request)
        return updateBoardResult
    }
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int): Result<Unit> {
        deleteBoardCalls.add(boardId)
        return deleteBoardResult
    }
    override suspend fun cloneBoard(account: NextcloudAccount, boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean) = cloneBoardResult

    override suspend fun clearBoardsCache() {}
    override suspend fun clearLocalCache() {}
    override suspend fun hasCachedBoards() = boardsFlow.value.isNotEmpty()

    override suspend fun getPendingCreateBoards() = emptyList<Board>()
    override suspend fun getPendingUpdateBoards() = emptyList<Board>()
    override suspend fun getPendingDeleteBoards() = emptyList<Board>()
    override suspend fun replacePendingBoard(oldId: Int, newBoard: Board) {}
    override suspend fun markBoardAsSynced(boardId: Int) {}

    /** QA-A5-01 */
    val borradosDeshechos = mutableListOf<Int>()
    override suspend fun undoPendingBoardDelete(boardId: Int) {
        borradosDeshechos += boardId
    }
    override suspend fun deletePendingBoard(boardId: Int) {}
    override suspend fun getPendingCreateBoardsCount() = 0
    override suspend fun getPendingUpdateBoardsCount() = 0
    override suspend fun getPendingDeleteBoardsCount() = 0
    override fun observePendingCreateBoards() = flowOf(emptyList<Board>())
    override fun observePendingUpdateBoards() = flowOf(emptyList<Board>())
    override fun observePendingDeleteBoards() = flowOf(emptyList<Board>())

    override suspend fun shareBoard(account: NextcloudAccount, boardId: Int, userName: String) = shareBoardResult
    override suspend fun removeUserFromBoard(account: NextcloudAccount, boardId: Int, aclId: Int) = Result.success(Unit)
    override suspend fun updateBoardPermissions(account: NextcloudAccount, boardId: Int, aclId: Int, canEdit: Boolean, canShare: Boolean, canManage: Boolean) = Result.success(Unit)
    override suspend fun transferBoardOwnership(account: NextcloudAccount, boardId: Int, newOwnerUid: String) = Result.success(Unit)

    override suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String) = createLabelResult
    override suspend fun updateLabel(account: NextcloudAccount, boardId: Int, labelId: Int, title: String, color: String) = Result.success(testLabel())
    override suspend fun deleteLabel(account: NextcloudAccount, boardId: Int, labelId: Int) = Result.success(Unit)
    override suspend fun getPendingCreateLabels() = emptyList<Label>()
    override suspend fun getPendingUpdateLabels() = emptyList<Label>()
    override suspend fun getPendingDeleteLabels() = emptyList<Label>()
    override suspend fun replacePendingLabel(oldId: Int, newLabel: Label) {}
    override suspend fun markLabelAsSynced(labelId: Int) {}
    override suspend fun deletePendingLabel(labelId: Int) {}
    override fun observePendingCreateLabels() = flowOf(emptyList<Label>())
    override fun observePendingUpdateLabels() = flowOf(emptyList<Label>())
    override fun observePendingDeleteLabels() = flowOf(emptyList<Label>())

    override suspend fun getBoardActivity(boardId: Int) = activityResult
    override suspend fun getCardActivity(cardId: Int) = activityResult
}

// =============================================================================
// FakeStackRepository
// =============================================================================

class FakeStackRepository : StackRepository {

    /** COMMON-8: contador del barrido de ETag de stacks que hace el logout. */
    var clearAllStacksEtagsCalls = 0
    override suspend fun clearAllStacksEtags() { clearAllStacksEtagsCalls++ }
    val stacksFlow = MutableStateFlow<List<Stack>>(emptyList())
    var getStacksResult: Result<List<Stack>> = Result.success(emptyList())
    var createStackResult: Result<Stack> = Result.success(testStack())
    var deleteStackResult: Result<Unit> = Result.success(Unit)
    var updateStackResult: Result<Stack> = Result.success(testStack())

    override fun observeStacks(boardId: Int): Flow<List<Stack>> = stacksFlow
    /** Tableros pedidos a `getStacks`, en orden (F11). */
    val getStacksCalls = mutableListOf<Int>()
    override suspend fun getStacks(account: NextcloudAccount, boardId: Int): Result<List<Stack>> {
        getStacksCalls.add(boardId)
        return getStacksResult
    }
    override suspend fun refreshStacks(account: NextcloudAccount, boardId: Int) = Result.success(Unit)
    override suspend fun createStack(account: NextcloudAccount, boardId: Int, title: String, order: Int) = createStackResult
    /** QA-A5-11: (stackId, order) de cada `updateStack`. */
    val updateStackCalls = mutableListOf<Pair<Int, Int?>>()
    override suspend fun updateStack(account: NextcloudAccount, boardId: Int, stackId: Int, request: UpdateStackRequest): Result<Stack> {
        updateStackCalls += stackId to request.order
        return updateStackResult
    }
    override suspend fun deleteStack(account: NextcloudAccount, boardId: Int, stackId: Int) = deleteStackResult
    /** Orden escrito en local de una vez, antes de subir nada: (boardId, ids en orden). */
    val applyLocalOrderCalls = mutableListOf<Pair<Int, List<Int>>>()
    /** Cuántos `updateStack` había ya cuando se escribió el orden local. */
    var updateCallsWhenLocalOrderApplied = -1
    override suspend fun applyLocalOrder(boardId: Int, orderedStackIds: List<Int>) {
        applyLocalOrderCalls += boardId to orderedStackIds
        updateCallsWhenLocalOrderApplied = updateStackCalls.size
    }

    override suspend fun hasPendingOperations(boardId: Int) = false
    override suspend fun getPendingCreateStacks(boardId: Int) = emptyList<Stack>()
    override suspend fun getPendingUpdateStacks(boardId: Int) = emptyList<Stack>()
    override suspend fun getPendingDeleteStacks(boardId: Int) = emptyList<Stack>()
    override suspend fun getPendingCreateStacksCount(boardId: Int) = 0
    override suspend fun getPendingUpdateStacksCount(boardId: Int) = 0
    override suspend fun getPendingDeleteStacksCount(boardId: Int) = 0
    override suspend fun getTotalPendingCreateStacksCount() = 0
    override suspend fun getTotalPendingUpdateStacksCount() = 0
    override suspend fun getTotalPendingDeleteStacksCount() = 0
    override fun observePendingCreateStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observePendingUpdateStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observePendingDeleteStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observeAllPendingCreateStacks() = flowOf(emptyList<Stack>())
    override fun observeAllPendingUpdateStacks() = flowOf(emptyList<Stack>())
    override fun observeAllPendingDeleteStacks() = flowOf(emptyList<Stack>())
    override suspend fun markStackAsSynced(stackId: Int) {}

    /** QA-A5-02 */
    val borradosDeListaDeshechos = mutableListOf<Int>()
    override suspend fun undoPendingStackDelete(stackId: Int) {
        borradosDeListaDeshechos += stackId
    }
    override suspend fun replacePendingStack(oldId: Int, newStack: Stack) {}
    override suspend fun deletePendingStack(stackId: Int) {}
    override suspend fun clearStacksCache(boardId: Int) {}
    override suspend fun hasLocalCards(boardId: Int) = false
    var fetchArchivedCardsResult: Result<Unit> = Result.success(Unit)
    override suspend fun fetchArchivedCards(boardId: Int) = fetchArchivedCardsResult
    override suspend fun getStackIdForCard(cardId: Int) = 10
    /** DATA-20: sin stacks locales sembrados no hay gemelo posible, así que la sync crea siempre. */
    override suspend fun getLocalStackIds(boardId: Int): Set<Int> = emptySet()

}

// =============================================================================
// FakeCardRepository
// =============================================================================

class FakeCardRepository : CardRepository {
    val allCardsFlow = MutableStateFlow<List<Card>>(emptyList())
    var boardIdForStackResult: Int = 1
    var createCardResult: Result<Card> = Result.success(testCard())
    var updateCardResult: Result<Card> = Result.success(testCard())
    var deleteCardResult: Result<Unit> = Result.success(Unit)
    var reorderCardResult: Result<List<Card>> = Result.success(emptyList())
    var assignUserResult: Result<AssignedUser> = Result.success(
        AssignedUser(1, Owner("testuser", "testuser", "Test User"), 0)
    )

    override fun observeAllCards(): Flow<List<Card>> = allCardsFlow
    override suspend fun getBoardIdForStack(stackId: Int): Int = boardIdForStackResult
    override fun observeCardsWithDueDate() = flowOf(emptyList<Card>())
    override suspend fun getCardsWithDueDate() = emptyList<Card>()
    override suspend fun getAllCards() = allCardsFlow.value

    override suspend fun getCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int) =
        Result.success(allCardsFlow.value.firstOrNull { it.id == cardId } ?: testCard(id = cardId))
    /** Cada `createCard`: (boardId, stackId, request). Lo que se manda, no lo que se contesta. */
    val createCardCalls = mutableListOf<Triple<Int, Int, CreateCardRequest>>()
    /** Si está puesto, `createCard` no contesta hasta que se complete: una red lenta. */
    var createCardGate: CompletableDeferred<Unit>? = null
    override suspend fun createCard(account: NextcloudAccount, boardId: Int, stackId: Int, request: CreateCardRequest): Result<Card> {
        createCardCalls.add(Triple(boardId, stackId, request))
        createCardGate?.await()
        return createCardResult
    }
    override suspend fun cloneCard(account: NextcloudAccount, targetBoardId: Int, targetStackId: Int, cardId: Int) = createCardResult
    val updateCardRequests = mutableListOf<UpdateCardRequest>()
    /** (boardId, stackId, cardId) de cada `updateCard`, en el mismo orden que [updateCardRequests]. */
    val updateCardTargets = mutableListOf<Triple<Int, Int, Int>>()
    override suspend fun updateCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, request: UpdateCardRequest): Result<Card> {
        updateCardRequests.add(request)
        updateCardTargets.add(Triple(boardId, stackId, cardId))
        return updateCardResult
    }
    override suspend fun deleteCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int) = deleteCardResult
    override suspend fun reorderCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int) = reorderCardResult
    override suspend fun assignUserToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String) = assignUserResult
    override suspend fun unassignUserFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String) = Result.success(Unit)
    override suspend fun assignLabelToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int) = Result.success(Unit)
    override suspend fun removeLabelFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int) = Result.success(Unit)

    override suspend fun hasPendingOperations() = false
    override suspend fun getPendingCreateCards() = emptyList<Card>()
    override suspend fun getPendingUpdateCards() = emptyList<Card>()
    override suspend fun getPendingUpdateFields(cardId: Int): Set<String> = emptySet()
    override suspend fun getPendingDeleteCards() = emptyList<Card>()
    override suspend fun getPendingCreateCardsCount() = 0
    override suspend fun getPendingUpdateCardsCount() = 0
    override suspend fun getPendingDeleteCardsCount() = 0
    override fun observePendingCreateCards() = flowOf(emptyList<Card>())
    override fun observePendingUpdateCards() = flowOf(emptyList<Card>())
    override fun observePendingDeleteCards() = flowOf(emptyList<Card>())
    override suspend fun replacePendingCard(oldId: Int, newCard: Card) {}
    override suspend fun markCardAsSynced(cardId: Int) {}
    override suspend fun deletePendingCard(cardId: Int) {}
    override suspend fun getPendingAssignUsers() = emptyList<AssignedUser>()
    override suspend fun getPendingUnassignUsers() = emptyList<AssignedUser>()
    override fun observePendingAssignUsers() = flowOf(emptyList<AssignedUser>())
    override fun observePendingUnassignUsers() = flowOf(emptyList<AssignedUser>())
    override suspend fun markAssignedUserAsSynced(cardId: Int, participantUid: String) {}
    override suspend fun deletePendingAssignedUser(cardId: Int, participantUid: String) {}
}

// =============================================================================
// FakeDeckPreferencesRepository
// =============================================================================

class FakeDeckPreferencesRepository : DeckPreferencesRepository {
    private val _compactMode = MutableStateFlow(false)
    private val _showCardCoverImages = MutableStateFlow(true)
    private val _showArchivedCards = MutableStateFlow(false)
    private val _offlineBoards = MutableStateFlow<Set<Int>>(emptySet())

    override fun getCompactMode(): StateFlow<Boolean> = _compactMode
    override suspend fun setCompactMode(enabled: Boolean) { _compactMode.value = enabled }
    override fun getShowCardCoverImages(): StateFlow<Boolean> = _showCardCoverImages
    override suspend fun setShowCardCoverImages(enabled: Boolean) { _showCardCoverImages.value = enabled }
    override fun getShowArchivedCards(): StateFlow<Boolean> = _showArchivedCards
    override suspend fun setShowArchivedCards(enabled: Boolean) { _showArchivedCards.value = enabled }
    override fun observeOfflineBoards(): Flow<Set<Int>> = _offlineBoards
    override suspend fun addOfflineBoard(boardId: Int) { _offlineBoards.value = _offlineBoards.value + boardId }
    override suspend fun removeOfflineBoard(boardId: Int) { _offlineBoards.value = _offlineBoards.value - boardId }
    override suspend fun isOfflineBoard(boardId: Int) = boardId in _offlineBoards.value
    override suspend fun setLastBoardsSyncNotModified(timestamp: Long) {}
    override fun getLastBoardsSyncNotModified(): Long = 0L
    override suspend fun clearBoardsSyncNotModified() {}
}

// =============================================================================
// FakeUserRepository
// =============================================================================

class FakeUserRepository : UserRepository {
    var searchResult: Result<List<User>> = Result.success(emptyList())

    override suspend fun searchUsers(account: NextcloudAccount, query: String, limit: Int) = searchResult
}

// =============================================================================
// FakeSyncManager
// =============================================================================

class FakeSyncManager : SyncManager {
    var syncResult: Result<Int> = Result.success(0)
    private val _pendingCount = MutableStateFlow(0)

    /** DATA-2: cuántas operaciones quedan pendientes DESPUÉS del drenaje. */
    fun setPendingCount(value: Int) { _pendingCount.value = value }
    private val _pendingItems = MutableStateFlow<List<PendingSyncOperation>>(emptyList())

    override suspend fun syncPendingOperations(account: NextcloudAccount, serverBoards: MutableList<Board>?) = syncResult
    override suspend fun getPendingSyncCount() = _pendingCount.value
    override fun observePendingSyncCount(): Flow<Int> = _pendingCount
    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> = _pendingItems
}

// =============================================================================
// FakeCommentRepository
// =============================================================================

class FakeCommentRepository : CommentRepository {
    var getCommentsResult: Result<List<Comment>> = Result.success(emptyList())
    var createCommentResult: Result<Comment> = Result.success(
        Comment(id = 1, objectId = 1, message = "test", actorId = "testuser", actorType = "users", actorDisplayName = "Test User", creationDateTime = "2024-01-01T00:00:00Z")
    )
    var deleteCommentResult: Result<Unit> = Result.success(Unit)

    override fun observeComments(cardId: Int) = flowOf(emptyList<Comment>())
    override suspend fun getComments(account: NextcloudAccount, cardId: Int, limit: Int, offset: Int) = getCommentsResult
    override suspend fun refreshComments(account: NextcloudAccount, cardId: Int) = getCommentsResult
    override suspend fun createComment(account: NextcloudAccount, cardId: Int, message: String, parentId: Int?) = createCommentResult
    override suspend fun updateComment(account: NextcloudAccount, cardId: Int, commentId: Int, message: String) =
        Result.success(Comment(id = commentId, objectId = cardId, message = message, actorId = "testuser", actorType = "users", actorDisplayName = "Test User", creationDateTime = "2024-01-01T00:00:00Z"))
    override suspend fun deleteComment(account: NextcloudAccount, cardId: Int, commentId: Int) = deleteCommentResult

    override suspend fun getPendingCreateComments() = emptyList<Comment>()
    override suspend fun getPendingUpdateComments() = emptyList<Comment>()
    override suspend fun getPendingDeleteComments() = emptyList<Comment>()
    override fun observePendingCreateComments() = flowOf(emptyList<Comment>())
    override fun observePendingUpdateComments() = flowOf(emptyList<Comment>())
    override fun observePendingDeleteComments() = flowOf(emptyList<Comment>())
    override suspend fun deletePendingComment(commentId: Int) {}
    override suspend fun markCommentAsSynced(oldId: Int, newId: Int, comment: Comment) {}
}

// =============================================================================
// FakeAttachmentRepository
// =============================================================================

class FakeAttachmentRepository : AttachmentRepository {
    var getAttachmentsResult: Result<List<Attachment>> = Result.success(emptyList())
    var deleteAttachmentResult: Result<Unit> = Result.success(Unit)

    override suspend fun getAttachments(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int) = getAttachmentsResult
    override suspend fun uploadAttachment(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, fileName: String, fileData: ByteArray) =
        Result.success(Attachment(id = 1, cardId = cardId, type = "file", data = fileName, createdAt = 0, lastModified = 0, createdBy = "testuser", deletedAt = 0))
    override suspend fun deleteAttachment(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, attachmentId: Int, type: String) = deleteAttachmentResult
}

// =============================================================================
// MinimalFakeNewsRepository (for SessionUseCase)
// =============================================================================

class MinimalFakeNewsRepository : NewsRepository {
    override suspend fun getFolders(account: NextcloudAccount) = Result.success(emptyList<NewsFolder>())
    override suspend fun createFolder(account: NextcloudAccount, name: String) = Result.success(NewsFolder(id = 1, name = name))
    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long) = Result.success(Unit)
    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String) = Result.success(Unit)
    override suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long) = Result.success(Unit)
    override suspend fun getFeeds(account: NextcloudAccount) = Result.success(emptyList<NewsFeed>())
    override suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long?) = Result.success(NewsFeed(id = 1, url = url, title = "Feed", faviconLink = null, added = 0L, folderId = folderId ?: 0, unreadCount = 0, ordering = 0, link = null, pinned = false, updateErrorCount = 0, lastUpdateError = null))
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

    /** QA-A4-01 */
    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> =
        Result.success(Unit)
    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long) = null
    override suspend fun getVersion(account: NextcloudAccount) = Result.success("1.0")
    override suspend fun getStatus(account: NextcloudAccount) = Result.success(NewsStatus(version = "1.0", warnings = NewsWarnings()))
    override fun observeFolders(account: NextcloudAccount) = flowOf(emptyList<NewsFolder>())
    override fun observeFeeds(account: NextcloudAccount) = flowOf(emptyList<NewsFeed>())
    override fun observeItems(account: NextcloudAccount, type: NewsItemType, id: Long) = flowOf(emptyList<NewsItem>())
    override fun observeUnreadItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())
    override fun observeStarredItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())
    override fun observeStarredCount(account: NextcloudAccount) = flowOf(0)
    override suspend fun performInitialSync(account: NextcloudAccount, onProgress: ((Int) -> Unit)?) = Result.success(Unit)
    override suspend fun syncItems(account: NextcloudAccount, lastModified: Long) = Result.success(Unit)
    override suspend fun clearLocalCache() {}
}
