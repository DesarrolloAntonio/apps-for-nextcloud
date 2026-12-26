package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.model.deck.*
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

// ── Test data factories ──────────────────────────────────────────────

fun testAccount() = NextcloudAccount(
    id = "test-id",
    serverUrl = "https://test.nextcloud.com",
    username = "testuser",
    displayName = "Test User",
    email = "test@test.com",
    appPassword = "testtoken",
    avatarUrl = null,
    isActive = true
)

fun testCard(
    id: Int = 1,
    stackId: Int = 10,
    title: String = "Test Card",
    description: String? = null,
    order: Int = 0,
    duedate: String? = null,
    archived: Boolean = false,
    done: String? = null,
    attachmentCount: Int? = 0,
    attachments: List<Attachment>? = null
): Card = Card(
    id = id,
    stackId = stackId,
    title = title,
    description = description,
    type = "plain",
    order = order,
    archived = archived,
    done = done,
    duedate = duedate,
    owner = "testuser",
    lastModified = 1000L,
    createdAt = 1000L,
    deletedAt = 0,
    commentsUnread = 0,
    commentsCount = 0,
    attachmentCount = attachmentCount,
    overdue = 0,
    etag = "etag$id",
    labels = null,
    assignedUsers = null,
    attachments = attachments
)

fun testBoard(
    id: Int = 1,
    title: String = "Test Board",
    color: String = "0000FF",
    archived: Boolean = false,
    syncStatus: SyncStatus = SyncStatus.SYNCED
): Board = Board(
    id = id,
    title = title,
    color = color,
    archived = archived,
    owner = Owner("user1", "user1", "User 1"),
    permissions = Permissions(read = true, edit = true, manage = false, share = false),
    lastModified = 1000L,
    etag = "etag$id",
    shared = 0,
    deletedAt = 0,
    labels = emptyList(),
    acl = emptyList(),
    users = emptyList(),
    settings = BoardSettings(notifyDue = "all", calendar = false),
    syncStatus = syncStatus
)

fun testStack(
    id: Int = 1,
    boardId: Int = 1,
    title: String = "Test Stack",
    order: Int = 0
): Stack = Stack(
    id = id,
    boardId = boardId,
    title = title,
    order = order,
    etag = "etag$id",
    lastModified = 1000L,
    deletedAt = 0,
    cards = emptyList()
)

fun testComment(
    id: Int = 1,
    cardId: Int = 1,
    message: String = "Test comment"
): Comment = Comment(
    id = id,
    objectId = cardId,
    message = message,
    actorId = "testuser",
    actorType = "users",
    actorDisplayName = "Test User",
    creationDateTime = "2024-01-01T00:00:00+00:00",
    replyTo = null
)

fun testAttachment(
    id: Int = 1,
    cardId: Int = 1,
    mimetype: String = "image/png"
): Attachment = Attachment(
    id = id,
    cardId = cardId,
    type = "deck_file",
    data = "file.png",
    lastModified = 1000,
    createdAt = 1000,
    createdBy = "testuser",
    deletedAt = 0,
    extendedData = ExtendedData(
        path = "/files/testuser/file.png",
        fileid = 100 + id,
        filesize = 1024L,
        mimetype = mimetype,
        hasPreview = true
    )
)

// ── Fake CardRepository ──────────────────────────────────────────────

class FakeCardRepository : CardRepository {
    var createCardResult: Result<Card> = Result.success(testCard())
    var cloneCardResult: Result<Card> = Result.success(testCard())
    var updateCardResult: Result<Card> = Result.success(testCard())
    var deleteCardResult: Result<Unit> = Result.success(Unit)
    var reorderCardResult: Result<List<Card>> = Result.success(listOf(testCard()))
    var assignUserResult: Result<AssignedUser> = Result.success(
        AssignedUser(1, Owner("user1", "user1", "User 1"), 1)
    )
    var unassignUserResult: Result<Unit> = Result.success(Unit)
    var assignLabelResult: Result<Unit> = Result.success(Unit)
    var removeLabelResult: Result<Unit> = Result.success(Unit)
    var allCards: List<Card> = emptyList()
    var boardIdByStackId: MutableMap<Int, Int> = mutableMapOf()

