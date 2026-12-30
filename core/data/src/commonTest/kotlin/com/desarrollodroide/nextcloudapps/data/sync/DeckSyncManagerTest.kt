package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardSettingsDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.PermissionsDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeckSyncManagerTest {
    
    private lateinit var fakeDeckApi: FakeMainDeckApi
    private lateinit var fakeCommentsApi: FakeMainCommentsApi
    private lateinit var fakeBoardRepository: FakeMainBoardRepository
    private lateinit var fakeStackRepository: FakeMainStackRepository
    private lateinit var fakeCardRepository: FakeMainCardRepository
    private lateinit var fakeCommentRepository: FakeMainCommentRepository
    private lateinit var syncManager: DeckSyncManager
    
    private val testAccount = NextcloudAccount(
        id = "test-id",
        serverUrl = "https://test.com",
        username = "testuser",
        displayName = "Test User",
        email = "test@test.com",
        appPassword = "testtoken",
        avatarUrl = null,
        isActive = true
    )
    
    @BeforeTest
    fun setup() {
        fakeDeckApi = FakeMainDeckApi()
        fakeCommentsApi = FakeMainCommentsApi()
        fakeBoardRepository = FakeMainBoardRepository()
        fakeStackRepository = FakeMainStackRepository()
        fakeCardRepository = FakeMainCardRepository()
        fakeCommentRepository = FakeMainCommentRepository()

        syncManager = DeckSyncManager(
            deckApi = fakeDeckApi,
            commentsApi = fakeCommentsApi,
            boardRepository = fakeBoardRepository,
            stackRepository = fakeStackRepository,
            cardRepository = fakeCardRepository,
            commentRepository = fakeCommentRepository,
            signOutGuard = SignOutGuard()
        )
    }
    
    @Test
    fun `sync pending create board successfully creates on server`() = runTest {
        val board = createTestBoard(id = -1, title = "New Board")
        fakeBoardRepository.pendingCreateBoards.add(board)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeDeckApi.createdBoards.isNotEmpty())
        assertEquals(expected = "New Board", actual = fakeDeckApi.createdBoards[0].title)
        assertTrue(fakeBoardRepository.replacedBoards.isNotEmpty())
    }
    
    @Test
    fun `sync pending update board successfully updates on server`() = runTest {
        val board = createTestBoard(id = 1, title = "Updated Board", lastModified = 2000L)
        val serverBoard = createTestBoardDTO(id = 1, title = "Old Board", lastModified = 1000)
        
        fakeDeckApi.serverBoards.add(serverBoard)
        fakeBoardRepository.pendingUpdateBoards.add(board)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeDeckApi.updatedBoards.isNotEmpty())
        assertEquals(expected = "Updated Board", actual = fakeDeckApi.updatedBoards[0].second.title)
        assertEquals("Updated Board", fakeBoardRepository.replacedBoards.single().second.title)
    }

    @Test
    fun `a board archived offline keeps the name and the color it was given on the web`() = runTest {
        fakeDeckApi.serverBoards.add(createTestBoardDTO(id = 1, title = "Clients").copy(color = "ff0000"))
        fakeBoardRepository.pendingUpdateBoards.add(createTestBoard(id = 1, title = "Projects").copy(archived = true))
        fakeBoardRepository.touchedFields = setOf("archived")

        syncManager.syncPendingOperations(account = testAccount, serverBoards = null).getOrThrow()

        val sent = fakeDeckApi.updatedBoards.single().second
        assertEquals(Triple("Clients", "ff0000", true), Triple(sent.title, sent.color, sent.archived))
        val here = fakeBoardRepository.replacedBoards.single().second
        assertEquals(Triple("Clients", "ff0000", true), Triple(here.title, here.color, here.archived), "and here too")
    }

    @Test
    fun `a newer server does NOT discard the rename made by the user`() = runTest {
        // A later date on the server is not a reason to throw away what the user wrote offline: the board's
        // `lastModified` moves with any activity —someone adds a card—. Deck has no conflict tray, so in a real
        // clash what the user just typed wins.
        val board = createTestBoard(id = 1, title = "Client Board", lastModified = 1000L)
        val serverBoard = createTestBoardDTO(id = 1, title = "Server Board", lastModified = 2000)

        fakeDeckApi.serverBoards.add(serverBoard)
        fakeBoardRepository.pendingUpdateBoards.add(board)

        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )

        assertTrue(result.isSuccess)
        assertTrue(
            fakeDeckApi.updatedBoards.isNotEmpty(),
            "the user's rename has to upload, not be silently discarded"
        )
    }

    @Test
    fun `a newer server IS accepted when it does not touch what the user edited`() = runTest {
        // The other side: if the server changed for another reason (a new card moves the board's
        // lastModified) but the title and color are the same, there is no conflict and the server state
        // is adopted.
        val board = createTestBoard(id = 1, title = "Same title", lastModified = 1000L)
        val serverBoard = createTestBoardDTO(id = 1, title = "Same title", lastModified = 2000)

        fakeDeckApi.serverBoards.add(serverBoard)
        fakeBoardRepository.pendingUpdateBoards.add(board)

        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )

        assertTrue(result.isSuccess)
        assertTrue(fakeDeckApi.updatedBoards.isEmpty(), "there is nothing to upload")
        assertTrue(fakeBoardRepository.replacedBoards.isNotEmpty())
    }
    
    @Test
    fun `sync pending delete board successfully deletes from server`() = runTest {
        fakeBoardRepository.pendingDeleteBoards.add(
            createTestBoard(id = 10, title = "Board to Delete")
        )
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeDeckApi.deletedBoardIds.contains(10))
        assertTrue(fakeBoardRepository.deletedBoardIds.contains(10))
    }
    
    @Test
    fun `a delete the server refuses leaves the queue instead of being retried forever`() = runTest {
        // Deck answers 403 to a board that somebody has already deleted.
        fakeBoardRepository.pendingDeleteBoards.add(createTestBoard(id = 10, title = "Already gone"))
        fakeDeckApi.deleteBoardFailure = HttpException(403, "Permission denied")

        val result = syncManager.syncPendingOperations(account = testAccount, serverBoards = null)

        assertEquals(expected = 1, actual = result.getOrNull())
        assertEquals(listOf(10), fakeBoardRepository.deletedBoardIds)
        assertEquals(1, fakeBoardRepository.cacheClears, "with the old ETag a board that still exists would not come back")
    }

    @Test
    fun `a delete that fails without network stays in the queue`() = runTest {
        fakeBoardRepository.pendingDeleteBoards.add(createTestBoard(id = 10, title = "Offline"))
        fakeDeckApi.deleteBoardFailure = IllegalStateException("no connection")

        val result = syncManager.syncPendingOperations(account = testAccount, serverBoards = null)

        assertEquals(expected = 0, actual = result.getOrNull())
        assertTrue(fakeBoardRepository.deletedBoardIds.isEmpty())
    }

    @Test
    fun `sync multiple boards with mixed operations`() = runTest {
        fakeBoardRepository.pendingCreateBoards.add(createTestBoard(id = -1, title = "New"))
        fakeBoardRepository.pendingUpdateBoards.add(createTestBoard(id = 1, title = "Update"))
        fakeBoardRepository.pendingDeleteBoards.add(createTestBoard(id = 2, title = "Delete"))
        
        fakeDeckApi.serverBoards.add(createTestBoardDTO(id = 1, title = "Old", lastModified = 100))
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 3, actual = result.getOrNull())
        assertEquals(expected = 1, actual = fakeDeckApi.createdBoards.size)
        assertEquals(expected = 1, actual = fakeDeckApi.updatedBoards.size)
        assertEquals(expected = 1, actual = fakeDeckApi.deletedBoardIds.size)
    }
    
    @Test
    fun `sync with no pending operations returns success with zero count`() = runTest {
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 0, actual = result.getOrNull())
    }
    
    @Test
    fun `sync uses provided server boards instead of fetching`() = runTest {
        val serverBoards = mutableListOf(
            createTestBoard(id = 1, title = "Server Board 1"),
            createTestBoard(id = 2, title = "Server Board 2")
        )
        
        fakeBoardRepository.pendingUpdateBoards.add(
            createTestBoard(id = 1, title = "Update", lastModified = 2000L)
        )
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = serverBoards
        )
        
        assertTrue(result.isSuccess)
        assertTrue(fakeDeckApi.serverBoards.isEmpty())
    }
    
    @Test
    fun `a queued assignment that the server already has is dropped without sending it`() = runTest {
        // The SYNCED row from the server and a PENDING_CREATE copy of the same user. Sending it would earn a
        // 400 "already assigned" on every sync, forever.
        fakeCardRepository.pendingAssignUsers.add(pendingAssign(cardId = 818, uid = "testuser"))
        fakeCardRepository.assignedOnServer.add(818 to "testuser")

        val result = syncManager.syncPendingOperations(account = testAccount, serverBoards = null)

        assertTrue(result.isSuccess)
        assertTrue(fakeDeckApi.assignedUsers.isEmpty(), "what the server already has is not sent")
        assertEquals(listOf(818 to "testuser"), fakeCardRepository.discardedPendingAssigns)
    }

    @Test
    fun `a queued assignment that the server does NOT have is still sent`() = runTest {
        // The negative pair: without it, the test above would pass just the same if the sync sent nothing.
        fakeCardRepository.pendingAssignUsers.add(pendingAssign(cardId = 818, uid = "testuser"))

        val result = syncManager.syncPendingOperations(account = testAccount, serverBoards = null)

        assertTrue(result.isSuccess)
        assertEquals(listOf(818 to "testuser"), fakeDeckApi.assignedUsers)
        assertTrue(fakeCardRepository.discardedPendingAssigns.isEmpty())
    }

    private fun pendingAssign(cardId: Int, uid: String) = AssignedUser(
        id = -1,
        participant = Owner(primaryKey = uid, uid = uid, displayname = uid),
        cardId = cardId
    )

    private fun createTestBoard(
        id: Int,
        title: String = "Test Board",
        lastModified: Long = 1000L
    ): Board = Board(
        id = id,
        title = title,
        color = "0000FF",
        archived = false,
        owner = Owner(
            primaryKey = "user1",
            uid = "user1",
            displayname = "User 1"
        ),
        permissions = Permissions(
            read = true,
            edit = true,
            manage = false,
            share = false
        ),
        lastModified = lastModified,
        etag = "etag$id",
        shared = 0,
        deletedAt = 0,
        labels = emptyList(),
        acl = emptyList(),
        users = emptyList(),
        settings = BoardSettings(
            notifyDue = "all",
            calendar = false
        ),
        syncStatus = SyncStatus.SYNCED
    )
    
    private fun createTestBoardDTO(
        id: Int,
        title: String = "Test Board",
        lastModified: Int = 1000
    ): BoardDTO = BoardDTO(
        id = id,
        title = title,
        color = "0000FF",
        archived = false,
        owner = OwnerDTO(
            primaryKey = "user1",
            uid = "user1",
            displayname = "User 1",
            type = 0
        ),
        permissions = PermissionsDTO(
            read = true,
            edit = true,
            manage = false,
            share = false
        ),
        lastModified = lastModified,
        etag = "etag$id",
        shared = 0,
        deletedAt = 0,
        labels = emptyList(),
        acl = emptyList(),
        users = emptyList(),
        stacks = emptyList(),
        settings = BoardSettingsDTO(
            notifyDue = "all",
            calendar = false
        )
    )
}

