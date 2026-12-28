package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeckSyncManagerStacksTest {
    
    private lateinit var fakeStackDeckApi: FakeStackDeckApi
    private lateinit var fakeCommentsApi: BaseFakeCommentsApi
    private lateinit var fakeBoardRepository: BaseFakeBoardRepository
    private lateinit var fakeStackRepository: FakeStackStackRepository
    private lateinit var fakeCardRepository: BaseFakeCardRepository
    private lateinit var fakeCommentRepository: BaseFakeCommentRepository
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
        fakeStackDeckApi = FakeStackDeckApi()
        fakeCommentsApi = BaseFakeCommentsApi()
        fakeBoardRepository = BaseFakeBoardRepository()
        fakeStackRepository = FakeStackStackRepository()
        fakeCardRepository = BaseFakeCardRepository()
        fakeCommentRepository = BaseFakeCommentRepository()

        syncManager = DeckSyncManager(
            deckApi = fakeStackDeckApi,
            commentsApi = fakeCommentsApi,
            boardRepository = fakeBoardRepository,
            stackRepository = fakeStackRepository,
            cardRepository = fakeCardRepository,
            commentRepository = fakeCommentRepository,
            signOutGuard = SignOutGuard()
        )
    }
    
    @Test
    fun `sync pending create stack successfully creates on server`() = runTest {
        val board = createTestBoard(id = 1)
        val stack = createTestStack(id = -1, boardId = 1, title = "New Stack")
        
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingCreateStacksByBoard[1] = mutableListOf(stack)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board)
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeStackDeckApi.createdStacks.isNotEmpty())
        assertEquals(expected = "New Stack", actual = fakeStackDeckApi.createdStacks[0].title)
    }
    
    @Test
    fun `a list the server refuses to delete leaves the queue and is asked for again`() = runTest {
        // Deck answers 403 to a list that somebody has already deleted.
        fakeStackRepository.pendingDeleteStacksByBoard[1] =
            mutableListOf(createTestStack(id = 5, boardId = 1, title = "Already gone"))
        fakeStackDeckApi.deleteStackFailure = HttpException(403, "Permission denied")

        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(createTestBoard(id = 1))
        )

        assertEquals(expected = 1, actual = result.getOrNull())
        assertEquals(listOf(5), fakeStackRepository.deletedStackIds)
        assertEquals(listOf(1), fakeStackRepository.clearedStackCaches.toList())
    }

    // ── Twin adoption ──

    @Test
    fun `if the server already has the column another one is not created`() = runTest {
        // The earlier POST arrived, but the response got lost: the row is still PENDING_CREATE.
        val alreadyOnServer = createTestStack(id = 42, boardId = 1, title = "Done")
        val board = createTestBoard(id = 1).copy(stacks = listOf(alreadyOnServer))
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingCreateStacksByBoard[1] =
            mutableListOf(createTestStack(id = -1, boardId = 1, title = "Done"))

        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board)
        )

        assertTrue(result.isSuccess)
        assertTrue(
            fakeStackDeckApi.createdStacks.isEmpty(),
            "retrying the POST leaves TWO 'Done' columns on the board"
        )
        assertEquals(expected = 1, actual = fakeStackRepository.replacedStacks.size)
        val (temporary, adopted) = fakeStackRepository.replacedStacks[0]
        assertEquals(expected = -1, actual = temporary)
        assertEquals(expected = 42, actual = adopted.id, "the local row has to keep the real id")
    }

    @Test
    fun `without a snapshot from the caller the twin is also adopted`() = runTest {
        // "Sync All" of the board, the button of the board list and the background upload drain WITHOUT a
        // snapshot: the manager asks for the list itself. Without `details=true` the boards come without
        // stacks, the adoption does not see the twin and the column ends up twice on the server.
        val alreadyOnServer = StackDTO(
            id = 42, title = "Done", boardId = 1, lastModified = 1000, order = 0
        )
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1).copy(stacks = listOf(alreadyOnServer)))
        fakeStackRepository.pendingCreateStacksByBoard[1] =
            mutableListOf(createTestStack(id = -1, boardId = 1, title = "Done"))

        val result = syncManager.syncPendingOperations(account = testAccount, serverBoards = null)

        assertTrue(result.isSuccess)
        assertTrue(
            fakeStackDeckApi.createdStacks.isEmpty(),
            "the server already had the column: retrying the POST duplicates it"
        )
        assertEquals(expected = 42, actual = fakeStackRepository.replacedStacks.single().second.id)
    }

    @Test
    fun `a column that already exists on the phone is not adopted`() = runTest {
        // The negative pair: if the "twin" is already a local row, adopting it would merge two different
        // columns that happen to have the same name.
        val existing = createTestStack(id = 42, boardId = 1, title = "Done")
        val board = createTestBoard(id = 1).copy(stacks = listOf(existing))
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.localStacksByBoard[1] = mutableListOf(existing)
        fakeStackRepository.pendingCreateStacksByBoard[1] =
            mutableListOf(createTestStack(id = -1, boardId = 1, title = "Done"))

        syncManager.syncPendingOperations(account = testAccount, serverBoards = mutableListOf(board))

        assertEquals(
            expected = 1,
            actual = fakeStackDeckApi.createdStacks.size,
            "this column is really new: it has to be created"
        )
    }

    @Test
    fun `two pending columns with the same name do not adopt the same twin`() = runTest {
        val alreadyOnServer = createTestStack(id = 42, boardId = 1, title = "Done")
        val board = createTestBoard(id = 1).copy(stacks = listOf(alreadyOnServer))
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingCreateStacksByBoard[1] = mutableListOf(
            createTestStack(id = -1, boardId = 1, title = "Done"),
            createTestStack(id = -2, boardId = 1, title = "Done")
        )

        syncManager.syncPendingOperations(account = testAccount, serverBoards = mutableListOf(board))

        assertEquals(
            expected = 1,
            actual = fakeStackDeckApi.createdStacks.size,
            "the first adopts the twin; the second is a new column and has to be created"
        )
    }

    @Test
    fun `sync pending update stack successfully updates on server`() = runTest {
        val board = createTestBoard(id = 1)
        val stack = createTestStack(id = 10, boardId = 1, title = "Updated Stack")
        
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingUpdateStacksByBoard[1] = mutableListOf(stack)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board.copy(stacks = listOf(stack)))
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeStackDeckApi.updatedStacks.isNotEmpty())
        assertEquals(expected = 10, actual = fakeStackDeckApi.updatedStacks[0].first)
    }

    @Test
    fun `a list moved offline keeps the name it was given on the web`() = runTest {
        val onServer = createTestStack(id = 10, boardId = 1, title = "Of the web")
        val boards = mutableListOf(createTestBoard(id = 1).copy(stacks = listOf(onServer)))
        fakeStackRepository.pendingUpdateStacksByBoard[1] =
            mutableListOf(createTestStack(id = 10, boardId = 1, title = "Old").copy(order = 3))
        fakeStackRepository.touchedFields = setOf("order")

        syncManager.syncPendingOperations(account = testAccount, serverBoards = boards).getOrThrow()

        val sent = fakeStackDeckApi.updatedStacks.single().second
        assertEquals("Of the web" to 3, sent.title to sent.order)
        assertEquals("Of the web", fakeStackRepository.replacedStacks.single().second.title)
        // The caller saves the boards afterwards, and with the old place the list would jump back.
        assertEquals(3, boards.single().stacks.single().order)
    }
    
    @Test
    fun `sync pending delete stack successfully deletes from server`() = runTest {
        val board = createTestBoard(id = 1)
        val stack = createTestStack(id = 10, boardId = 1)
        
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingDeleteStacksByBoard[1] = mutableListOf(stack)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board)
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeStackDeckApi.deletedStackIds.contains(10))
    }
    
    @Test
    fun `sync multiple stacks for same board`() = runTest {
        val board = createTestBoard(id = 1)
        val stack1 = createTestStack(id = -1, boardId = 1, title = "Stack 1")
        val stack2 = createTestStack(id = -2, boardId = 1, title = "Stack 2")
        val stack3 = createTestStack(id = -3, boardId = 1, title = "Stack 3")
        
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingCreateStacksByBoard[1] = mutableListOf(stack1, stack2, stack3)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board)
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 3, actual = result.getOrNull())
        assertEquals(expected = 3, actual = fakeStackDeckApi.createdStacks.size)
    }
    
    @Test
    fun `sync stacks for multiple boards`() = runTest {
        val board1 = createTestBoard(id = 1, title = "Board 1")
        val board2 = createTestBoard(id = 2, title = "Board 2")
        val stack1 = createTestStack(id = -1, boardId = 1, title = "Stack B1")
        val stack2 = createTestStack(id = -2, boardId = 2, title = "Stack B2")
        
        fakeStackDeckApi.serverBoards.addAll(listOf(
            createTestBoardDTO(id = 1),
            createTestBoardDTO(id = 2)
        ))
        fakeStackRepository.pendingCreateStacksByBoard[1] = mutableListOf(stack1)
        fakeStackRepository.pendingCreateStacksByBoard[2] = mutableListOf(stack2)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board1, board2)
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 2, actual = result.getOrNull())
        assertEquals(expected = 2, actual = fakeStackDeckApi.createdStacks.size)
    }
    
    @Test
    fun `sync mixed operations for stacks`() = runTest {
        val board = createTestBoard(id = 1)
        val createStack = createTestStack(id = -1, boardId = 1, title = "New")
        val updateStack = createTestStack(id = 10, boardId = 1, title = "Updated")
        val deleteStack = createTestStack(id = 20, boardId = 1, title = "Deleted")
        
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingCreateStacksByBoard[1] = mutableListOf(createStack)
        fakeStackRepository.pendingUpdateStacksByBoard[1] = mutableListOf(updateStack)
        fakeStackRepository.pendingDeleteStacksByBoard[1] = mutableListOf(deleteStack)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board.copy(stacks = listOf(updateStack)))
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 3, actual = result.getOrNull())
        assertEquals(expected = 1, actual = fakeStackDeckApi.createdStacks.size)
        assertEquals(expected = 1, actual = fakeStackDeckApi.updatedStacks.size)
        assertEquals(expected = 1, actual = fakeStackDeckApi.deletedStackIds.size)
    }
    
    @Test
    fun `sync continues after one stack fails`() = runTest {
        val board = createTestBoard(id = 1)
        val stack1 = createTestStack(id = -1, boardId = 1, title = "Fail Stack")
        val stack2 = createTestStack(id = -2, boardId = 1, title = "Success Stack")
        
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingCreateStacksByBoard[1] = mutableListOf(stack1, stack2)
        fakeStackDeckApi.failOnStackTitle = "Fail Stack"
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board)
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertEquals(expected = 1, actual = fakeStackDeckApi.createdStacks.size)
        assertEquals(expected = "Success Stack", actual = fakeStackDeckApi.createdStacks[0].title)
    }
    
    @Test
    fun `the pending count includes the lists of boards that are already on the server`() = runTest {
        fakeStackRepository.pendingUpdateStacksByBoard[1] =
            mutableListOf(createTestStack(id = 10, boardId = 1, title = "Renamed offline"))
        fakeStackRepository.pendingDeleteStacksByBoard[2] =
            mutableListOf(createTestStack(id = 20, boardId = 2, title = "Deleted offline"))

        assertEquals(2, syncManager.getPendingSyncCount())
    }

    @Test
    fun `sync stack with order preserves order value`() = runTest {
        val board = createTestBoard(id = 1)
        val stack = createTestStack(id = -1, boardId = 1, title = "Ordered Stack", order = 42)
        
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingCreateStacksByBoard[1] = mutableListOf(stack)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board)
        )
        
        assertTrue(result.isSuccess)
        assertTrue(fakeStackDeckApi.createdStacks.isNotEmpty())
        assertEquals(expected = 42, actual = fakeStackDeckApi.createdStacks[0].order)
    }
}