    // Tracking calls
    val createCardCalls = mutableListOf<CreateCardRequest>()
    val cloneCardCalls = mutableListOf<CloneCallData>()
    val updateCardCalls = mutableListOf<Pair<Int, UpdateCardRequest>>()
    val deleteCardCalls = mutableListOf<Int>()
    val reorderCardCalls = mutableListOf<ReorderCallData>()
    val deletedPendingCardIds = mutableListOf<Int>()
    val syncedCardIds = mutableListOf<Int>()

    data class ReorderCallData(
        val boardId: Int, val stackId: Int, val cardId: Int,
        val order: Int, val newStackId: Int
    )

    override suspend fun createCard(
        account: NextcloudAccount, boardId: Int, stackId: Int, request: CreateCardRequest
    ): Result<Card> {
        createCardCalls.add(request)
        return createCardResult
    }

    data class CloneCallData(val targetBoardId: Int, val targetStackId: Int, val cardId: Int)

    override suspend fun cloneCard(
        account: NextcloudAccount, targetBoardId: Int, targetStackId: Int, cardId: Int
    ): Result<Card> {
        cloneCardCalls.add(CloneCallData(targetBoardId, targetStackId, cardId))
        return cloneCardResult
    }

    override suspend fun updateCard(
        account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, request: UpdateCardRequest
    ): Result<Card> {
        updateCardCalls.add(cardId to request)
        return updateCardResult
    }

    override suspend fun deleteCard(
        account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int
    ): Result<Unit> {
        deleteCardCalls.add(cardId)
        return deleteCardResult
    }

    override suspend fun reorderCard(
        account: NextcloudAccount, boardId: Int, stackId: Int,
        cardId: Int, order: Int, newStackId: Int
    ): Result<List<Card>> {
        reorderCardCalls.add(ReorderCallData(boardId, stackId, cardId, order, newStackId))
        return reorderCardResult
    }

    override suspend fun assignUserToCard(
        account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String
    ) = assignUserResult

    override suspend fun unassignUserFromCard(
        account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String
    ) = unassignUserResult

    override suspend fun assignLabelToCard(
        account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int
    ) = assignLabelResult

    override suspend fun removeLabelFromCard(
        account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int
    ) = removeLabelResult

    override suspend fun getPendingCreateCards() = emptyList<Card>()
    override suspend fun getPendingUpdateCards() = emptyList<Card>()
    override suspend fun getPendingUpdateFields(cardId: Int): Set<String> = emptySet()
    override suspend fun getPendingDeleteCards() = emptyList<Card>()

    override fun observePendingCreateCards() = flowOf(emptyList<Card>())
    override fun observePendingUpdateCards() = flowOf(emptyList<Card>())
    override fun observePendingDeleteCards() = flowOf(emptyList<Card>())
    override suspend fun replacePendingCard(oldId: Int, newCard: Card, sent: Card?) {}
    override suspend fun markCardAsSynced(cardId: Int) { syncedCardIds.add(cardId) }
    override suspend fun deletePendingCard(cardId: Int) { deletedPendingCardIds.add(cardId) }
    override suspend fun getBoardIdForStack(stackId: Int) = boardIdByStackId[stackId] ?: 1
    override suspend fun findBoardIdOfStack(stackId: Int): Int? = boardIdByStackId[stackId] ?: 1

    override fun observeAllCards() = flowOf(allCards)
    override suspend fun getAllCards() = allCards
    override suspend fun getPendingAssignUsers() = emptyList<AssignedUser>()
    override suspend fun getPendingUnassignUsers() = emptyList<AssignedUser>()
    var pendingAssignUsers: List<AssignedUser> = emptyList()
    var pendingLabelAssignments: List<com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel> = emptyList()
    override fun observePendingAssignUsers() = flowOf(pendingAssignUsers)
    override fun observePendingUnassignUsers() = flowOf(emptyList<AssignedUser>())
    override fun observePendingLabelAssignments() = flowOf(pendingLabelAssignments)
    val syncedAssignedUsers = mutableListOf<Pair<Int, String>>()
    val discardedPendingAssigns = mutableListOf<Pair<Int, String>>()
    override suspend fun markAssignedUserAsSynced(cardId: Int, participantUid: String) {
        syncedAssignedUsers.add(cardId to participantUid)
    }
    override suspend fun deletePendingAssignedUser(cardId: Int, participantUid: String) {}
    override suspend fun discardPendingAssign(cardId: Int, participantUid: String) {
        discardedPendingAssigns.add(cardId to participantUid)
    }
}