// Fake API with Board operations
class FakeMainDeckApi : DeckApi {
    val serverBoards = mutableListOf<BoardDTO>()
    val createdBoards = mutableListOf<BoardDTO>()
    val updatedBoards = mutableListOf<Pair<Int, BoardDTO>>()
    val deletedBoardIds = mutableListOf<Int>()
    
    override suspend fun getBoards(
        details: Boolean,
        modifiedSince: String?,
        ifNoneMatch: String?
    ): BoardsResponse = BoardsResponse(serverBoards, null)
    
    override suspend fun createBoard(title: String, color: String): BoardDTO {
        val newBoard = BoardDTO(
            id = 100 + createdBoards.size,
            title = title,
            color = color,
            archived = false,
            owner = OwnerDTO("user1", "user1", "User 1", 0),
            permissions = PermissionsDTO(true, true, false, false),
            lastModified = 1000,
            etag = "etag",
            shared = 0,
            deletedAt = 0,
            labels = emptyList(),
            acl = emptyList(),
            users = emptyList(),
            stacks = emptyList(),
            settings = BoardSettingsDTO("all", false)
        )
        createdBoards.add(newBoard)
        return newBoard
    }
    
    override suspend fun updateBoard(
        boardId: Int,
        title: String?,
        color: String?,
        archived: Boolean?
    ): BoardDTO {
        val updated = BoardDTO(
            id = boardId,
            title = title ?: "Updated",
            color = color ?: "0000FF",
            archived = archived ?: false,
            owner = OwnerDTO("user1", "user1", "User 1", 0),
            permissions = PermissionsDTO(true, true, false, false),
            lastModified = 2000,
            etag = "etag",
            shared = 0,
            deletedAt = 0,
            labels = emptyList(),
            acl = emptyList(),
            users = emptyList(),
            stacks = emptyList(),
            settings = BoardSettingsDTO("all", false)
        )
        updatedBoards.add(boardId to updated)
        return updated
    }
    
