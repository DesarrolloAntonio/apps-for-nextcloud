package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.orNull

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
        assertEquals(UiMessage.CARD_TITLE_EMPTY.text(), result.exceptionOrNull()?.uiText())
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
        assertEquals(UiMessage.CARD_TITLE_TOO_LONG.text(255), result.exceptionOrNull()?.uiText())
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
            account, boardId = 1, stackId = 10, cardId = 5, title = Patch.Set("Updated")
        )

        assertTrue(result.isSuccess)
        assertEquals(1, cardRepository.updateCardCalls.size)
        assertEquals(5, cardRepository.updateCardCalls[0].first)
        assertEquals(Patch.Set("Updated"), cardRepository.updateCardCalls[0].second.title)
    }

    @Test
    fun `updateCard with blank title returns failure`() = runTest {
        val result = useCase.updateCard(
            account, boardId = 1, stackId = 10, cardId = 5, title = Patch.Set("  ")
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0, cardRepository.updateCardCalls.size)
    }

    @Test
    fun `updateCard with title exceeding 255 chars returns failure`() = runTest {
        val result = useCase.updateCard(
            account, boardId = 1, stackId = 10, cardId = 5, title = Patch.Set("A".repeat(256))
        )

        assertTrue(result.isFailure)
        assertEquals(0, cardRepository.updateCardCalls.size)
    }

    @Test
    fun `updateCard with unchanged title skips validation and calls repository`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard())

        val result = useCase.updateCard(
            account, boardId = 1, stackId = 10, cardId = 5,
            description = Patch.Set("Updated desc")
        )

        assertTrue(result.isSuccess)
        assertEquals(1, cardRepository.updateCardCalls.size)
        val request = cardRepository.updateCardCalls[0].second
        assertTrue(request.title is Patch.Unchanged)
        assertEquals("Updated desc", request.description.orNull())
    }

    @Test
    fun `updateCard leaves unpatched fields Unchanged so the repository can preserve them`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard())

        useCase.updateCard(account, boardId = 1, stackId = 10, cardId = 5, title = Patch.Set("Test"))

        // The use case must NOT invent values for fields the caller never touched: the repository merges those
        // from the cached card, and inventing them here would wipe done / duedate / order on unrelated edits.
        val request = cardRepository.updateCardCalls[0].second
        assertTrue(request.description is Patch.Unchanged)
        assertTrue(request.duedate is Patch.Unchanged)
        assertTrue(request.done is Patch.Unchanged)
        assertTrue(request.color is Patch.Unchanged)
        assertTrue(request.order is Patch.Unchanged)
        assertTrue(request.archived is Patch.Unchanged)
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
            account, boardId = 1, stackId = 10, cardId = 5, isDone = false
        )

        assertTrue(result.isSuccess)
        val request = cardRepository.updateCardCalls[0].second
        val done = request.done
        assertTrue(done is Patch.Set<*>)
        assertNotNull((done as Patch.Set<*>).value) // a timestamp string
        // The title must NOT be patched — the repository preserves it.
        assertTrue(request.title is Patch.Unchanged)
    }

    @Test
    fun `toggleCardDone when isDone is true clears done`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard(done = null))

        val result = useCase.toggleCardDone(
            account, boardId = 1, stackId = 10, cardId = 5, isDone = true
        )

        assertTrue(result.isSuccess)
        val done = cardRepository.updateCardCalls[0].second.done
        // Explicitly Set(null) = "clear it", NOT Unchanged (which would preserve it).
        assertTrue(done is Patch.Set<*>)
        assertEquals(null, (done as Patch.Set<*>).value)
    }

    // ── archiveCard / unarchiveCard ──────────────────────────────────

    @Test
    fun `archiveCard sets archived to true and patches nothing else`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard(archived = true))

        val result = useCase.archiveCard(account, boardId = 1, stackId = 10, cardId = 5)

        assertTrue(result.isSuccess)
        val request = cardRepository.updateCardCalls[0].second
        assertEquals(Patch.Set(true), request.archived)
        assertTrue(request.title is Patch.Unchanged)
        assertTrue(request.done is Patch.Unchanged)
    }

    @Test
    fun `unarchiveCard sets archived to false`() = runTest {
        cardRepository.updateCardResult = Result.success(testCard(archived = false))

        val result = useCase.unarchiveCard(account, boardId = 1, stackId = 10, cardId = 5)

        assertTrue(result.isSuccess)
        assertEquals(Patch.Set(false), cardRepository.updateCardCalls[0].second.archived)
    }

    // ── copyCardToBoard ──────────────────────────────────────────────

    @Test
    fun `copyCardToBoard clones the card into the target stack`() = runTest {
        val sourceCard = testCard(id = 5, title = "Original")
        val clonedCard = testCard(id = 100, title = "Original")
        cardRepository.cloneCardResult = Result.success(clonedCard)

        val result = useCase.copyCardToBoard(
            account, card = sourceCard, targetBoardId = 2, targetStackId = 20
        )

        assertTrue(result.isSuccess)
        assertEquals(100, result.getOrNull()?.id)
        val call = cardRepository.cloneCardCalls[0]
        assertEquals(5, call.cardId)
        assertEquals(2, call.targetBoardId)
        assertEquals(20, call.targetStackId)
    }

    // ── moveCardToBoard ──────────────────────────────────────────────

    @Test
    fun `moveCardToBoard reorders the same card into the target stack`() = runTest {
        val sourceCard = testCard(id = 5, title = "Card to move")
        cardRepository.reorderCardResult = Result.success(listOf(testCard(id = 5)))

        val result = useCase.moveCardToBoard(
            account, card = sourceCard, sourceStackId = 10,
            targetBoardId = 2, targetStackId = 20
        )

        assertTrue(result.isSuccess)
        assertEquals(5, result.getOrNull()?.id)             // same card id → lossless move, not a copy
        assertEquals(0, cardRepository.deleteCardCalls.size) // no clone+delete
        assertEquals(1, cardRepository.reorderCardCalls.size)
        val call = cardRepository.reorderCardCalls[0]
        assertEquals(5, call.cardId)
        assertEquals(20, call.newStackId)                    // moved into the target stack
    }

    @Test
    fun `moveCardToBoard propagates a reorder failure`() = runTest {
        cardRepository.reorderCardResult = Result.failure(Exception("Move failed"))

        val result = useCase.moveCardToBoard(
            account, card = testCard(id = 5), sourceStackId = 10,
            targetBoardId = 2, targetStackId = 20
        )

        assertTrue(result.isFailure)
        assertEquals(0, cardRepository.deleteCardCalls.size)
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
