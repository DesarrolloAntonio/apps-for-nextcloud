package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageBoardUseCaseTest {

    private lateinit var boardRepository: FakeBoardRepository
    private lateinit var syncManager: FakeSyncManager
    private lateinit var useCase: ManageBoardUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        boardRepository = FakeBoardRepository()
        syncManager = FakeSyncManager()
        useCase = ManageBoardUseCase(
            boardRepository = boardRepository,
            syncManager = syncManager
        )
    }

    // ── syncBoards ───────────────────────────────────────────────────

    @Test
    fun `two syncs at once run one behind the other`() = runTest {
        // What the repository notes down about a download is only good for its own merge.
        val first = async { useCase.syncBoards(account) }
        val second = async { useCase.syncBoards(account) }
        first.await().getOrThrow()
        second.await().getOrThrow()

        assertEquals(listOf("fetch", "merge", "fetch", "merge"), boardRepository.syncSteps)
    }

    @Test
    fun `anything pending makes the server send the boards`() = runTest {
        // A comment or a list renamed offline: the server would say that nothing has changed, and they would not go up.
        syncManager.pendingSyncCount = 1

        useCase.syncBoards(account).getOrThrow()

        assertEquals(1, boardRepository.cacheClears)
    }

    @Test
    fun `with nothing pending the server may say that nothing has changed`() = runTest {
        useCase.syncBoards(account).getOrThrow()

        assertEquals(0, boardRepository.cacheClears)
    }

    // ── updateBoardTitle ─────────────────────────────────────────────

    @Test
    fun `updateBoardTitle with valid title calls repository`() = runTest {
        val board = testBoard(id = 1, title = "Old Title", color = "FF0000")
        boardRepository.updateBoardResult = Result.success(board.copy(title = "New Title"))

        val result = useCase.updateBoardTitle(account, boardId = 1, newTitle = "New Title")

        assertTrue(result.isSuccess)
        assertEquals(1, boardRepository.updateBoardCalls.size)
        val (id, request) = boardRepository.updateBoardCalls[0]
        assertEquals(1, id)
        // Nothing else: the copy of the device may be behind, and it would undo what was changed on the web.
        assertEquals(UpdateBoardRequest(title = "New Title"), request)
    }

    @Test
    fun `updateBoardTitle with blank title returns failure`() = runTest {
        val result = useCase.updateBoardTitle(account, 1, "   ")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(UiMessage.BOARD_TITLE_EMPTY.text(), result.exceptionOrNull()?.uiText())
        assertEquals(0, boardRepository.updateBoardCalls.size)
    }

    @Test
    fun `updateBoardTitle with title exceeding 100 chars returns failure`() = runTest {
        val result = useCase.updateBoardTitle(account, 1, "A".repeat(101))

        assertTrue(result.isFailure)
        assertEquals(UiMessage.BOARD_TITLE_TOO_LONG.text(100), result.exceptionOrNull()?.uiText())
        assertEquals(0, boardRepository.updateBoardCalls.size)
    }

    @Test
    fun `updateBoardTitle with exactly 100 chars succeeds`() = runTest {
        val board = testBoard()
        boardRepository.updateBoardResult = Result.success(board)

        val result = useCase.updateBoardTitle(account, 1, "A".repeat(100))

        assertTrue(result.isSuccess)
    }

    // ── updateBoardColor ─────────────────────────────────────────────

    // ── archiveBoard ─────────────────────────────────────────────────

    @Test
    fun `archiveBoard on non-archived board calls repository with archived true`() = runTest {
        val board = testBoard(archived = false)
        boardRepository.updateBoardResult = Result.success(board.copy(archived = true))

        val result = useCase.archiveBoard(account, 1, board)

        assertTrue(result.isSuccess)
        assertEquals(UpdateBoardRequest(archived = true), boardRepository.updateBoardCalls[0].second)
    }

    @Test
    fun `archiveBoard on already archived board returns failure`() = runTest {
        val board = testBoard(archived = true)

        val result = useCase.archiveBoard(account, 1, board)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals(UiMessage.BOARD_ALREADY_ARCHIVED.text(), result.exceptionOrNull()?.uiText())
        assertEquals(0, boardRepository.updateBoardCalls.size)
    }

    // ── unarchiveBoard ───────────────────────────────────────────────

    @Test
    fun `unarchiveBoard on archived board calls repository with archived false`() = runTest {
        val board = testBoard(archived = true)
        boardRepository.updateBoardResult = Result.success(board.copy(archived = false))

        val result = useCase.unarchiveBoard(account, 1, board)

        assertTrue(result.isSuccess)
        assertEquals(UpdateBoardRequest(archived = false), boardRepository.updateBoardCalls[0].second)
    }

    @Test
    fun `unarchiveBoard on non-archived board returns failure`() = runTest {
        val board = testBoard(archived = false)

        val result = useCase.unarchiveBoard(account, 1, board)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals(UiMessage.BOARD_NOT_IN_ARCHIVE.text(), result.exceptionOrNull()?.uiText())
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
        assertEquals(UiMessage.LABEL_TITLE_EMPTY.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `createLabel with invalid color returns failure`() = runTest {
        val result = useCase.createLabel(account, 1, "Bug", "NOTACOLOR")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.COLOR_NOT_VALID.text(), result.exceptionOrNull()?.uiText())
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
        val result = useCase.shareBoard(account, 1, User(id = "user2", username = "user2", displayName = "User 2"))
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