    var deleteBoardFailure: Exception? = null

    override suspend fun deleteBoard(boardId: Int) {
        deleteBoardFailure?.let { throw it }
        deletedBoardIds.add(boardId)
    }
    
    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) = Unit

    override suspend fun addAcl(boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean, permissionManage: Boolean): AclRuleDTO = throw NotImplementedError()
    override suspend fun updateAcl(boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?): AclRuleDTO = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): StacksResponse = throw NotImplementedError()
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> = throw NotImplementedError()

    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun deleteStack(boardId: Int, stackId: Int) = throw NotImplementedError()
    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO = throw NotImplementedError()
    override suspend fun createCard(boardId: Int, stackId: Int, title: String, type: String, description: String?, order: Int?, duedate: String?): CardDTO = throw NotImplementedError()
    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO = throw NotImplementedError()
    override suspend fun updateCard(boardId: Int, stackId: Int, cardId: Int, title: String?, description: String?, type: String?, owner: String?, order: Int?, duedate: String?, archived: Boolean?, done: String?, color: String?, startdate: String?): CardDTO = throw NotImplementedError()
    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) = throw NotImplementedError()
    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?): List<CardDTO> = throw NotImplementedError()
    val assignedUsers = mutableListOf<Pair<Int, String>>()
    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO {
        assignedUsers.add(cardId to userId)
        return AssignedUserDTO(id = 1, participant = OwnerDTO(userId, userId, userId, 0), cardId = cardId)
    }
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()

    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
}