// ── Fake BoardRepository ─────────────────────────────────────────────

class FakeBoardRepository : BoardRepository {
    var createBoardResult: Result<Board> = Result.success(testBoard())
    var updateBoardResult: Result<Board> = Result.success(testBoard())
    var deleteBoardResult: Result<Unit> = Result.success(Unit)
    var cloneBoardResult: Result<Board> = Result.success(testBoard())
    var fetchBoardsResult: Result<List<Board>> = Result.success(emptyList())
    var mergeResult: Result<Unit> = Result.success(Unit)
    var refreshBoardResult: Result<Boolean> = Result.success(true)
    var boardsFlow: Flow<List<Board>> = flowOf(emptyList())
    var storedBoard: Board? = null
    var hasPendingOps: Boolean = false
    var hasCached: Boolean = false
    var createLabelResult: Result<Label> = Result.success(Label(1, "Label", "FF0000", 1, null))
    var updateLabelResult: Result<Label> = Result.success(Label(1, "Label", "FF0000", 1, null))
    var deleteLabelResult: Result<Unit> = Result.success(Unit)
    var shareBoardResult: Result<Unit> = Result.success(Unit)
    var removeUserResult: Result<Unit> = Result.success(Unit)
    var updatePermissionsResult: Result<Unit> = Result.success(Unit)
    var transferOwnershipResult: Result<Unit> = Result.success(Unit)
    var boardActivityResult: Result<List<Activity>> = Result.success(emptyList())
    var cardActivityResult: Result<List<Activity>> = Result.success(emptyList())

    val updateBoardCalls = mutableListOf<Pair<Int, UpdateBoardRequest>>()
    var cacheClears = 0
    val clearBoardsCacheCalled get() = cacheClears > 0
    var clearLocalCacheCalled = false

    override fun observeBoards(account: NextcloudAccount) = boardsFlow

