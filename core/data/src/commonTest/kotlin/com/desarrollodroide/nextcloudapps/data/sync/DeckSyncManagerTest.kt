package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardSettingsDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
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
    
    private lateinit var fakeDeckApi: FakeDeckApi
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
        fakeDeckApi = FakeDeckApi()
        fakeBoardRepository = FakeBoardRepository()
        fakeStackRepository = FakeStackRepository()
        fakeCardRepository = FakeCardRepository()
        
        syncManager = DeckSyncManager(
            deckApi = fakeDeckApi,
            boardRepository = fakeBoardRepository,
            stackRepository = fakeStackRepository,
            cardRepository = fakeCardRepository
        )
    }
    
    @Test
    fun `sync with no pending operations returns zero`() = runTest {
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 0, actual = result.getOrNull())
    }
    
    @Test
    fun `sync pending create board successfully creates on server`() = runTest {
        val localBoard = createTestBoard(id = -1, title = "New Board")
        fakeBoardRepository.pendingCreateBoards.add(localBoard)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeDeckApi.createdBoards.isNotEmpty())
        assertTrue(fakeBoardRepository.replacedBoards.isNotEmpty())
    }
    
    @Test
    fun `sync pending update board when server unchanged pushes local changes`() = runTest {
        val localBoard = createTestBoard(
            id = 1,
            title = "Updated Title",
            lastModified = 2000L
        )
        val serverBoard = createTestBoardDTO(
            id = 1,
            title = "Old Title",
            lastModified = 1000
        )
        
        fakeDeckApi.serverBoards.add(serverBoard)
        fakeBoardRepository.pendingUpdateBoards.add(localBoard)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeDeckApi.updatedBoards.isNotEmpty())
        assertTrue(fakeBoardRepository.syncedBoardIds.contains(1))
    }
    
    @Test
    fun `sync pending update board when server newer discards local changes`() = runTest {
        val localBoard = createTestBoard(
            id = 1,
            title = "Local Changes",
            lastModified = 1000L
        )
        val serverBoard = createTestBoardDTO(
            id = 1,
            title = "Server Changes",
            lastModified = 2000
        )
        
        fakeDeckApi.serverBoards.add(serverBoard)
        fakeBoardRepository.pendingUpdateBoards.add(localBoard)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeBoardRepository.replacedBoards.isNotEmpty())
        assertTrue(fakeDeckApi.updatedBoards.isEmpty())
    }
    
    @Test
    fun `sync pending delete board successfully deletes from server`() = runTest {
        val boardToDelete = createTestBoard(id = 1, title = "To Delete")
        fakeBoardRepository.pendingDeleteBoards.add(boardToDelete)
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeDeckApi.deletedBoardIds.contains(1))
        assertTrue(fakeBoardRepository.deletedBoardIds.contains(1))
    }
    
    @Test
    fun `getPendingSyncCount returns correct total`() = runTest {
        fakeBoardRepository.pendingCreateBoards.addAll(listOf(
            createTestBoard(id = 1),
            createTestBoard(id = 2)
        ))
        fakeBoardRepository.pendingUpdateBoards.add(createTestBoard(id = 3))
        fakeBoardRepository.pendingDeleteBoards.add(createTestBoard(id = 4))
        fakeCardRepository.pendingCreateCards.add(createTestCard(id = 1))
        fakeCardRepository.pendingUpdateCards.add(createTestCard(id = 2))
        fakeCardRepository.pendingDeleteCards.add(createTestCard(id = 3))
        
        val count = syncManager.getPendingSyncCount()
        
        assertEquals(expected = 7, actual = count)
    }
    
    private fun createTestBoard(
        id: Int,
        title: String = "Test Board",
        color: String = "0000FF",
        lastModified: Long = 1000L
    ): Board = Board(
        id = id,
        title = title,
        color = color,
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
        syncStatus = SyncStatus.PENDING_CREATE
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
    
    private fun createTestCard(
        id: Int,
        stackId: Int = 1
    ): Card = Card(
        id = id,
        stackId = stackId,
        title = "Test Card",
        description = "",
        type = "plain",
        order = 0,
        archived = false,
        done = false,
        duedate = null,
        owner = "user1",
        lastModified = 1000L,
        createdAt = 1000L,
        deletedAt = 0,
        commentsUnread = 0,
        attachmentCount = 0,
        overdue = false,
        etag = "etag$id",
        labels = null,
        assignedUsers = null,
        attachments = null
    )
}

// Fake implementations for testing
class FakeDeckApi : DeckApi {
    val serverBoards = mutableListOf<BoardDTO>()
    val createdBoards = mutableListOf<BoardDTO>()
    val updatedBoards = mutableListOf<Pair<Int, BoardDTO>>()
    val deletedBoardIds = mutableListOf<Int>()
    
    override suspend fun getBoards(details: Boolean): List<BoardDTO> = serverBoards
    