// Fake Board Repository with pending operations support
class FakeMainBoardRepository : BoardRepository {
    val pendingCreateBoards = mutableListOf<Board>()
    val pendingUpdateBoards = mutableListOf<Board>()
    val pendingDeleteBoards = mutableListOf<Board>()
    val replacedBoards = mutableListOf<Pair<Int, Board>>()
    val syncedBoardIds = mutableListOf<Int>()
    val deletedBoardIds = mutableListOf<Int>()
    private val storedBoards = mutableMapOf<Int, Board>()
    val shareRequests = mutableListOf<Triple<NextcloudAccount, Int, String>>()
    val removeUserRequests = mutableListOf<Triple<NextcloudAccount, Int, Int>>()
    val permissionUpdates = mutableListOf<PermissionUpdateRequest>()
    val ownershipTransfers = mutableListOf<Pair<NextcloudAccount, Pair<Int, String>>>()

    data class PermissionUpdateRequest(
        val account: NextcloudAccount,
        val boardId: Int,
        val aclId: Int,
        val canEdit: Boolean,
        val canShare: Boolean,
        val canManage: Boolean
    )
    
    override suspend fun getPendingCreateBoards(): List<Board> = pendingCreateBoards
    override suspend fun getPendingUpdateBoards(): List<Board> = pendingUpdateBoards
    /** What was edited in the pending boards. Empty = not known. */
    var touchedFields = emptySet<String>()
    override suspend fun getPendingUpdateFields(boardId: Int) = touchedFields
    override suspend fun getPendingDeleteBoards(): List<Board> = pendingDeleteBoards

    override suspend fun replacePendingBoard(oldId: Int, newBoard: Board) {
        replacedBoards.add(oldId to newBoard)
        storedBoards[newBoard.id] = newBoard
    }
    