    override suspend fun getBoard(account: NextcloudAccount, boardId: Int) = storedBoard
    /** What the sync did and in which order, for the tests that run two at once. */
    val syncSteps = mutableListOf<String>()
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount): Result<List<Board>> {
        syncSteps += "fetch"
        delay(1_000)
        return fetchBoardsResult
    }
    override suspend fun mergeAndSaveBoards(serverBoards: List<Board>): Result<Unit> {
        syncSteps += "merge"
        return mergeResult
    }
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int) = refreshBoardResult
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String) = createBoardResult
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest): Result<Board> {
        updateBoardCalls.add(boardId to request)
        return updateBoardResult
    }
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int) = deleteBoardResult
    override suspend fun cloneBoard(
        account: NextcloudAccount, boardId: Int, withCards: Boolean,
        withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean,
        moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean
    ) = cloneBoardResult
    override suspend fun clearBoardsCache() { cacheClears++ }
    override suspend fun clearLocalCache() { clearLocalCacheCalled = true }
    override suspend fun hasCachedBoards() = hasCached
    override suspend fun getPendingCreateBoards() = emptyList<Board>()
    override suspend fun getPendingUpdateBoards() = emptyList<Board>()
    override suspend fun getPendingDeleteBoards() = emptyList<Board>()

    override suspend fun replacePendingBoard(oldId: Int, newBoard: Board) {}
    /** Ids marked "synced" without touching the delete. */
    val markedSynced = mutableListOf<Int>()
    override suspend fun markBoardAsSynced(boardId: Int) {
        markedSynced += boardId
    }

    /** Ids whose delete was undone. */
    val undoneBoardDeletes = mutableListOf<Int>()
    override suspend fun undoPendingBoardDelete(boardId: Int) {
        undoneBoardDeletes += boardId
    }
    override suspend fun deletePendingBoard(boardId: Int) {}
    override fun observePendingCreateBoards() = flowOf(emptyList<Board>())
    override fun observePendingUpdateBoards() = flowOf(emptyList<Board>())
    override fun observePendingDeleteBoards() = flowOf(emptyList<Board>())
    override suspend fun shareBoard(account: NextcloudAccount, boardId: Int, participant: com.desarrollodroide.nextcloudapps.model.User) = shareBoardResult
    override suspend fun removeUserFromBoard(account: NextcloudAccount, boardId: Int, aclId: Int) = removeUserResult
    override suspend fun updateBoardPermissions(
        account: NextcloudAccount, boardId: Int, aclId: Int,
        canEdit: Boolean, canShare: Boolean, canManage: Boolean
    ) = updatePermissionsResult
    override suspend fun transferBoardOwnership(account: NextcloudAccount, boardId: Int, newOwnerUid: String) = transferOwnershipResult
    override suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String) = createLabelResult
    override suspend fun updateLabel(account: NextcloudAccount, boardId: Int, labelId: Int, title: String, color: String) = updateLabelResult
    override suspend fun deleteLabel(account: NextcloudAccount, boardId: Int, labelId: Int) = deleteLabelResult
    override suspend fun getPendingCreateLabels() = emptyList<Label>()
    override suspend fun getPendingUpdateLabels() = emptyList<Label>()
    override suspend fun getPendingDeleteLabels() = emptyList<Label>()
    override suspend fun replacePendingLabel(oldId: Int, newLabel: Label) {}
    override suspend fun markLabelAsSynced(labelId: Int) {}
    override suspend fun deletePendingLabel(labelId: Int) {}
    override fun observePendingCreateLabels() = flowOf(emptyList<Label>())
    override fun observePendingUpdateLabels() = flowOf(emptyList<Label>())
    override fun observePendingDeleteLabels() = flowOf(emptyList<Label>())
    override suspend fun getBoardActivity(boardId: Int) = boardActivityResult
    override suspend fun getCardActivity(cardId: Int) = cardActivityResult
}

// ── Fake StackRepository ─────────────────────────────────────────────

class FakeStackRepository : StackRepository {

    /** Lists whose delete was undone. */
    val undoneStackDeletes = mutableListOf<Int>()
    override suspend fun undoPendingStackDelete(stackId: Int) {
        undoneStackDeletes += stackId
    }

    /** Number of calls to the stacks ETag sweep on logout. */
    var clearAllStacksEtagsCalls = 0
    override suspend fun clearAllStacksEtags() { clearAllStacksEtagsCalls++ }
    var getStacksResult: Result<List<Stack>> = Result.success(emptyList())
    var createStackResult: Result<Stack> = Result.success(testStack())
    var updateStackResult: Result<Stack> = Result.success(testStack())
    var deleteStackResult: Result<Unit> = Result.success(Unit)
    var hasLocalCardsResult: Boolean = false
    var stackIdForCard: Int = 1
    var fetchArchivedResult: Result<Unit> = Result.success(Unit)
    var stacksFlow: Flow<List<Stack>> = flowOf(emptyList())

    val getStacksCalls = mutableListOf<Int>()
    val deletedPendingStackIds = mutableListOf<Int>()
    val syncedStackIds = mutableListOf<Int>()
    var clearStacksCacheBoardId: Int? = null

    override suspend fun getStacks(account: NextcloudAccount, boardId: Int): Result<List<Stack>> {
        getStacksCalls.add(boardId)
        return getStacksResult
    }
    override fun observeStacks(boardId: Int) = stacksFlow