// Extended Fake API with Stack operations
class FakeStackDeckApi : DeckApi {
    val serverBoards = mutableListOf<BoardDTO>()
    val createdStacks = mutableListOf<StackDTO>()
    val updatedStacks = mutableListOf<Pair<Int, StackDTO>>()
    val deletedStackIds = mutableListOf<Int>()
    var failOnStackTitle: String? = null
    
    // Like the server: without `details=true` the board list does not carry its stacks.
    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?): BoardsResponse =
        BoardsResponse(
            boards = if (details) serverBoards else serverBoards.map { it.copy(stacks = emptyList()) },
            etag = null
        )
    
    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO {
        if (failOnStackTitle == title) throw Exception("Failed to create stack: $title")
        
        val newStack = StackDTO(
            id = 100 + createdStacks.size,
            title = title,
            boardId = boardId,
            deletedAt = 0,
            lastModified = 1000,
            cards = emptyList(),
            order = order ?: 0,
            etag = "etag"
        )
        createdStacks.add(newStack)
        return newStack
    }
    
    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?): StackDTO {
        val updatedStack = StackDTO(
            id = stackId,
            title = title ?: "Updated",
            boardId = boardId,
            deletedAt = 0,
            lastModified = 1000,
            cards = emptyList(),
            order = order ?: 0,
            etag = "etag"
        )
        updatedStacks.add(stackId to updatedStack)
        return updatedStack
    }
    
    var deleteStackFailure: Exception? = null

    override suspend fun deleteStack(boardId: Int, stackId: Int) {
        deleteStackFailure?.let { throw it }
        deletedStackIds.add(stackId)
    }
    
    override suspend fun createBoard(title: String, color: String): BoardDTO = throw NotImplementedError()
    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?): BoardDTO = throw NotImplementedError()
    override suspend fun deleteBoard(boardId: Int) = throw NotImplementedError()
    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO = throw NotImplementedError()

    override suspend fun addAcl(boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean, permissionManage: Boolean): AclRuleDTO = throw NotImplementedError()
    override suspend fun updateAcl(boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?): AclRuleDTO = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): StacksResponse = throw NotImplementedError()
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> = throw NotImplementedError()

    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO = throw NotImplementedError()
    override suspend fun createCard(boardId: Int, stackId: Int, title: String, type: String, description: String?, order: Int?, duedate: String?): CardDTO = throw NotImplementedError()
    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO = throw NotImplementedError()
    override suspend fun updateCard(boardId: Int, stackId: Int, cardId: Int, title: String?, description: String?, type: String?, owner: String?, order: Int?, duedate: String?, archived: Boolean?, done: String?, color: String?, startdate: String?): CardDTO = throw NotImplementedError()
    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) = throw NotImplementedError()
    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?): List<CardDTO> = throw NotImplementedError()
    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO = throw NotImplementedError()
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()

    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) = Unit
}

// Extended Fake Stack Repository for stack-specific tests
class FakeStackStackRepository : BaseFakeStackRepository()