    override suspend fun createBoard(title: String, color: String): BoardDTO {
        val newBoard = BoardDTO(
            id = 100,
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
        title: String,
        color: String,
        archived: Boolean
    ): BoardDTO {
        val updated = serverBoards.find { it.id == boardId }?.copy(
            title = title,
            color = color,
            archived = archived
        ) ?: throw Exception("Board not found")
        updatedBoards.add(boardId to updated)
        return updated
    }
    
    override suspend fun deleteBoard(boardId: Int) {
        deletedBoardIds.add(boardId)
    }
    
    // Métodos no implementados (no necesarios para estos tests)
    override suspend fun getBoard(boardId: Int, details: Boolean): BoardDTO = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, title: String, color: String, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
}

class FakeBoardRepository : BoardRepository {
    val pendingCreateBoards = mutableListOf<Board>()
    val pendingUpdateBoards = mutableListOf<Board>()
    val pendingDeleteBoards = mutableListOf<Board>()
    val replacedBoards = mutableListOf<Pair<Int, Board>>()
    val syncedBoardIds = mutableListOf<Int>()
    val deletedBoardIds = mutableListOf<Int>()
    
    override suspend fun getPendingCreateBoards(): List<Board> = pendingCreateBoards
    override suspend fun getPendingUpdateBoards(): List<Board> = pendingUpdateBoards
    override suspend fun getPendingDeleteBoards(): List<Board> = pendingDeleteBoards
    
    override suspend fun replacePendingBoard(oldId: Int, newBoard: Board) {
        replacedBoards.add(oldId to newBoard)
    }
    
    override suspend fun markBoardAsSynced(boardId: Int) {
        syncedBoardIds.add(boardId)
    }
    
    override suspend fun deletePendingBoard(boardId: Int) {
        deletedBoardIds.add(boardId)
    }
    
    override fun observePendingCreateBoards(): Flow<List<Board>> = flowOf(pendingCreateBoards)
    override fun observePendingUpdateBoards(): Flow<List<Board>> = flowOf(pendingUpdateBoards)
    override fun observePendingDeleteBoards(): Flow<List<Board>> = flowOf(pendingDeleteBoards)
    
    // Métodos no implementados
    override suspend fun syncBoards(boards: List<Board>) = throw NotImplementedError()
    override suspend fun getBoardById(boardId: Int): Board? = throw NotImplementedError()
    override fun observeBoards(): Flow<List<Board>> = throw NotImplementedError()
    override fun observeBoardWithStacks(boardId: Int): Flow<Board?> = throw NotImplementedError()
    override suspend fun createBoard(title: String, color: String): Result<Board> = throw NotImplementedError()
    override suspend fun updateBoard(board: Board): Result<Board> = throw NotImplementedError()
    override suspend fun deleteBoard(boardId: Int): Result<Unit> = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, title: String, color: String): Result<Board> = throw NotImplementedError()
}

class FakeStackRepository : StackRepository {
    override suspend fun getPendingCreateStacks(boardId: Int): List<Stack> = emptyList()
    override suspend fun getPendingUpdateStacks(boardId: Int): List<Stack> = emptyList()
    override suspend fun getPendingDeleteStacks(boardId: Int): List<Stack> = emptyList()
    override suspend fun replacePendingStack(oldId: Int, newStack: Stack) {}
    override suspend fun markStackAsSynced(stackId: Int) {}
    override suspend fun deletePendingStack(stackId: Int) {}
    
    // Métodos no implementados
    override suspend fun syncStacks(boardId: Int, stacks: List<Stack>) = throw NotImplementedError()
    override suspend fun getStackById(stackId: Int): Stack? = throw NotImplementedError()
    override fun observeStacksForBoard(boardId: Int): Flow<List<Stack>> = throw NotImplementedError()
    override suspend fun createStack(boardId: Int, title: String, order: Int): Result<Stack> = throw NotImplementedError()
    override suspend fun updateStack(stack: Stack): Result<Stack> = throw NotImplementedError()
    override suspend fun deleteStack(boardId: Int, stackId: Int): Result<Unit> = throw NotImplementedError()
}

class FakeCardRepository : CardRepository {
    val pendingCreateCards = mutableListOf<Card>()
    val pendingUpdateCards = mutableListOf<Card>()
    val pendingDeleteCards = mutableListOf<Card>()
    
    override suspend fun getPendingCreateCards(): List<Card> = pendingCreateCards
    override suspend fun getPendingUpdateCards(): List<Card> = pendingUpdateCards
    override suspend fun getPendingDeleteCards(): List<Card> = pendingDeleteCards
    override suspend fun getBoardIdForStack(stackId: Int): Int = 1
    override suspend fun replacePendingCard(oldId: Int, newCard: Card) {}
    override suspend fun markCardAsSynced(cardId: Int) {}
    override suspend fun deletePendingCard(cardId: Int) {}
    
    override fun observePendingCreateCards(): Flow<List<Card>> = flowOf(pendingCreateCards)
    override fun observePendingUpdateCards(): Flow<List<Card>> = flowOf(pendingUpdateCards)
    override fun observePendingDeleteCards(): Flow<List<Card>> = flowOf(pendingDeleteCards)
    
    // Métodos no implementados
    override suspend fun syncCards(stackId: Int, cards: List<Card>) = throw NotImplementedError()
    override suspend fun getCardById(cardId: Int): Card? = throw NotImplementedError()
    override fun observeCardsForStack(stackId: Int): Flow<List<Card>> = throw NotImplementedError()
    override suspend fun createCard(boardId: Int, stackId: Int, title: String, type: String, description: String?, order: Int, duedate: String?): Result<Card> = throw NotImplementedError()
    override suspend fun updateCard(card: Card): Result<Card> = throw NotImplementedError()
    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int): Result<Unit> = throw NotImplementedError()
    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?): Result<Card> = throw NotImplementedError()
}
