package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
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
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeckSyncManagerStacksTest {
    
    private lateinit var fakeStackDeckApi: FakeStackDeckApi
    private lateinit var fakeBoardRepository: FakeBoardRepository
    private lateinit var fakeStackRepository: FakeStackRepository
    private lateinit var fakeCardRepository: FakeCardRepository
    private lateinit var syncManager: DeckSyncManager
    
    private val testAccount = NextcloudAccount(
        url = "https://test.com",
        username = "testuser",
        token = "testtoken"
    )
    
    @BeforeTest
    fun setup() {
        fakeStackDeckApi = FakeStackDeckApi()
        fakeBoardRepository = FakeBoardRepository()
        fakeStackRepository = FakeStackRepository()
        fakeCardRepository = FakeCardRepository()
        
        syncManager = DeckSyncManager(
            deckApi = fakeStackDeckApi,
            boardRepository = fakeBoardRepository,
            stackRepository = fakeStackRepository,
            cardRepository = fakeCardRepository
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
    fun `sync pending update stack successfully updates on server`() = runTest {
        val board = createTestBoard(id = 1)
        val stack = createTestStack(id = 10, boardId = 1, title = "Updated Stack")
        
        fakeStackDeckApi.serverBoards.add(createTestBoardDTO(id = 1))
        fakeStackRepository.pendingUpdateStacksByBoard[1] = mutableListOf(stack)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(board)
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeStackDeckApi.updatedStacks.isNotEmpty())
        assertEquals(expected = 10, actual = fakeStackDeckApi.updatedStacks[0].first)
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
            serverBoards = mutableListOf(board)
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
    
    private fun createTestBoard(
        id: Int,
        title: String = "Test Board"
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
        lastModified = 1000L,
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
        title: String = "Test Board"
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
        lastModified = 1000,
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
    
    private fun createTestStack(
        id: Int,
        boardId: Int,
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
}

// Extended Fake API with Stack operations
class FakeStackDeckApi : DeckApi {
    val serverBoards = mutableListOf<BoardDTO>()
    val createdStacks = mutableListOf<StackDTO>()
    val updatedStacks = mutableListOf<Pair<Int, StackDTO>>()
    val deletedStackIds = mutableListOf<Int>()
    var failOnStackTitle: String? = null
    
    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?): List<BoardDTO> = serverBoards
    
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
    
    override suspend fun deleteStack(boardId: Int, stackId: Int) {
        deletedStackIds.add(stackId)
    }
    
    override suspend fun createBoard(title: String, color: String): BoardDTO = throw NotImplementedError()
    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?): BoardDTO = throw NotImplementedError()
    override suspend fun deleteBoard(boardId: Int) = throw NotImplementedError()
    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO = throw NotImplementedError()
    override suspend fun undoDeleteBoard(boardId: Int): BoardDTO = throw NotImplementedError()
    override suspend fun addAcl(boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean, permissionManage: Boolean): List<AclRuleDTO> = throw NotImplementedError()
    override suspend fun updateAcl(boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?): AclRuleDTO = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): List<StackDTO> = throw NotImplementedError()
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> = throw NotImplementedError()
    override suspend fun getStack(boardId: Int, stackId: Int, ifNoneMatch: String?): StackDTO = throw NotImplementedError()
    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO = throw NotImplementedError()
    override suspend fun createCard(boardId: Int, stackId: Int, title: String, type: String, description: String?, order: Int?, duedate: String?): CardDTO = throw NotImplementedError()
    override suspend fun updateCard(boardId: Int, stackId: Int, cardId: Int, title: String?, description: String?, type: String?, owner: String?, order: Int?, duedate: String?, archived: Boolean?, done: String?): CardDTO = throw NotImplementedError()
    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) = throw NotImplementedError()
    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?): CardDTO = throw NotImplementedError()
    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO = throw NotImplementedError()
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun getLabel(boardId: Int, labelId: Int): LabelDTO = throw NotImplementedError()
    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
    override fun clearBoardsCache() = throw NotImplementedError()
}

// Extended Fake Stack Repository
class FakeStackRepository : StackRepository {
    val pendingCreateStacksByBoard = mutableMapOf<Int, MutableList<Stack>>()
    val pendingUpdateStacksByBoard = mutableMapOf<Int, MutableList<Stack>>()
    val pendingDeleteStacksByBoard = mutableMapOf<Int, MutableList<Stack>>()
    val replacedStacks = mutableListOf<Pair<Int, Stack>>()
    val syncedStackIds = mutableListOf<Int>()
    val deletedStackIds = mutableListOf<Int>()
    
    override suspend fun getPendingCreateStacks(boardId: Int): List<Stack> =
        pendingCreateStacksByBoard[boardId] ?: emptyList()
    
    override suspend fun getPendingUpdateStacks(boardId: Int): List<Stack> =
        pendingUpdateStacksByBoard[boardId] ?: emptyList()
    
    override suspend fun getPendingDeleteStacks(boardId: Int): List<Stack> =
        pendingDeleteStacksByBoard[boardId] ?: emptyList()
    
    override suspend fun replacePendingStack(oldId: Int, newStack: Stack) {
        replacedStacks.add(oldId to newStack)
    }
    
    override suspend fun markStackAsSynced(stackId: Int) {
        syncedStackIds.add(stackId)
    }
    
    override suspend fun deletePendingStack(stackId: Int) {
        deletedStackIds.add(stackId)
    }
    
    override suspend fun syncStacks(boardId: Int, stacks: List<Stack>) = throw NotImplementedError()
    override suspend fun getStackById(stackId: Int): Stack? = throw NotImplementedError()
    override fun observeStacksForBoard(boardId: Int): kotlinx.coroutines.flow.Flow<List<Stack>> = throw NotImplementedError()
    override suspend fun createStack(boardId: Int, title: String, order: Int): Result<Stack> = throw NotImplementedError()
    override suspend fun updateStack(stack: Stack): Result<Stack> = throw NotImplementedError()
    override suspend fun deleteStack(boardId: Int, stackId: Int): Result<Unit> = throw NotImplementedError()
}
