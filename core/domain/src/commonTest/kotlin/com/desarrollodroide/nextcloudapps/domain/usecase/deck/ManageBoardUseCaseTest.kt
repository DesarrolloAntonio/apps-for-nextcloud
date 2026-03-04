package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageBoardUseCaseTest {

    private lateinit var boardRepository: FakeBoardRepository
    private lateinit var cardRepository: FakeCardRepository
    private lateinit var syncManager: FakeSyncManager
    private lateinit var preferencesRepository: FakeDeckPreferencesRepository
    private lateinit var useCase: ManageBoardUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        boardRepository = FakeBoardRepository()
        cardRepository = FakeCardRepository()
        syncManager = FakeSyncManager()
        preferencesRepository = FakeDeckPreferencesRepository()
        useCase = ManageBoardUseCase(
            boardRepository = boardRepository,
            cardRepository = cardRepository,
            syncManager = syncManager,
            preferencesRepository = preferencesRepository
        )
    }

    // ── updateBoardTitle ─────────────────────────────────────────────

    @Test
    fun `updateBoardTitle with valid title calls repository`() = runTest {
        val board = testBoard(id = 1, title = "Old Title", color = "FF0000")
        boardRepository.updateBoardResult = Result.success(board.copy(title = "New Title"))

        val result = useCase.updateBoardTitle(account, boardId = 1, board = board, newTitle = "New Title")

        assertTrue(result.isSuccess)
        assertEquals(1, boardRepository.updateBoardCalls.size)
        val (id, request) = boardRepository.updateBoardCalls[0]
        assertEquals(1, id)
        assertEquals("New Title", request.title)
        assertEquals("FF0000", request.color) // preserves existing color
        assertEquals(false, request.archived) // preserves existing archived
    }

    @Test
    fun `updateBoardTitle with blank title returns failure`() = runTest {
        val board = testBoard()

        val result = useCase.updateBoardTitle(account, 1, board, "   ")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Board title cannot be empty", result.exceptionOrNull()?.message)
        assertEquals(0, boardRepository.updateBoardCalls.size)
    }

    @Test
    fun `updateBoardTitle with title exceeding 100 chars returns failure`() = runTest {
        val board = testBoard()

        val result = useCase.updateBoardTitle(account, 1, board, "A".repeat(101))

        assertTrue(result.isFailure)
        assertEquals("Board title cannot exceed 100 characters", result.exceptionOrNull()?.message)
        assertEquals(0, boardRepository.updateBoardCalls.size)
    }

    @Test
    fun `updateBoardTitle with exactly 100 chars succeeds`() = runTest {
        val board = testBoard()
        boardRepository.updateBoardResult = Result.success(board)

        val result = useCase.updateBoardTitle(account, 1, board, "A".repeat(100))

        assertTrue(result.isSuccess)
    }

    // ── updateBoardColor ─────────────────────────────────────────────

    @Test
    fun `updateBoardColor with valid hex color calls repository`() = runTest {
        val board = testBoard(id = 1, title = "Board", color = "000000")
        boardRepository.updateBoardResult = Result.success(board.copy(color = "FF5733"))

        val result = useCase.updateBoardColor(account, 1, board, "FF5733")

        assertTrue(result.isSuccess)
        val request = boardRepository.updateBoardCalls[0].second
        assertEquals("FF5733", request.color)
        assertEquals("Board", request.title) // preserves title
    }

    @Test
    fun `updateBoardColor with invalid hex returns failure`() = runTest {
        val board = testBoard()

        val result = useCase.updateBoardColor(account, 1, board, "ZZZZZZ")

        assertTrue(result.isFailure)
        assertEquals("Color must be a valid hex color (6 characters)", result.exceptionOrNull()?.message)
    }

    @Test
    fun `updateBoardColor with hash prefix returns failure`() = runTest {
        val board = testBoard()

        val result = useCase.updateBoardColor(account, 1, board, "#FF5733")

        assertTrue(result.isFailure)
    }

    @Test
    fun `updateBoardColor with 3-char hex returns failure`() = runTest {
        val board = testBoard()

        val result = useCase.updateBoardColor(account, 1, board, "FFF")

        assertTrue(result.isFailure)
    }

    // ── archiveBoard ─────────────────────────────────────────────────

    @Test
    fun `archiveBoard on non-archived board calls repository with archived true`() = runTest {
        val board = testBoard(archived = false)
        boardRepository.updateBoardResult = Result.success(board.copy(archived = true))

        val result = useCase.archiveBoard(account, 1, board)

        assertTrue(result.isSuccess)
        assertEquals(true, boardRepository.updateBoardCalls[0].second.archived)
    }

    @Test
    fun `archiveBoard on already archived board returns failure`() = runTest {
        val board = testBoard(archived = true)

        val result = useCase.archiveBoard(account, 1, board)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals("Board is already archived", result.exceptionOrNull()?.message)
        assertEquals(0, boardRepository.updateBoardCalls.size)
    }

    // ── unarchiveBoard ───────────────────────────────────────────────

    @Test
    fun `unarchiveBoard on archived board calls repository with archived false`() = runTest {
        val board = testBoard(archived = true)
        boardRepository.updateBoardResult = Result.success(board.copy(archived = false))

        val result = useCase.unarchiveBoard(account, 1, board)

        assertTrue(result.isSuccess)
        assertEquals(false, boardRepository.updateBoardCalls[0].second.archived)
    }

    @Test
    fun `unarchiveBoard on non-archived board returns failure`() = runTest {
        val board = testBoard(archived = false)

        val result = useCase.unarchiveBoard(account, 1, board)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals("Board is not archived", result.exceptionOrNull()?.message)
        assertEquals(0, boardRepository.updateBoardCalls.size)
    }

    // ── deleteBoard ──────────────────────────────────────────────────

    @Test
    fun `deleteBoard delegates to repository`() = runTest {
        val result = useCase.deleteBoard(account, 1)

        assertTrue(result.isSuccess)
    }

    @Test
    fun `deleteBoard when repository fails returns failure`() = runTest {
        boardRepository.deleteBoardResult = Result.failure(Exception("Forbidden"))

        val result = useCase.deleteBoard(account, 1)

        assertTrue(result.isFailure)
    }

    // ── cloneBoard ───────────────────────────────────────────────────

    @Test
    fun `cloneBoard delegates to repository with correct params`() = runTest {
        val cloned = testBoard(id = 99, title = "Cloned Board")
        boardRepository.cloneBoardResult = Result.success(cloned)

        val result = useCase.cloneBoard(
            account, boardId = 1,
            withCards = true, withLabels = true
        )

        assertTrue(result.isSuccess)
        assertEquals(99, result.getOrNull()?.id)
    }

    // ── clearBoardsCache / clearLocalCache ───────────────────────────

    @Test
    fun `clearBoardsCache calls repository`() = runTest {
        useCase.clearBoardsCache()
        assertTrue(boardRepository.clearBoardsCacheCalled)
    }

    @Test
    fun `clearLocalCache calls repository`() = runTest {
        useCase.clearLocalCache()
        assertTrue(boardRepository.clearLocalCacheCalled)
    }

    // ── Label management ─────────────────────────────────────────────

    @Test
    fun `createLabel with valid title and color succeeds`() = runTest {
        val result = useCase.createLabel(account, 1, "Bug", "FF0000")

        assertTrue(result.isSuccess)
    }

    @Test
    fun `createLabel with blank title returns failure`() = runTest {
        val result = useCase.createLabel(account, 1, "   ", "FF0000")

        assertTrue(result.isFailure)
        assertEquals("Label title cannot be empty", result.exceptionOrNull()?.message)
    }

    @Test
    fun `createLabel with invalid color returns failure`() = runTest {
        val result = useCase.createLabel(account, 1, "Bug", "NOTACOLOR")

        assertTrue(result.isFailure)
        assertEquals("Color must be a valid hex color (6 characters)", result.exceptionOrNull()?.message)
    }

    @Test
    fun `updateLabel with blank title returns failure`() = runTest {
        val result = useCase.updateLabel(account, 1, 5, "", "FF0000")

        assertTrue(result.isFailure)
    }

    @Test
    fun `updateLabel with invalid color returns failure`() = runTest {
        val result = useCase.updateLabel(account, 1, 5, "Bug", "XYZ")

        assertTrue(result.isFailure)
    }

    @Test
    fun `deleteLabel delegates to repository`() = runTest {
        val result = useCase.deleteLabel(account, 1, 5)

        assertTrue(result.isSuccess)
    }

    // ── Delegation methods ───────────────────────────────────────────

    @Test
    fun `shareBoard delegates to repository`() = runTest {
        val result = useCase.shareBoard(account, 1, "user2")
        assertTrue(result.isSuccess)
    }

    @Test
    fun `removeUserFromBoard delegates to repository`() = runTest {
        val result = useCase.removeUserFromBoard(account, 1, 5)
        assertTrue(result.isSuccess)
    }

    @Test
    fun `updateBoardPermissions delegates to repository`() = runTest {
        val result = useCase.updateBoardPermissions(
            account, 1, 5,
            canEdit = true, canShare = false, canManage = true
        )
        assertTrue(result.isSuccess)
    }

    @Test
    fun `transferBoardOwnership delegates to repository`() = runTest {
        val result = useCase.transferBoardOwnership(account, 1, "newowner")
        assertTrue(result.isSuccess)
    }

    @Test
    fun `refreshBoard delegates to repository`() = runTest {
        boardRepository.refreshBoardResult = Result.success(true)

        val result = useCase.refreshBoard(account, 1)

        assertTrue(result.isSuccess)
    }

    @Test
    fun `getBoardActivity delegates to repository`() = runTest {
        val result = useCase.getBoardActivity(1)
        assertTrue(result.isSuccess)
    }

    @Test
    fun `getCardActivity delegates to repository`() = runTest {
        val result = useCase.getCardActivity(5)
        assertTrue(result.isSuccess)
    }
}