    override suspend fun createStack(account: NextcloudAccount, boardId: Int, title: String, order: Int) = createStackResult
    /** List, change and the server copy it was given, of each `updateStack`. */
    val updateStackCalls = mutableListOf<Triple<Int, UpdateStackRequest, Stack?>>()
    override suspend fun updateStack(account: NextcloudAccount, boardId: Int, stackId: Int, request: UpdateStackRequest, onServer: Stack?): Result<Stack> {
        updateStackCalls += Triple(stackId, request, onServer)
        return updateStackResult
    }
    var serverStacks: Result<List<Stack>> = Result.success(emptyList())
    var serverStacksReads = 0
    override suspend fun getServerStacks(boardId: Int): Result<List<Stack>> {
        serverStacksReads++
        return serverStacks
    }
    override suspend fun deleteStack(account: NextcloudAccount, boardId: Int, stackId: Int) = deleteStackResult

    override suspend fun getPendingCreateStacks(boardId: Int) = emptyList<Stack>()
    override suspend fun getPendingUpdateStacks(boardId: Int) = emptyList<Stack>()
    override suspend fun getPendingDeleteStacks(boardId: Int) = emptyList<Stack>()

    override fun observePendingCreateStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observePendingUpdateStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observePendingDeleteStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observeAllPendingCreateStacks() = flowOf(emptyList<Stack>())
    override fun observeAllPendingUpdateStacks() = flowOf(emptyList<Stack>())
    override fun observeAllPendingDeleteStacks() = flowOf(emptyList<Stack>())
    override suspend fun markStackAsSynced(stackId: Int) { syncedStackIds.add(stackId) }
    override suspend fun replacePendingStack(oldId: Int, newStack: Stack) {}
    override suspend fun deletePendingStack(stackId: Int) { deletedPendingStackIds.add(stackId) }
    override suspend fun clearStacksCache(boardId: Int) { clearStacksCacheBoardId = boardId }
    override suspend fun hasLocalCards(boardId: Int) = hasLocalCardsResult
    override suspend fun fetchArchivedCards(boardId: Int) = fetchArchivedResult
    override suspend fun getStackIdForCard(cardId: Int) = stackIdForCard
    /** Without seeded local stacks there is no possible twin, so the sync always creates. */
    override suspend fun getLocalStackIds(boardId: Int): Set<Int> = emptySet()

}

// ── Fake CommentRepository ───────────────────────────────────────────

class FakeCommentRepository : CommentRepository {
    var getCommentsResult: Result<List<Comment>> = Result.success(emptyList())
    var createCommentResult: Result<Comment> = Result.success(testComment())
    var updateCommentResult: Result<Comment> = Result.success(testComment())
    var deleteCommentResult: Result<Unit> = Result.success(Unit)

    override suspend fun getComments(account: NextcloudAccount, cardId: Int) = getCommentsResult

    override suspend fun createComment(account: NextcloudAccount, cardId: Int, message: String, parentId: Int?) = createCommentResult
    override suspend fun updateComment(account: NextcloudAccount, cardId: Int, commentId: Int, message: String) = updateCommentResult
    override suspend fun deleteComment(account: NextcloudAccount, cardId: Int, commentId: Int) = deleteCommentResult
    override suspend fun getPendingCreateComments() = emptyList<Comment>()
    override suspend fun getPendingUpdateComments() = emptyList<Comment>()
    override suspend fun getPendingDeleteComments() = emptyList<Comment>()
    override fun observePendingCreateComments() = flowOf(emptyList<Comment>())
    override fun observePendingUpdateComments() = flowOf(emptyList<Comment>())
    override fun observePendingDeleteComments() = flowOf(emptyList<Comment>())
    override suspend fun deletePendingComment(commentId: Int) {}
    val discardedComments = mutableListOf<Int>()
    override suspend fun discardPendingComment(commentId: Int) { discardedComments += commentId }
    override suspend fun markCommentAsSynced(oldId: Int, newId: Int, comment: Comment) {}
}

// ── Fake AttachmentRepository ────────────────────────────────────────

class FakeAttachmentRepository : AttachmentRepository {
    var getAttachmentsResult: Result<List<Attachment>> = Result.success(emptyList())
    var uploadAttachmentResult: Result<Attachment> = Result.success(testAttachment())
    var deleteAttachmentResult: Result<Unit> = Result.success(Unit)

    val getAttachmentsCalls = mutableListOf<Int>()

