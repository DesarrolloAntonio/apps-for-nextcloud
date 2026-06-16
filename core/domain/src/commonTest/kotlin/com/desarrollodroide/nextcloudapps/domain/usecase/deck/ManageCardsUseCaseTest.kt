package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageCardsUseCaseTest {

    private lateinit var cardRepository: FakeCardRepository
    private lateinit var useCase: ManageCardsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        cardRepository = FakeCardRepository()
        useCase = ManageCardsUseCase(cardRepository)
    }

    // ── createCard ───────────────────────────────────────────────────

    @Test
    fun `createCard with valid title calls repository`() = runTest {
        val expectedCard = testCard(title = "New Card")
        cardRepository.createCardResult = Result.success(expectedCard)

        val result = useCase.createCard(account, boardId = 1, stackId = 10, title = "New Card")

        assertTrue(result.isSuccess)
        assertEquals("New Card", result.getOrNull()?.title)
        assertEquals(1, cardRepository.createCardCalls.size)
        assertEquals("New Card", cardRepository.createCardCalls[0].title)
    }

    @Test
    fun `createCard with blank title returns failure without calling repository`() = runTest {
        val result = useCase.createCard(account, boardId = 1, stackId = 10, title = "   ")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Card title cannot be empty", result.exceptionOrNull()?.message)
        assertEquals(0, cardRepository.createCardCalls.size)
    }

    @Test
    fun `createCard with empty title returns failure`() = runTest {
        val result = useCase.createCard(account, boardId = 1, stackId = 10, title = "")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0, cardRepository.createCardCalls.size)
    }

    @Test
    fun `createCard with title exceeding 255 chars returns failure`() = runTest {
        val longTitle = "A".repeat(256)
        val result = useCase.createCard(account, boardId = 1, stackId = 10, title = longTitle)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Card title cannot exceed 255 characters", result.exceptionOrNull()?.message)
        assertEquals(0, cardRepository.createCardCalls.size)
    }

    @Test
    fun `createCard with title exactly 255 chars succeeds`() = runTest {
        val exactTitle = "A".repeat(255)
        cardRepository.createCardResult = Result.success(testCard(title = exactTitle))

        val result = useCase.createCard(account, boardId = 1, stackId = 10, title = exactTitle)

        assertTrue(result.isSuccess)
        assertEquals(1, cardRepository.createCardCalls.size)
    }

    @Test
    fun `createCard passes description and dueDate to request`() = runTest {
        cardRepository.createCardResult = Result.success(testCard())

        useCase.createCard(
            account, boardId = 1, stackId = 10,
            title = "Card", description = "Some desc", dueDate = "2024-12-31T00:00:00+00:00"
        )

        assertEquals(1, cardRepository.createCardCalls.size)
        val request = cardRepository.createCardCalls[0]
        assertEquals("Some desc", request.description)
        assertEquals("2024-12-31T00:00:00+00:00", request.duedate)
    }

    @Test
    fun `createCard sets order to 999 by default`() = runTest {
        cardRepository.createCardResult = Result.success(testCard())

        useCase.createCard(account, boardId = 1, stackId = 10, title = "Card")

        assertEquals(999, cardRepository.createCardCalls[0].order)
    }

    @Test
    fun `createCard when repository fails returns failure`() = runTest {
        cardRepository.createCardResult = Result.failure(Exception("Network error"))

        val result = useCase.createCard(account, boardId = 1, stackId = 10, title = "Card")

        assertTrue(result.isFailure)
        assertEquals("Network error", result.exceptionOrNull()?.message)
    }

    // ── updateCard ───────────────────────────────────────────────────

    @Test
    fun `updateCard with valid title calls repository`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard(title = "Updated"))

        val result = useCase.updateCard(
            account, boardId = 1, stackId = 10, cardId = 5, title = "Updated"
        )

        assertTrue(result.isSuccess)
        assertEquals(1, cardRepository.updateCardCalls.size)
        assertEquals(5, cardRepository.updateCardCalls[0].first)
        assertEquals("Updated", cardRepository.updateCardCalls[0].second.title)
    }

    @Test
    fun `updateCard with blank title returns failure`() = runTest {
        val result = useCase.updateCard(
            account, boardId = 1, stackId = 10, cardId = 5, title = "  "
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0, cardRepository.updateCardCalls.size)
    }

    @Test
    fun `updateCard with title exceeding 255 chars returns failure`() = runTest {
        val result = useCase.updateCard(
            account, boardId = 1, stackId = 10, cardId = 5, title = "A".repeat(256)
        )

        assertTrue(result.isFailure)
        assertEquals(0, cardRepository.updateCardCalls.size)
    }

    @Test
    fun `updateCard with null title skips validation and calls repository`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard())

        val result = useCase.updateCard(
            account, boardId = 1, stackId = 10, cardId = 5,
            title = null, description = "Updated desc"
        )

        assertTrue(result.isSuccess)
        assertEquals(1, cardRepository.updateCardCalls.size)
        val request = cardRepository.updateCardCalls[0].second
        assertEquals(null, request.title)
        assertEquals("Updated desc", request.description)
    }

    @Test
    fun `updateCard sets type to plain and owner to account username`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard())

        useCase.updateCard(account, boardId = 1, stackId = 10, cardId = 5, title = "Test")

        val request = cardRepository.updateCardCalls[0].second
        assertEquals("plain", request.type)
        assertEquals("testuser", request.owner)
    }

    // ── deleteCard ───────────────────────────────────────────────────

    @Test
    fun `deleteCard calls repository and returns success`() = runTest {
        val result = useCase.deleteCard(account, boardId = 1, stackId = 10, cardId = 5)

        assertTrue(result.isSuccess)
        assertEquals(1, cardRepository.deleteCardCalls.size)
        assertEquals(5, cardRepository.deleteCardCalls[0])
    }

    @Test
    fun `deleteCard when repository fails returns failure`() = runTest {
        cardRepository.deleteCardResult = Result.failure(Exception("Not found"))

        val result = useCase.deleteCard(account, boardId = 1, stackId = 10, cardId = 5)

        assertTrue(result.isFailure)
    }

    // ── moveCard ─────────────────────────────────────────────────────

    @Test
    fun `moveCard calls reorderCard with correct params and returns matched card`() = runTest {
        val movedCard = testCard(id = 5, stackId = 20)
        cardRepository.reorderCardResult = Result.success(listOf(
            testCard(id = 3), movedCard, testCard(id = 7)
        ))

        val result = useCase.moveCard(
            account, boardId = 1, stackId = 10, cardId = 5,
            newStackId = 20, position = 2
        )

        assertTrue(result.isSuccess)
        assertEquals(5, result.getOrNull()?.id)
        val call = cardRepository.reorderCardCalls[0]
        assertEquals(5, call.cardId)
        assertEquals(20, call.newStackId)
        assertEquals(2, call.order)
    }

    @Test
    fun `moveCard returns first card when moved card not found in result`() = runTest {
        // This tests the fallback: cards.find { it.id == cardId } ?: cards.first()
        cardRepository.reorderCardResult = Result.success(listOf(
            testCard(id = 3), testCard(id = 7)
        ))

        val result = useCase.moveCard(
            account, boardId = 1, stackId = 10, cardId = 99,
            newStackId = 20, position = 0
        )

        assertTrue(result.isSuccess)
        assertEquals(3, result.getOrNull()?.id) // falls back to first()
    }

    // ── toggleCardDone ───────────────────────────────────────────────

    @Test
    fun `toggleCardDone when isDone is false sets done to timestamp`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard(done = "2024-01-01T00:00:00Z"))

        val result = useCase.toggleCardDone(
            account, boardId = 1, stackId = 10, cardId = 5,
            isDone = false, currentTitle = "Card Title"
        )

        assertTrue(result.isSuccess)
        val request = cardRepository.updateCardCalls[0].second
        assertNotNull(request.done) // Should be a timestamp string
        assertEquals("Card Title", request.title)
    }

    @Test
    fun `toggleCardDone when isDone is true sets done to null`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard(done = null))

        val result = useCase.toggleCardDone(
            account, boardId = 1, stackId = 10, cardId = 5,
            isDone = true, currentTitle = "Card Title"
        )

        assertTrue(result.isSuccess)
        val request = cardRepository.updateCardCalls[0].second
        assertEquals(null, request.done)
    }

    // ── archiveCard / unarchiveCard ──────────────────────────────────

    @Test
    fun `archiveCard sets archived to true`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard(archived = true))

        val result = useCase.archiveCard(
            account, boardId = 1, stackId = 10, cardId = 5, currentTitle = "Card"
        )

        assertTrue(result.isSuccess)
        val request = cardRepository.updateCardCalls[0].second
        assertEquals(true, request.archived)
    }

    @Test
    fun `unarchiveCard sets archived to false`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard(archived = false))

        val result = useCase.unarchiveCard(
            account, boardId = 1, stackId = 10, cardId = 5, currentTitle = "Card"
        )

        assertTrue(result.isSuccess)
        val request = cardRepository.updateCardCalls[0].second
        assertEquals(false, request.archived)
    }

    // ── copyCardToBoard ──────────────────────────────────────────────

    @Test
    fun `copyCardToBoard creates new card in target board`() = runTest {
        val sourceCard = testCard(id = 5, title = "Original", description = "Desc", duedate = "2024-12-31")
        val copiedCard = testCard(id = 100, title = "Original")
        cardRepository.createCardResult = Result.success(copiedCard)

        val result = useCase.copyCardToBoard(
            account, card = sourceCard, targetBoardId = 2, targetStackId = 20
        )

        assertTrue(result.isSuccess)
        assertEquals(100, result.getOrNull()?.id)
        val request = cardRepository.createCardCalls[0]
        assertEquals("Original", request.title)
        assertEquals("Desc", request.description)
        assertEquals("2024-12-31", request.duedate)
        assertEquals(999, request.order) // copyCardToBoard appends to end (same convention as createCard)
    }

    // ── moveCardToBoard ──────────────────────────────────────────────

    @Test
    fun `moveCardToBoard copies then deletes source card`() = runTest {
        val sourceCard = testCard(id = 5, title = "Card to move")
        val copiedCard = testCard(id = 100, title = "Card to move")
        cardRepository.createCardResult = Result.success(copiedCard)
        cardRepository.deleteCardResult = Result.success(Unit)

        val result = useCase.moveCardToBoard(
            account, card = sourceCard,
            sourceBoardId = 1, sourceStackId = 10,
            targetBoardId = 2, targetStackId = 20
        )

        assertTrue(result.isSuccess)
        assertEquals(1, cardRepository.createCardCalls.size) // Copy happened
        assertEquals(1, cardRepository.deleteCardCalls.size)  // Delete happened
        assertEquals(5, cardRepository.deleteCardCalls[0])     // Deleted the original card
    }

    @Test
    fun `moveCardToBoard when copy fails does not delete source`() = runTest {
        val sourceCard = testCard(id = 5)
        cardRepository.createCardResult = Result.failure(Exception("Copy failed"))

        val result = useCase.moveCardToBoard(
            account, card = sourceCard,
            sourceBoardId = 1, sourceStackId = 10,
            targetBoardId = 2, targetStackId = 20
        )

        assertTrue(result.isFailure)
        assertEquals(0, cardRepository.deleteCardCalls.size) // Should NOT delete on copy failure
    }

    @Test
    fun `moveCardToBoard when delete fails reports failure not silent duplicate`() = runTest {
        // A4: copy succeeded but delete failed → the card is now in BOTH boards.
        // The move must surface the failure instead of reporting success.
        val sourceCard = testCard(id = 5)
        cardRepository.createCardResult = Result.success(testCard(id = 100))
        cardRepository.deleteCardResult = Result.failure(Exception("Delete failed"))

        val result = useCase.moveCardToBoard(
            account, card = sourceCard,
            sourceBoardId = 1, sourceStackId = 10,
            targetBoardId = 2, targetStackId = 20
        )

        assertTrue(result.isFailure)
        assertEquals(1, cardRepository.createCardCalls.size) // Copy happened
        assertEquals(1, cardRepository.deleteCardCalls.size)  // Delete was attempted
    }

    // ── assignUser / unassignUser / assignLabel / removeLabel ────────

    @Test
    fun `assignUser delegates to repository`() = runTest {
        val result = useCase.assignUser(account, 1, 10, 5, "user2")
        assertTrue(result.isSuccess)
    }

    @Test
    fun `unassignUser delegates to repository`() = runTest {
        val result = useCase.unassignUser(account, 1, 10, 5, "user2")
        assertTrue(result.isSuccess)
    }

    @Test
    fun `assignLabel delegates to repository`() = runTest {
        val result = useCase.assignLabel(account, 1, 10, 5, 42)
        assertTrue(result.isSuccess)
    }

    @Test
    fun `removeLabel delegates to repository`() = runTest {
        val result = useCase.removeLabel(account, 1, 10, 5, 42)
        assertTrue(result.isSuccess)
    }
}