    override suspend fun markBoardAsSynced(boardId: Int) {
        syncedBoardIds.add(boardId)
    }

    /** Ids whose delete was undone. */
    val undoneBoardDeletes = mutableListOf<Int>()
    override suspend fun undoPendingBoardDelete(boardId: Int) {
        undoneBoardDeletes += boardId
    }
    
    override suspend fun deletePendingBoard(boardId: Int) {
        deletedBoardIds.add(boardId)
        storedBoards.remove(boardId)
    }
    
    override fun observePendingCreateBoards(): Flow<List<Board>> = flowOf(pendingCreateBoards)
    override fun observePendingUpdateBoards(): Flow<List<Board>> = flowOf(pendingUpdateBoards)
    override fun observePendingDeleteBoards(): Flow<List<Board>> = flowOf(pendingDeleteBoards)
    
    override fun observeBoards(account: NextcloudAccount) = flowOf(emptyList<Board>())

    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): Board? {
        return pendingCreateBoards.find { it.id == boardId }
            ?: pendingUpdateBoards.find { it.id == boardId }
            ?: pendingDeleteBoards.find { it.id == boardId }
            ?: storedBoards[boardId]
    }
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount) = Result.success(emptyList<Board>())
    override suspend fun mergeAndSaveBoards(serverBoards: List<Board>) = Result.success(Unit)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int) = Result.success(true)
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String) = Result.failure<Board>(NotImplementedError())
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest) = Result.failure<Board>(NotImplementedError())
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int) = Result.failure<Unit>(NotImplementedError())
    override suspend fun cloneBoard(account: NextcloudAccount, boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean) = Result.failure<Board>(NotImplementedError())
    var cacheClears = 0

    override suspend fun clearBoardsCache() { cacheClears++ }
    override suspend fun clearLocalCache() {}
    override suspend fun shareBoard(account: NextcloudAccount, boardId: Int, participant: com.desarrollodroide.nextcloudapps.model.User): Result<Unit> {
        shareRequests.add(Triple(account, boardId, participant.username))
        return Result.success(Unit)
    }
    override suspend fun removeUserFromBoard(account: NextcloudAccount, boardId: Int, aclId: Int): Result<Unit> {
        removeUserRequests.add(Triple(account, boardId, aclId))
        return Result.success(Unit)
    }
    override suspend fun updateBoardPermissions(
        account: NextcloudAccount,
        boardId: Int,
        aclId: Int,
        canEdit: Boolean,
        canShare: Boolean,
        canManage: Boolean
    ): Result<Unit> {
        permissionUpdates.add(
            PermissionUpdateRequest(account, boardId, aclId, canEdit, canShare, canManage)
        )
        return Result.success(Unit)
    }
    override suspend fun transferBoardOwnership(account: NextcloudAccount, boardId: Int, newOwnerUid: String): Result<Unit> {
        ownershipTransfers.add(account to (boardId to newOwnerUid))
        return Result.success(Unit)
    }

    // Label operations
    override suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String) = Result.failure<Label>(NotImplementedError())
    override suspend fun updateLabel(account: NextcloudAccount, boardId: Int, labelId: Int, title: String, color: String) = Result.failure<Label>(NotImplementedError())
    override suspend fun deleteLabel(account: NextcloudAccount, boardId: Int, labelId: Int) = Result.failure<Unit>(NotImplementedError())

    // Label sync
    override suspend fun getPendingCreateLabels() = emptyList<Label>()
    override suspend fun getPendingUpdateLabels() = emptyList<Label>()
    override suspend fun getPendingDeleteLabels() = emptyList<Label>()
    override suspend fun replacePendingLabel(oldId: Int, newLabel: Label) {}
    override suspend fun markLabelAsSynced(labelId: Int) {}
    override suspend fun deletePendingLabel(labelId: Int) {}
    
    override fun observePendingCreateLabels() = flowOf(emptyList<Label>())
    override fun observePendingUpdateLabels() = flowOf(emptyList<Label>())
    override fun observePendingDeleteLabels() = flowOf(emptyList<Label>())

    // Activity
    override suspend fun getBoardActivity(boardId: Int) = Result.success(emptyList<Activity>())
    override suspend fun getCardActivity(cardId: Int) = Result.success(emptyList<Activity>())

    // Cache check
    override suspend fun hasCachedBoards(): Boolean = storedBoards.isNotEmpty()
}

