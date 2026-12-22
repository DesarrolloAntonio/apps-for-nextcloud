package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.deck.userAssignmentOperationId
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SyncPendingOperationsUseCaseTest {

    private lateinit var syncManager: FakeSyncManager
    private lateinit var stackRepository: FakeStackRepository
    private lateinit var cardRepository: FakeCardRepository
    private lateinit var boardRepository: FakeBoardRepository
    private lateinit var commentRepository: FakeCommentRepository
    private lateinit var useCase: SyncPendingOperationsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        syncManager = FakeSyncManager()
        stackRepository = FakeStackRepository()
        cardRepository = FakeCardRepository()
        boardRepository = FakeBoardRepository()
        commentRepository = FakeCommentRepository()
        useCase = SyncPendingOperationsUseCase(
            syncManager, stackRepository, cardRepository,
            boardRepository, commentRepository
        )
    }

    // ── syncPendingOperations ────────────────────────────────────────

    @Test
    fun `syncPendingOperations delegates to syncManager`() = runTest {
        syncManager.syncResult = Result.success(3)

        val result = useCase.syncPendingOperations(account)

        assertTrue(result.isSuccess)
        assertEquals(3, result.getOrNull())
    }

    @Test
    fun `syncPendingOperations when syncManager fails returns failure`() = runTest {
        syncManager.syncResult = Result.failure(Exception("Sync failed"))

        val result = useCase.syncPendingOperations(account)

        assertTrue(result.isFailure)
    }

    // ── syncWithRetry ────────────────────────────────────────────────

    // ── getPendingSyncCount ──────────────────────────────────────────

    @Test
    fun `getPendingSyncCount delegates to syncManager`() = runTest {
        syncManager.pendingSyncCount = 7

        val count = useCase.getPendingSyncCount()

        assertEquals(7, count)
    }

    // ── discardPendingOperation ──────────────────────────────────────

    @Test
    fun `discarding any change of a comment leaves it as the server has it`() = runTest {
        val types = listOf(
            PendingSyncOperationType.COMMENT_CREATE,
            PendingSyncOperationType.COMMENT_UPDATE,
            PendingSyncOperationType.COMMENT_DELETE
        )

        types.forEach { type ->
            useCase.discardPendingOperation(
                PendingSyncOperation(
                    id = "op",
                    type = type,
                    title = UiText.Raw(""),
                    description = UiText.Raw(""),
                    entityId = 9,
                    timestamp = 1
                )
            ).getOrThrow()
        }

        assertEquals(listOf(9, 9, 9), commentRepository.discardedComments)
    }

    @Test
    fun `discardPendingOperation CARD_CREATE deletes pending card`() = runTest {
        val operation = PendingSyncOperation(
            id = "op1",
            type = PendingSyncOperationType.CARD_CREATE,
            title = UiText.Raw("New Card"),
            description = UiText.Raw("Created offline"),
            entityId = 42,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(42), cardRepository.deletedPendingCardIds)
    }

    @Test
    fun `discardPendingOperation CARD_UPDATE marks card as synced and clears cache`() = runTest {
        cardRepository.boardIdByStackId[1] = 10
        stackRepository.stackIdForCard = 1

        val operation = PendingSyncOperation(
            id = "op2",
            type = PendingSyncOperationType.CARD_UPDATE,
            title = UiText.Raw("Updated Card"),
            description = UiText.Raw("Modified offline"),
            entityId = 42,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(42), cardRepository.syncedCardIds)
        // Should have cleared stacks cache for the board
        assertEquals(10, stackRepository.clearStacksCacheBoardId)
    }

    @Test
    fun `discarding a board delete BRINGS BACK the board`() = runTest {
        // `markBoardAsSynced` is not enough: it leaves `deletedAt` set, the board stays hidden and the next
        // sync deletes it on the server anyway.
        val operation = PendingSyncOperation(
            id = "op-board-del",
            type = PendingSyncOperationType.BOARD_DELETE,
            title = UiText.Raw("Board"),
            description = UiText.Raw("Deleted offline"),
            entityId = 7,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(7), boardRepository.undoneBoardDeletes, "the delete mark must be removed")
        assertTrue(boardRepository.markedSynced.isEmpty(), "with a plain \"synced\" the board stays hidden")
    }

    @Test
    fun `discarding a list delete BRINGS BACK the list`() = runTest {
        // With a plain "synced" the list would stay hidden (the queries filter `deletedAt = 0`) until the next
        // board sync brings it back from the server.
        val operation = PendingSyncOperation(
            id = "op-stack-del",
            type = PendingSyncOperationType.STACK_DELETE,
            title = UiText.Raw("List"),
            description = UiText.Raw("Deleted offline"),
            entityId = 5,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(5), stackRepository.undoneStackDeletes)
    }

    @Test
    fun `discarding a board EDIT keeps the local change and does not touch the delete`() = runTest {
        // The negative pair: undoing the delete only applies to BOARD_DELETE; a discarded edit
        // stays as it is, out of the queue.
        val operation = PendingSyncOperation(
            id = "op-board-upd",
            type = PendingSyncOperationType.BOARD_UPDATE,
            title = UiText.Raw("Board"),
            description = UiText.Raw("Renamed offline"),
            entityId = 7,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(7), boardRepository.markedSynced)
        assertTrue(boardRepository.undoneBoardDeletes.isEmpty())
        // Without invalidating the ETag, the next refresh gives 304 and the discarded title stays on the phone
        // (and travels in the next PUT of the board).
        assertTrue(boardRepository.clearBoardsCacheCalled, "the board has to be read again from the server")
    }

    @Test
    fun `discarding the delete of a card brings it back`() = runTest {
        val operation = PendingSyncOperation(
            id = "op3",
            type = PendingSyncOperationType.CARD_DELETE,
            title = UiText.Raw("Deleted Card"),
            description = UiText.Raw("Marked for deletion"),
            entityId = 42,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertTrue(cardRepository.deletedPendingCardIds.isEmpty(), "it would be lost here until the next full refresh")
        assertEquals(listOf(42), cardRepository.syncedCardIds)
    }

    @Test
    fun `discardPendingOperation STACK_CREATE deletes pending stack`() = runTest {
        val operation = PendingSyncOperation(
            id = "op4",
            type = PendingSyncOperationType.STACK_CREATE,
            title = UiText.Raw("New Stack"),
            description = UiText.Raw("Created offline"),
            entityId = 99,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(99), stackRepository.deletedPendingStackIds)
    }

    @Test
    fun `discardPendingOperation STACK_UPDATE marks stack as synced`() = runTest {
        cardRepository.boardIdByStackId[99] = 10
        val operation = PendingSyncOperation(
            id = "op5",
            type = PendingSyncOperationType.STACK_UPDATE,
            title = UiText.Raw("Updated Stack"),
            description = UiText.Raw("Modified offline"),
            entityId = 99,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(99), stackRepository.syncedStackIds)
        // Same as with the board: without invalidating the board ETag, the discarded name stays.
        assertEquals(10, stackRepository.clearStacksCacheBoardId)
    }

    @Test
    fun `discardPendingOperation STACK_DELETE brings back the list`() = runTest {
        // Not `markStackAsSynced`, which leaves `deletedAt` set and the list hidden.
        val operation = PendingSyncOperation(
            id = "op6",
            type = PendingSyncOperationType.STACK_DELETE,
            title = UiText.Raw("Deleted Stack"),
            description = UiText.Raw("Marked for deletion"),
            entityId = 99,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(99), stackRepository.undoneStackDeletes)
        assertTrue(stackRepository.syncedStackIds.isEmpty())
    }

    @Test
    fun `discardPendingOperation USER_ASSIGN drops only the queued assignment`() = runTest {
        // The uid with underscores checks that it is read correctly from the id, which uses them as
        // separator too.
        val operation = userOperation(PendingSyncOperationType.USER_ASSIGN, cardId = 818, uid = "city_ville_1")

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(818 to "city_ville_1"), cardRepository.discardedPendingAssigns)
        assertTrue(cardRepository.syncedAssignedUsers.isEmpty())
    }

    @Test
    fun `discardPendingOperation USER_UNASSIGN leaves the user assigned`() = runTest {
        val operation = userOperation(PendingSyncOperationType.USER_UNASSIGN, cardId = 818, uid = "city_ville_1")

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(818 to "city_ville_1"), cardRepository.syncedAssignedUsers)
        assertTrue(cardRepository.discardedPendingAssigns.isEmpty())
    }

    private fun userOperation(type: PendingSyncOperationType, cardId: Int, uid: String) = PendingSyncOperation(
        id = userAssignmentOperationId(type, cardId, uid),
        type = type,
        title = UiText.Raw("User"),
        description = UiText.Raw(uid),
        entityId = cardId,
        timestamp = 0L
    )

    @Test
    fun `discardPendingOperation with unknown type succeeds silently`() = runTest {
        val operation = PendingSyncOperation(
            id = "op7",
            type = PendingSyncOperationType.BOARD_CREATE,
            title = UiText.Raw("Board"),
            description = UiText.Raw("Not handled yet"),
            entityId = 1,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        // No cards or stacks should be affected
        assertTrue(cardRepository.deletedPendingCardIds.isEmpty())
        assertTrue(stackRepository.deletedPendingStackIds.isEmpty())
    }

    // ── The board counter ──

    @Test
    fun `the board counter counts an assignment and a label made offline`() = runTest {
        // The count of a board also takes in assignments, labels and comments, not only its lists and cards:
        // otherwise it would not match the one of the board list.
        cardRepository.allCards = listOf(testCard(id = 7, stackId = 10), testCard(id = 8, stackId = 99))
        cardRepository.pendingAssignUsers = listOf(
            com.desarrollodroide.nextcloudapps.model.deck.AssignedUser(
                id = -1, cardId = 7,
                participant = com.desarrollodroide.nextcloudapps.model.deck.Owner("me", "me", "me")
            )
        )
        cardRepository.pendingLabelAssignments = listOf(
            com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel(
                cardId = 7, labelId = 3, cardTitle = "t", labelTitle = "l"
            ),
            // Card 8 belongs to another board: it does not count here.
            com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel(
                cardId = 8, labelId = 3, cardTitle = "t", labelTitle = "l"
            )
        )

        val count = useCase.observePendingSyncCountForBoard(boardId = 1, stackIds = setOf(10)).first()

        assertEquals(2, count)
    }
}