    override suspend fun getAttachments(
        account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int
    ): Result<List<Attachment>> {
        getAttachmentsCalls.add(cardId)
        return getAttachmentsResult
    }
    override suspend fun uploadAttachment(
        account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int,
        fileName: String, fileData: ByteArray
    ) = uploadAttachmentResult
    override suspend fun deleteAttachment(
        account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, attachmentId: Int, type: String
    ) = deleteAttachmentResult
}

// ── Fake AuthRepository ──────────────────────────────────────────────

class FakeAuthRepository : AuthRepository {
    var currentSession: NextcloudAccount? = testAccount()
    private val _sessionState = MutableStateFlow(currentSession)
    override val sessionState: StateFlow<NextcloudAccount?> get() = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    override fun currentSessionInfo(): SessionInfo? = null

    override suspend fun getCurrentSession() = currentSession
    override suspend fun exchangeOneTimePassword(serverUrl: String, loginName: String, oneTimePassword: String) =
        Result.failure<String>(NotImplementedError())

    override suspend fun loginDirect(serverUrl: String, username: String, password: String) = AuthResult.Error(UiText.Raw("Not implemented"))
    override suspend fun startLoginFlow(serverUrl: String) = AuthResult.Error(UiText.Raw("Not implemented"))
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = null
    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String, ownsAppPassword: Boolean) = testAccount()

    override suspend fun validateServer(
        serverUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Unknown(cause = "test-fake")
    override suspend fun probeLoginEndpoint(
        pollEndpointUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Valid(
            serverUrl = "https://cloud.example.com",
            version = "",
            versionString = "",
            productName = "",
        )
    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> = Result.success(Unit)
    override suspend fun revokeAppPassword(account: NextcloudAccount) = Unit
    override suspend fun clearSession() { currentSession = null }
    var isAcceptedResult = true
    override suspend fun isAccepted(account: NextcloudAccount) = isAcceptedResult

    var localDataOwner: NextcloudAccount? = null
    override suspend fun localDataOwner(): NextcloudAccount? = localDataOwner
    override suspend fun isLocalDataFromAnotherAccount(account: NextcloudAccount) =
        localDataOwner?.let { it.username != account.username || it.serverUrl != account.serverUrl } ?: false
    override suspend fun setLocalDataOwner(account: NextcloudAccount?) { localDataOwner = account }

    override suspend fun validateSession() = currentSession != null
    override suspend fun saveCredentials(credentials: SavedCredentials) {}
    override suspend fun getSavedCredentials(): SavedCredentials? = null
    override suspend fun clearSavedCredentials() {}
}

// ── Fake DeckPreferencesRepository ───────────────────────────────────

class FakeDeckPreferencesRepository : DeckPreferencesRepository {
    private val _compactMode = MutableStateFlow(false)
    private val _showCoverImages = MutableStateFlow(true)
    private val _showArchived = MutableStateFlow(false)

    override fun getCompactMode(): StateFlow<Boolean> = _compactMode
    override suspend fun setCompactMode(enabled: Boolean) { _compactMode.value = enabled }
    override fun getShowCardCoverImages(): StateFlow<Boolean> = _showCoverImages
    override suspend fun setShowCardCoverImages(enabled: Boolean) { _showCoverImages.value = enabled }
    override fun getShowArchivedCards(): StateFlow<Boolean> = _showArchived
    override suspend fun setShowArchivedCards(enabled: Boolean) { _showArchived.value = enabled }
}

// ── Fake SyncManager ─────────────────────────────────────────────────

class FakeSyncManager : SyncManager {
    var syncResult: Result<Int> = Result.success(0)
    var pendingSyncCount: Int = 0
    var pendingSyncItems: List<PendingSyncOperation> = emptyList()

    override suspend fun syncPendingOperations(
        account: NextcloudAccount, serverBoards: MutableList<Board>?
    ) = syncResult

    override suspend fun getPendingSyncCount() = pendingSyncCount
    override fun observePendingSyncCount() = flowOf(pendingSyncCount)
    override fun observePendingSyncItems() = flowOf(pendingSyncItems)
}