// Fake Stack Repository
class FakeMainStackRepository : StackRepository {

    /** Counter of calls to the stacks ETag sweep on logout. */
    var clearAllStacksEtagsCalls = 0
    override suspend fun clearAllStacksEtags() { clearAllStacksEtagsCalls++ }
    override suspend fun getStacks(account: NextcloudAccount, boardId: Int) = Result.success(emptyList<Stack>())
    override fun observeStacks(boardId: Int) = flowOf(emptyList<Stack>())

    override suspend fun createStack(account: NextcloudAccount, boardId: Int, title: String, order: Int) = Result.failure<Stack>(NotImplementedError())
    override suspend fun updateStack(account: NextcloudAccount, boardId: Int, stackId: Int, request: UpdateStackRequest, onServer: com.desarrollodroide.nextcloudapps.model.deck.Stack?) = Result.failure<Stack>(NotImplementedError())
    override suspend fun deleteStack(account: NextcloudAccount, boardId: Int, stackId: Int) = Result.failure<Unit>(NotImplementedError())

    override suspend fun getPendingCreateStacks(boardId: Int) = emptyList<Stack>()
    override suspend fun getPendingUpdateStacks(boardId: Int) = emptyList<Stack>()
    override suspend fun getPendingDeleteStacks(boardId: Int) = emptyList<Stack>()

    override fun observePendingCreateStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observePendingUpdateStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observePendingDeleteStacks(boardId: Int) = flowOf(emptyList<Stack>())
    
    override fun observeAllPendingCreateStacks() = flowOf(emptyList<Stack>())
    override fun observeAllPendingUpdateStacks() = flowOf(emptyList<Stack>())
    override fun observeAllPendingDeleteStacks() = flowOf(emptyList<Stack>())

    override suspend fun markStackAsSynced(stackId: Int) {}

    /** Lists whose delete was undone. */
    val undoneStackDeletes = mutableListOf<Int>()
    override suspend fun undoPendingStackDelete(stackId: Int) {
        undoneStackDeletes += stackId
    }
    override suspend fun replacePendingStack(oldId: Int, newStack: Stack) {}
    override suspend fun deletePendingStack(stackId: Int) {}
    override suspend fun clearStacksCache(boardId: Int) {}
    override suspend fun hasLocalCards(boardId: Int) = false
    override suspend fun getStackIdForCard(cardId: Int): Int = 1
    /** The stacks the phone already has stored; a test seeds them to exercise adoption. */
    val localStacksByBoard = mutableMapOf<Int, MutableList<Stack>>()
    override suspend fun getLocalStackIds(boardId: Int): Set<Int> =
        (localStacksByBoard[boardId] ?: emptyList<Stack>()).map { it.id }.toSet()
    override suspend fun fetchArchivedCards(boardId: Int): Result<Unit> = Result.success(Unit)
}

// Fake Card Repository
class FakeMainCardRepository : CardRepository {

