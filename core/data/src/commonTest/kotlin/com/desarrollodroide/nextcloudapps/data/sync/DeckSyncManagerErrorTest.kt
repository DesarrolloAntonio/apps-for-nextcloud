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
class DeckSyncManagerErrorTest {
    
    private lateinit var errorDeckApi: ErrorDeckApi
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
        errorDeckApi = ErrorDeckApi()
        fakeBoardRepository = FakeBoardRepository()
        fakeStackRepository = FakeStackRepository()
        fakeCardRepository = FakeCardRepository()
        
        syncManager = DeckSyncManager(
            deckApi = errorDeckApi,
            boardRepository = fakeBoardRepository,
            stackRepository = fakeStackRepository,
            cardRepository = fakeCardRepository
        )
    }
    
    @Test
    fun `sync fails when getBoards throws exception`() = runTest {
        errorDeckApi.shouldFailGetBoards = true
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isFailure)
    }
    
    @Test
    fun `sync continues after one board create fails`() = runTest {
        val board1 = createTestBoard(id = -1, title = "Board 1")
        val board2 = createTestBoard(id = -2, title = "Board 2")
        
        fakeBoardRepository.pendingCreateBoards.addAll(listOf(board1, board2))
        errorDeckApi.failOnTitle = "Board 1"
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertEquals(expected = 1, actual = errorDeckApi.createdBoards.size)
        assertEquals(expected = "Board 2", actual = errorDeckApi.createdBoards[0].title)
    }
    
    @Test
    fun `sync continues after one board update fails`() = runTest {
        val board1 = createTestBoard(id = 1, title = "Board 1", lastModified = 2000L)
        val board2 = createTestBoard(id = 2, title = "Board 2", lastModified = 2000L)
        val serverBoard1 = createTestBoardDTO(id = 1, title = "Old 1", lastModified = 1000)
        val serverBoard2 = createTestBoardDTO(id = 2, title = "Old 2", lastModified = 1000)
        
        errorDeckApi.serverBoards.addAll(listOf(serverBoard1, serverBoard2))
        fakeBoardRepository.pendingUpdateBoards.addAll(listOf(board1, board2))
        errorDeckApi.failOnBoardId = 1
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertEquals(expected = 1, actual = errorDeckApi.updatedBoards.size)
        assertEquals(expected = 2, actual = errorDeckApi.updatedBoards[0].first)
    }
    
    @Test
    fun `sync continues after one board delete fails`() = runTest {
        val board1 = createTestBoard(id = 1, title = "Board 1")
        val board2 = createTestBoard(id = 2, title = "Board 2")
        
        fakeBoardRepository.pendingDeleteBoards.addAll(listOf(board1, board2))
        errorDeckApi.failDeleteOnBoardId = 1
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertEquals(expected = 1, actual = errorDeckApi.deletedBoardIds.size)
        assertEquals(expected = 2, actual = errorDeckApi.deletedBoardIds[0])
    }
    
    @Test
    fun `sync handles network timeout gracefully`() = runTest {
        errorDeckApi.shouldTimeout = true
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isFailure)
        val exception = result.exceptionOrNull()
        assertTrue(exception is NetworkTimeoutException)
    }
    
    @Test
    fun `sync handles 401 unauthorized gracefully`() = runTest {
        errorDeckApi.shouldReturn401 = true
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isFailure)
        val exception = result.exceptionOrNull()
        assertTrue(exception is UnauthorizedException)
    }
    
    @Test
    fun `sync handles 404 not found gracefully`() = runTest {
        val board = createTestBoard(id = 1, title = "Board 1")
        fakeBoardRepository.pendingUpdateBoards.add(board)
        errorDeckApi.shouldReturn404 = true
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertTrue(fakeBoardRepository.deletedBoardIds.contains(1))
    }
    
    @Test
    fun `sync handles 500 server error gracefully`() = runTest {
        errorDeckApi.shouldReturn500 = true
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isFailure)
        val exception = result.exceptionOrNull()
        assertTrue(exception is ServerErrorException)
    }
    
    @Test
    fun `sync with invalid json response fails gracefully`() = runTest {
        errorDeckApi.shouldReturnInvalidJson = true
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isFailure)
    }
    
    @Test
    fun `sync partial success returns count of successful operations`() = runTest {
        val boards = (1..5).map { createTestBoard(id = -it, title = "Board $it") }
        fakeBoardRepository.pendingCreateBoards.addAll(boards)
        
        errorDeckApi.failOnTitle = "Board 3"
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 4, actual = result.getOrNull())
        assertEquals(expected = 4, actual = errorDeckApi.createdBoards.size)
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
}

// Custom exceptions para simular errores
class NetworkTimeoutException : Exception("Network timeout")
class UnauthorizedException : Exception("401 Unauthorized")
class ServerErrorException : Exception("500 Server Error")

// Fake API que puede simular errores
class ErrorDeckApi : DeckApi {
    val serverBoards = mutableListOf<BoardDTO>()
    val createdBoards = mutableListOf<BoardDTO>()
    val updatedBoards = mutableListOf<Pair<Int, BoardDTO>>()
    val deletedBoardIds = mutableListOf<Int>()
    
    var shouldFailGetBoards = false
    var shouldTimeout = false
    var shouldReturn401 = false
    var shouldReturn404 = false
    var shouldReturn500 = false
    var shouldReturnInvalidJson = false
    var failOnTitle: String? = null
    var failOnBoardId: Int? = null
    var failDeleteOnBoardId: Int? = null
    
    override suspend fun getBoards(details: Boolean): List<BoardDTO> {
        if (shouldFailGetBoards) throw Exception("Failed to get boards")
        if (shouldTimeout) throw NetworkTimeoutException()
        if (shouldReturn401) throw UnauthorizedException()
        if (shouldReturn500) throw ServerErrorException()
        if (shouldReturnInvalidJson) throw Exception("Invalid JSON")
        return serverBoards
    }
    
    override suspend fun createBoard(title: String, color: String): BoardDTO {
        if (shouldTimeout) throw NetworkTimeoutException()
        if (shouldReturn401) throw UnauthorizedException()
        if (shouldReturn500) throw ServerErrorException()
        if (failOnTitle == title) throw Exception("Failed to create board: $title")
        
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
        title: String,
        color: String,
        archived: Boolean
    ): BoardDTO {
        if (shouldTimeout) throw NetworkTimeoutException()
        if (shouldReturn401) throw UnauthorizedException()
        if (shouldReturn404) throw Exception("404 Board not found")
        if (shouldReturn500) throw ServerErrorException()
        if (failOnBoardId == boardId) throw Exception("Failed to update board: $boardId")
        
        val updated = serverBoards.find { it.id == boardId }?.copy(
            title = title,
            color = color,
            archived = archived
        ) ?: throw Exception("Board not found")
        updatedBoards.add(boardId to updated)
        return updated
    }
    
    override suspend fun deleteBoard(boardId: Int) {
        if (shouldTimeout) throw NetworkTimeoutException()
        if (shouldReturn401) throw UnauthorizedException()
        if (shouldReturn404) throw Exception("404 Board not found")
        if (shouldReturn500) throw ServerErrorException()
        if (failDeleteOnBoardId == boardId) throw Exception("Failed to delete board: $boardId")
        
        deletedBoardIds.add(boardId)
    }
    
    override suspend fun getBoard(boardId: Int, details: Boolean): BoardDTO = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, title: String, color: String, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
}
