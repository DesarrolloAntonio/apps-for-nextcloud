package com.desarrollodroide.nextcloudapps.data.sync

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
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeckSyncManagerErrorTest {
    
    private lateinit var errorDeckApi: ErrorDeckApi
    private lateinit var fakeCommentsApi: BaseFakeCommentsApi
    private lateinit var fakeBoardRepository: BaseFakeBoardRepository
    private lateinit var fakeStackRepository: BaseFakeStackRepository
    private lateinit var fakeCardRepository: BaseFakeCardRepository
    private lateinit var fakeCommentRepository: BaseFakeCommentRepository
    private lateinit var syncManager: DeckSyncManager

    private val testAccount = createTestAccount()

    @BeforeTest
    fun setup() {
        errorDeckApi = ErrorDeckApi()
        fakeCommentsApi = BaseFakeCommentsApi()
        fakeBoardRepository = BaseFakeBoardRepository()
        fakeStackRepository = BaseFakeStackRepository()
        fakeCardRepository = BaseFakeCardRepository()
        fakeCommentRepository = BaseFakeCommentRepository()

        syncManager = DeckSyncManager(
            deckApi = errorDeckApi,
            commentsApi = fakeCommentsApi,
            boardRepository = fakeBoardRepository,
            stackRepository = fakeStackRepository,
            cardRepository = fakeCardRepository,
            commentRepository = fakeCommentRepository,
            signOutGuard = SignOutGuard()
        )
    }
    
    @Test
    fun `sync fails when getBoards throws exception`() = runTest {
        fakeBoardRepository.pendingCreateBoards += createTestBoard(id = -1, title = "Board 1")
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
        fakeBoardRepository.pendingCreateBoards += createTestBoard(id = -1, title = "Board 1")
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
        fakeBoardRepository.pendingCreateBoards += createTestBoard(id = -1, title = "Board 1")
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
        fakeBoardRepository.pendingCreateBoards += createTestBoard(id = -1, title = "Board 1")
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
        fakeBoardRepository.pendingCreateBoards += createTestBoard(id = -1, title = "Board 1")
        errorDeckApi.shouldReturnInvalidJson = true
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isFailure)
    }
    
    @Test
    fun `sync partial success returns count of successful operations`() = runTest {
        val boards = (1..5).map { createTestBoard(id = -it, title = "Board $it", syncStatus = SyncStatus.PENDING_CREATE) }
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
}

// Fake API that can simulate errors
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
    
    override suspend fun getBoards(
        details: Boolean,
        modifiedSince: String?,
        ifNoneMatch: String?
    ): BoardsResponse {
        if (shouldFailGetBoards) throw Exception("Failed to get boards")
        if (shouldTimeout) throw NetworkTimeoutException()
        if (shouldReturn401) throw UnauthorizedException()
        if (shouldReturn500) throw ServerErrorException()
        if (shouldReturnInvalidJson) throw Exception("Invalid JSON")
        return BoardsResponse(boards = serverBoards, etag = null)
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
        title: String?,
        color: String?,
        archived: Boolean?
    ): BoardDTO {
        if (shouldTimeout) throw NetworkTimeoutException()
        if (shouldReturn401) throw UnauthorizedException()
        if (shouldReturn404) throw Exception("404 Board not found")
        if (shouldReturn500) throw ServerErrorException()
        if (failOnBoardId == boardId) throw Exception("Failed to update board: $boardId")
        
        val updated = serverBoards.find { it.id == boardId }?.copy(
            title = title ?: "",
            color = color ?: "",
            archived = archived ?: false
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
    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO = throw NotImplementedError()
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()

    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
}