    override suspend fun createCard(account: NextcloudAccount, boardId: Int, stackId: Int, request: CreateCardRequest) = Result.failure<Card>(NotImplementedError())
    override suspend fun cloneCard(account: NextcloudAccount, targetBoardId: Int, targetStackId: Int, cardId: Int) = Result.failure<Card>(NotImplementedError())
    override suspend fun updateCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, request: UpdateCardRequest) = Result.failure<Card>(NotImplementedError())
    override suspend fun deleteCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int) = Result.failure<Unit>(NotImplementedError())
    override suspend fun reorderCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int
    ) = Result.failure<List<Card>>(NotImplementedError())
    override suspend fun assignUserToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String) = Result.failure<AssignedUser>(NotImplementedError())
    override suspend fun unassignUserFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String) = Result.failure<Unit>(NotImplementedError())
    override suspend fun assignLabelToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int) = Result.failure<Unit>(NotImplementedError())
    override suspend fun removeLabelFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int) = Result.failure<Unit>(NotImplementedError())
    override suspend fun getPendingCreateCards() = emptyList<Card>()
    override suspend fun getPendingUpdateCards() = emptyList<Card>()
    override suspend fun getPendingUpdateFields(cardId: Int): Set<String> = emptySet()
    override suspend fun getPendingDeleteCards() = emptyList<Card>()
    override fun observePendingCreateCards() = flowOf(emptyList<Card>())
    override fun observePendingUpdateCards() = flowOf(emptyList<Card>())
    override fun observePendingDeleteCards() = flowOf(emptyList<Card>())
    override suspend fun replacePendingCard(oldId: Int, newCard: Card, sent: Card?) {}
    override suspend fun markCardAsSynced(cardId: Int) {}
    override suspend fun deletePendingCard(cardId: Int) {}
    override suspend fun getBoardIdForStack(stackId: Int) = 1
    override suspend fun findBoardIdOfStack(stackId: Int): Int? = 1

    override fun observeAllCards() = flowOf(emptyList<Card>())
    override suspend fun getAllCards() = emptyList<Card>()

    // Assigned user sync methods
    val pendingAssignUsers = mutableListOf<AssignedUser>()
    /** Card + user that already have a SYNCED row, as if the refresh had brought them from the server. */
    val assignedOnServer = mutableSetOf<Pair<Int, String>>()
    val discardedPendingAssigns = mutableListOf<Pair<Int, String>>()
    override suspend fun getPendingAssignUsers(): List<AssignedUser> = pendingAssignUsers.toList()
    override suspend fun getPendingUnassignUsers(): List<AssignedUser> = emptyList()
    override fun observePendingAssignUsers(): Flow<List<AssignedUser>> = flowOf(pendingAssignUsers.toList())
    override fun observePendingUnassignUsers(): Flow<List<AssignedUser>> = flowOf(emptyList())
    override suspend fun markAssignedUserAsSynced(cardId: Int, participantUid: String) {}
    override suspend fun deletePendingAssignedUser(cardId: Int, participantUid: String) {}
    override suspend fun isUserAssignedOnServer(cardId: Int, participantUid: String) =
        (cardId to participantUid) in assignedOnServer
    override suspend fun discardPendingAssign(cardId: Int, participantUid: String) {
        discardedPendingAssigns.add(cardId to participantUid)
    }
}

// Fake Comments Api
class FakeMainCommentsApi : DeckCommentsApi {
    override suspend fun getComments(cardId: Int, limit: Int, offset: Int): List<com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO> = emptyList()
    override suspend fun createComment(cardId: Int, message: String, parentId: Int?): com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO = throw NotImplementedError()
    override suspend fun updateComment(cardId: Int, commentId: Int, message: String): com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO = throw NotImplementedError()
    override suspend fun deleteComment(cardId: Int, commentId: Int) = throw NotImplementedError()
}

// Fake Comment Repository
class FakeMainCommentRepository : CommentRepository {

    override suspend fun getComments(account: NextcloudAccount, cardId: Int): Result<List<Comment>> = Result.success(emptyList())

    override suspend fun createComment(account: NextcloudAccount, cardId: Int, message: String, parentId: Int?): Result<Comment> = Result.failure(NotImplementedError())
    override suspend fun updateComment(account: NextcloudAccount, cardId: Int, commentId: Int, message: String): Result<Comment> = Result.failure(NotImplementedError())
    override suspend fun deleteComment(account: NextcloudAccount, cardId: Int, commentId: Int): Result<Unit> = Result.failure(NotImplementedError())
    override suspend fun getPendingCreateComments(): List<Comment> = emptyList()
    override suspend fun getPendingUpdateComments(): List<Comment> = emptyList()
    override suspend fun getPendingDeleteComments(): List<Comment> = emptyList()
    override fun observePendingCreateComments(): Flow<List<Comment>> = flowOf(emptyList())
    override fun observePendingUpdateComments(): Flow<List<Comment>> = flowOf(emptyList())
    override fun observePendingDeleteComments(): Flow<List<Comment>> = flowOf(emptyList())
    override suspend fun commentUploaded(sent: Comment, saved: Comment) {}
    override suspend fun deletePendingComment(commentId: Int) {}
    override suspend fun discardPendingComment(commentId: Int) = deletePendingComment(commentId)
}
