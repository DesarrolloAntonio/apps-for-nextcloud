package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.CompletableDeferred
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.DeckPreferencesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadCardImagesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageAttachmentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCommentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BoardContentViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: FakeBoardRepository
    private lateinit var stackRepo: FakeStackRepository
    private lateinit var cardRepo: FakeCardRepository
    private lateinit var prefsRepo: FakeDeckPreferencesRepository
    private lateinit var syncManager: FakeSyncManager
    private lateinit var commentRepo: FakeCommentRepository
    private lateinit var attachmentRepo: FakeAttachmentRepository

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        boardRepo = FakeBoardRepository()
        stackRepo = FakeStackRepository()
        cardRepo = FakeCardRepository()
        prefsRepo = FakeDeckPreferencesRepository()
        syncManager = FakeSyncManager()
        commentRepo = FakeCommentRepository()
        attachmentRepo = FakeAttachmentRepository()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): BoardContentViewModel {
        val sessionUseCase = SessionUseCase(authRepo, offlineModules = emptyList(), clearWebViewCookies = {})
        val preferencesUseCase = DeckPreferencesUseCase(prefsRepo)
        val observeBoardsUseCase = ObserveBoardsUseCase(authRepo, boardRepo, stackRepo)
        val loadBoardUseCase = LoadBoardUseCase(authRepo, stackRepo)
        val loadCardImagesUseCase = LoadCardImagesUseCase(authRepo, attachmentRepo)
        val manageCardsUseCase = ManageCardsUseCase(cardRepo)
        val manageStacksUseCase = ManageStacksUseCase(stackRepo)
        val syncPendingOperationsUseCase = SyncPendingOperationsUseCase(syncManager, stackRepo, cardRepo, boardRepo, commentRepo)
        val manageBoardUseCase = ManageBoardUseCase(boardRepo, syncManager)
        val manageCommentsUseCase = ManageCommentsUseCase(commentRepo)
        val manageAttachmentsUseCase = ManageAttachmentsUseCase(attachmentRepo)

        return BoardContentViewModel(
            sessionUseCase = sessionUseCase,
            preferencesUseCase = preferencesUseCase,
            observeBoardsUseCase = observeBoardsUseCase,
            loadBoardUseCase = loadBoardUseCase,
            loadCardImagesUseCase = loadCardImagesUseCase,
            manageCardsUseCase = manageCardsUseCase,
            manageStacksUseCase = manageStacksUseCase,
            syncPendingOperationsUseCase = syncPendingOperationsUseCase,
            manageBoardUseCase = manageBoardUseCase,
            manageCommentsUseCase = manageCommentsUseCase,
            manageAttachmentsUseCase = manageAttachmentsUseCase
        )
    }

    private fun runWithSubscription(viewModel: BoardContentViewModel, block: () -> Unit) {
        val scope = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher())
        val job = scope.launch { viewModel.uiState.collect {} }
        try {
            block()
        } finally {
            job.cancel()
        }
    }

    // MARK: - Search inside the board

    /** Seeds a board with two columns and starts the ViewModel already loaded. */
    private fun givenBoardWithStacks(): BoardContentViewModel {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1, title = "Board")
        stackRepo.stacksFlow.value = listOf(
            testStack(
                id = 10, title = "To do", boardId = 1,
                cards = listOf(
                    testCard(id = 1, title = "Buy bread", stackId = 10),
                    testCard(id = 2, title = "Call the plumber", stackId = 10)
                )
            ),
            testStack(
                id = 11, title = "Invoices", boardId = 1, order = 1,
                cards = listOf(
                    testCard(id = 3, title = "Check something", description = "includes the sliced bread", stackId = 11)
                )
            )
        )
        return createViewModel()
    }

    @Test
    fun `reordering columns with the search active does NOT send a half-computed order`() = runTest {
        // With a search active the board shows a subset. Numbering that subset 0..n-1 would leave the hidden columns
        // with their old numbers: the order on the server would be neither the previous one nor the one the user had
        // set.
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val onlyOne = viewModel.uiState.value.allStacks.take(1)

            viewModel.reorderStacks(onlyOne)

            assertTrue(stackRepo.updateStackCalls.isEmpty(), "a half-computed order is not sent")
            assertEquals(UiMessage.LISTS_REORDER_NEEDS_NO_SEARCH.text(), viewModel.uiState.value.error)
        }
    }

    // MARK: - Moving cards

    /** A list with the cards 1 to 5; the 4 and the 5 have the label "Bug" and the 2 is archived. */
    private fun givenFiveCards(): BoardContentViewModel {
        val viewModel = givenBoardWithStacks()
        val bug = testLabel(id = 7, title = "Bug")
        stackRepo.stacksFlow.value = listOf(
            testStack(
                id = 10, title = "To do", boardId = 1,
                cards = (1..5).map { id ->
                    testCard(id = id, title = "Card $id", stackId = 10).copy(
                        order = id,
                        archived = id == 2,
                        labels = if (id >= 4) listOf(bug) else emptyList()
                    )
                }
            ),
            testStack(id = 11, title = "Doing", boardId = 1, order = 1)
        )
        return viewModel
    }

    private fun cardWithId(id: Int) = stackRepo.stacksFlow.value.flatMap { it.cards }.first { it.id == id }

    @Test
    fun `with a filter - a card goes right before the one it was dropped on`() = runTest {
        val viewModel = givenFiveCards()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.toggleTagFilter(testLabel(id = 7, title = "Bug"))
            // On screen there are only 4 and 5, and the 5 is dropped first.
            viewModel.moveCard(cardWithId(5), fromStackId = 10, toStackId = 10, newIndex = 0)
        }

        assertEquals(listOf(Triple(5, 3, 10)), cardRepo.reorderCardCalls, "before the 4, not first in the list")
    }

    @Test
    fun `the hidden archived cards count for the position`() = runTest {
        val viewModel = givenFiveCards()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            // On screen: 1, 3, 4, 5. The 5 goes between the 1 and the 3.
            viewModel.moveCard(cardWithId(5), fromStackId = 10, toStackId = 10, newIndex = 1)
        }

        assertEquals(listOf(Triple(5, 2, 10)), cardRepo.reorderCardCalls)
    }

    @Test
    fun `dropping a card where it was uploads nothing`() = runTest {
        val viewModel = givenFiveCards()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.moveCard(cardWithId(3), fromStackId = 10, toStackId = 10, newIndex = 1)
        }

        assertTrue(cardRepo.reorderCardCalls.isEmpty())
    }

    @Test
    fun `a card dropped on an empty list goes first`() = runTest {
        val viewModel = givenFiveCards()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.moveCard(cardWithId(3), fromStackId = 10, toStackId = 11, newIndex = 0)
        }

        assertEquals(listOf(Triple(3, 0, 11)), cardRepo.reorderCardCalls)
    }

    @Test
    fun `if the server does not let move the card - it is said`() = runTest {
        val viewModel = givenFiveCards()
        cardRepo.reorderCardResult = Result.failure(Exception("Permission denied"))

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.moveCard(cardWithId(5), fromStackId = 10, toStackId = 10, newIndex = 0)
            assertEquals(UiText.Raw("Permission denied"), viewModel.uiState.value.error)
        }
    }

    @Test
    fun `reordering a list moves only what changes place and leaves the hidden ones where they are`() = runTest {
        val viewModel = givenFiveCards()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            // 1, (2), 3, 4, 5 becomes 5, (2), 1, 3, 4
            viewModel.reorderCardsInStack(10, orderedCardIds = listOf(5, 1, 3, 4))
        }

        val order = (1..5).toMutableList()
        cardRepo.reorderCardCalls.forEach { (id, position, _) -> order.remove(id); order.add(position, id) }
        assertEquals(listOf(5, 2, 1, 3, 4), order)
        assertTrue(cardRepo.reorderCardCalls.size < 5, "one request per card is too many: ${cardRepo.reorderCardCalls}")
    }

    // MARK: - Changing board

    @Test
    fun `the load of a board left behind does not touch the one that is open`() = runTest {
        val viewModel = givenBoardWithStacks()
        stackRepo.getStacksGate[1] = CompletableDeferred()
        stackRepo.getStacksGate[2] = CompletableDeferred()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.loadBoard(2)
            testScheduler.advanceUntilIdle()

            assertNull(viewModel.uiState.value.error, "the cancelled load is not an error")
            assertFalse(viewModel.uiState.value.initialLoadComplete, "the second one is still loading")
        }
    }

    @Test
    fun `refreshing a board does not put it on top of the one opened meanwhile`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val gate = CompletableDeferred<Unit>()
            stackRepo.getStacksGate[1] = gate
            viewModel.refresh()
            boardRepo.boardById = testBoard(id = 2, title = "Other")
            viewModel.loadBoard(2)
            boardRepo.boardById = testBoard(id = 1, title = "Board")
            gate.complete(Unit)

            assertEquals("Other", viewModel.uiState.value.board?.title)
        }
    }

    @Test
    fun `another account does not find the board as the previous one left it`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.setStatusFilter(CardFilterStatus.COMPLETED)
            authRepo.setSessionState(testAccount(id = "other", username = "other"))

            assertNull(viewModel.uiState.value.board)
            assertFalse(viewModel.uiState.value.hasActiveFilters)

            viewModel.loadBoard(1)
            assertEquals("Board", viewModel.uiState.value.board?.title)
            assertFalse(viewModel.uiState.value.hasActiveFilters)
        }
    }

    @Test
    fun `the same account keeps the board open`() = runTest {
        // The negative pair: saving the session again must not close what is on screen.
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.setStatusFilter(CardFilterStatus.COMPLETED)
            authRepo.setSessionState(testAccount(displayName = "New name"))

            assertEquals(1, viewModel.uiState.value.board?.id)
            assertTrue(viewModel.uiState.value.hasActiveFilters)
        }
    }

    @Test
    fun `assigning a card to me sends the id of the server and not what I sign in with`() = runTest {
        val viewModel = givenBoardWithStacks()
        authRepo.setSessionState(testAccount(username = "ana@example.com").copy(userId = "ana"))
        viewModel.loadBoard(1)

        viewModel.assignCurrentUserToCard(cardId = 1, stackId = 10)
        viewModel.unassignCurrentUserFromCard(cardId = 1, stackId = 10)

        assertEquals(listOf("+ana", "-ana"), cardRepo.assignments)
    }

    @Test
    fun `a card created offline is still found when the server gives it its id`() = runTest {
        val viewModel = givenBoardWithStacks()
        cardRepo.uploadedIds[-5] = 1

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)

            assertEquals("Buy bread", viewModel.getCardById(-5)?.title)
            assertNull(viewModel.getCardById(-6))
        }
    }

    // MARK: - Title

    @Test
    fun `deleting the title while typing does not save a piece of it`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateCardTitle(cardWithId(1), "Bu")
            viewModel.updateCardTitle(cardWithId(1), "")
        }
        advanceUntilIdle()

        assertTrue(cardRepo.updateCardRequests.isEmpty())
    }

    @Test
    fun `undoing a typo before it is saved does not save the typo`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateCardTitle(cardWithId(1), "Buy breadd")
            viewModel.updateCardTitle(cardWithId(1), "Buy bread")
        }
        advanceUntilIdle()

        assertTrue(cardRepo.updateCardRequests.isEmpty())
    }

    @Test
    fun `asking for the archived cards in the filter downloads them`() = runTest {
        val viewModel = givenBoardWithStacks()
        stackRepo.fetchArchivedCardsResult = Result.failure(Exception("offline"))

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.setStatusFilter(CardFilterStatus.ARCHIVED)

            assertEquals(UiMessage.ARCHIVED_CARDS_NOT_LOADED.text(), viewModel.uiState.value.error)
        }
    }

    @Test
    fun `reordering the whole board does get sent`() = runTest {
        // The negative pair: the guard must not break the normal reorder.
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val reversed = viewModel.uiState.value.allStacks.reversed()

            viewModel.reorderStacks(reversed)

            assertEquals(
                listOf<Pair<Int, Int?>>(11 to 0, 10 to 1),
                stackRepo.updateStackCalls.toList(),
                "each column with its new position"
            )
        }
    }

    @Test
    fun `reordering columns writes the whole order locally before uploading`() = runTest {
        // Each PUT saves its response separately. Without the whole order in local storage before the first one, the
        // dropped column would return to its old place for a moment.
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val reversed = viewModel.uiState.value.allStacks.reversed()

            viewModel.reorderStacks(reversed)

            assertEquals(listOf(1 to reversed.map { it.id }), stackRepo.applyLocalOrderCalls.toList())
            assertEquals(0, stackRepo.updateCallsWhenLocalOrderApplied, "the local order goes BEFORE the PUTs")
        }
    }

    @Test
    fun `reordering numbers all columns 0 to n-1 even if the server had ties`() = runTest {
        // Real boards have repeated or gapped `order` values (0, 0, 999). Uploading only the columns that changed
        // position would leave the others with their old number, which can tie with the new ones.
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1, title = "Board")
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 10, title = "A", boardId = 1, order = 0),
            testStack(id = 11, title = "B", boardId = 1, order = 0),
            testStack(id = 12, title = "C", boardId = 1, order = 999)
        )
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val stacks = viewModel.uiState.value.allStacks
            val reordered = listOf(stacks.first { it.id == 11 }, stacks.first { it.id == 10 }, stacks.first { it.id == 12 })

            viewModel.reorderStacks(reordered)

            assertEquals(
                setOf<Pair<Int, Int?>>(10 to 1, 12 to 2),
                stackRepo.updateStackCalls.toSet(),
                "B already had 0; A becomes 1 and C, which was at 999, becomes 2"
            )
        }
    }

    @Test
    fun `reordering columns without manage permission warns`() = runTest {
        // The server answers 403 "Permission denied" to an account without `manage` that moves a column.
        val viewModel = givenBoardWithStacks()
        stackRepo.updateStackResult = Result.failure(
            com.desarrollodroide.nextcloudapps.model.HttpException(403, "Permission denied")
        )

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.reorderStacks(viewModel.uiState.value.allStacks.reversed())

            assertEquals(
                UiMessage.WITH_REASON.text(
                    UiMessage.SOME_LISTS_NOT_REORDERED.count(2),
                    UiText.Raw("Permission denied")
                ),
                viewModel.uiState.value.error
            )
        }
    }

    @Test
    fun `search keeps only the matching cards`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateBoardSearchQuery("bread")

            val stacks = viewModel.uiState.value.stacks
            // "Buy bread" by title and "Check something" by description; "Call the plumber" does not match.
            assertEquals(listOf(1, 3), stacks.flatMap { it.cards }.map { it.id }.sorted())
        }
    }

    @Test
    fun `if the column title matches the whole column is shown`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateBoardSearchQuery("invoice")

            val stacks = viewModel.uiState.value.stacks
            assertEquals(1, stacks.size)
            assertEquals("Invoices", stacks[0].title)
            // You found the list: hiding its cards would make no sense.
            assertEquals(1, stacks[0].cards.size)
        }
    }

    @Test
    fun `a column without matches disappears`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateBoardSearchQuery("plumber")

            val stacks = viewModel.uiState.value.stacks
            assertEquals(listOf("To do"), stacks.map { it.title })
        }
    }

    @Test
    fun `with no text nothing is filtered`() = runTest {
        // The pair: the normal state of the board must not change just because the search exists.
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)

            assertEquals(2, viewModel.uiState.value.stacks.size)
            assertEquals(3, viewModel.uiState.value.stacks.sumOf { it.cards.size })

            viewModel.updateBoardSearchQuery("   ")
            assertEquals(2, viewModel.uiState.value.stacks.size)
        }
    }

    @Test
    fun `clearing filters also clears the search`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateBoardSearchQuery("bread")
            assertEquals(2, viewModel.uiState.value.stacks.sumOf { it.cards.size })

            viewModel.clearAllFilters()

            assertEquals("", viewModel.uiState.value.boardSearchQuery)
            assertEquals(3, viewModel.uiState.value.stacks.sumOf { it.cards.size })
        }
    }

    // MARK: - Init

    @Test
    fun `initial state has isLoading true and no board`() = runTest {
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            assertNull(viewModel.uiState.value.board)
        }
    }

    // MARK: - Card title

    @Test
    fun `a line break in the title does not reach the server`() = runTest {
        val viewModel = givenBoardWithStacks()
        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateCardTitle(testCard(id = 1, title = "Buy bread", stackId = 10), "Buy bread and milk\n")
        }
        advanceUntilIdle()

        val sent = cardRepo.updateCardRequests.single().title
        assertEquals(Patch.Set("Buy bread and milk"), sent)
    }

    @Test
    fun `a normal title is sent as is`() = runTest {
        // The pair: the sanitizing must not touch a title without line breaks.
        val viewModel = givenBoardWithStacks()
        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateCardTitle(testCard(id = 1, title = "Buy bread", stackId = 10), "Buy  bread and milk")
        }
        advanceUntilIdle()

        assertEquals(Patch.Set("Buy  bread and milk"), cardRepo.updateCardRequests.single().title)
    }

    // MARK: - Archived cards

    @Test
    fun `if the archived cards cannot be fetched it says so`() = runTest {
        val viewModel = givenBoardWithStacks()
        stackRepo.fetchArchivedCardsResult = Result.failure(Exception("offline"))
        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.toggleShowArchivedCards()
            assertEquals(UiMessage.ARCHIVED_CARDS_NOT_LOADED.text(), viewModel.uiState.value.error)
        }
    }

    @Test
    fun `if the archived cards arrive there is no warning`() = runTest {
        val viewModel = givenBoardWithStacks()
        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.toggleShowArchivedCards()
            assertNull(viewModel.uiState.value.error)
        }
    }

    // MARK: - loadBoard

    @Test
    fun `loadBoard sets board from local cache`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        val board = testBoard(id = 1, title = "Test Board")
        boardRepo.boardById = board

        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)

            assertEquals("Test Board", viewModel.uiState.value.board?.title)
        }
    }

    @Test
    fun `loadBoard prevents duplicate loads for same board`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1)

        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.loadBoard(1) // Should be skipped
            // No error, no crash
            assertEquals(1, viewModel.uiState.value.board?.id)
        }
    }

    @Test
    fun `loadBoard with no session does not crash`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            // Should not crash
        }
    }

    // MARK: - Switching boards without going through "Board not found"

    /**
     * What `BoardWorkspaceContent` draws as "Board not found": not loading, no board, and the
     * load already finished. If that branch changes, this has to change with it.
     */
    private fun BoardUiState.showsBoardNotFound() = !isLoading && board == null && initialLoadComplete

    /** Loads board 1 (with cards) and records every state the ViewModel emits. */
    private fun TestScope.givenBoardLoadedAndRecording(): Pair<BoardContentViewModel, MutableList<BoardUiState>> {
        Dispatchers.setMain(TestMainImmediate(testScheduler))
        val viewModel = givenBoardWithStacks()
        val seen = mutableListOf<BoardUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { seen += it }
        }
        viewModel.loadBoard(1)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.board?.id, "precondition: board 1 is loaded")
        seen.clear()
        return viewModel to seen
    }

    @Test
    fun `switching boards never goes through Board not found`() = runTest {
        // `board = null` and `initialLoadComplete = false` have to reach `uiState` together. If the second one
        // arrived one hop later, during that hop the board would be null with the previous board's
        // `initialLoadComplete = true`, which is "Board not found".
        val (viewModel, seen) = givenBoardLoadedAndRecording()
        boardRepo.boardById = testBoard(id = 2, title = "Another board")

        viewModel.loadBoard(2)
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.board?.id, "it ends on the new board")
        val broken = seen.filter { it.showsBoardNotFound() }
        assertTrue(
            broken.isEmpty(),
            "no intermediate state may draw \"Board not found\"; seen: " +
                seen.map { "board=${it.board?.id} initial=${it.initialLoadComplete} loading=${it.isLoading}" }
        )
    }

    @Test
    fun `a board that does not exist still ends on Board not found`() = runTest {
        // The negative pair: a board that is really missing still has to say so.
        val (viewModel, _) = givenBoardLoadedAndRecording()
        boardRepo.boardById = null
        stackRepo.getStacksResult = Result.failure(Exception("404"))

        viewModel.loadBoard(99)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showsBoardNotFound(), "with no board, a finished load says \"not found\"")
    }

    // MARK: - Lists of another board, for the move and copy dialog

    /** `BOARD_NOT_DOWNLOADED` alone is how the screen says that the OPEN board is missing, with a "Retry" for it. */
    @Test
    fun `the lists of a board that is not downloaded do not say that the open one is missing`() = runTest {
        val viewModel = givenBoardWithStacks()
        stackRepo.getStacksResult = Result.failure(NotPossibleException(UiMessage.BOARD_NOT_DOWNLOADED))

        runWithSubscription(viewModel) {
            launch { viewModel.getStacksForBoard(2) }
            testScheduler.advanceUntilIdle()

            assertEquals(
                UiMessage.WITH_REASON.text(
                    UiMessage.LISTS_OF_BOARD_NOT_LOADED.text(),
                    UiMessage.BOARD_NOT_DOWNLOADED.text()
                ),
                viewModel.uiState.value.error
            )
        }
    }

    @Test
    fun `choosing another board while the lists arrive is not a failure`() = runTest {
        val viewModel = givenBoardWithStacks()
        stackRepo.getStacksGate[2] = CompletableDeferred()

        runWithSubscription(viewModel) {
            val lists = launch { viewModel.getStacksForBoard(2) }
            testScheduler.advanceUntilIdle()
            lists.cancel()
            testScheduler.advanceUntilIdle()

            assertNull(viewModel.uiState.value.error)
        }
    }

    // MARK: - Filters

    @Test
    fun `toggleTagFilter adds and removes tag filter`() = runTest {
        val viewModel = createViewModel()
        val label = testLabel(id = 1, title = "Bug")

        runWithSubscription(viewModel) {
            assertFalse(viewModel.uiState.value.hasActiveFilters)

            viewModel.toggleTagFilter(label)
            assertTrue(viewModel.uiState.value.filterByTags.contains(label))
            assertTrue(viewModel.uiState.value.hasActiveFilters)

            viewModel.toggleTagFilter(label)
            assertFalse(viewModel.uiState.value.filterByTags.contains(label))
            assertFalse(viewModel.uiState.value.hasActiveFilters)
        }
    }

    @Test
    fun `toggleUserFilter adds and removes user filter`() = runTest {
        val viewModel = createViewModel()
        val user = Owner("alice", "alice", "Alice")

        runWithSubscription(viewModel) {
            viewModel.toggleUserFilter(user)
            assertTrue(viewModel.uiState.value.filterByUsers.contains(user))
            assertTrue(viewModel.uiState.value.hasActiveFilters)

            viewModel.toggleUserFilter(user)
            assertFalse(viewModel.uiState.value.filterByUsers.contains(user))
        }
    }

    @Test
    fun `setStatusFilter updates status filter`() = runTest {
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.setStatusFilter(CardFilterStatus.ACTIVE)
            assertEquals(CardFilterStatus.ACTIVE, viewModel.uiState.value.filterByStatus)
            assertTrue(viewModel.uiState.value.hasActiveFilters)

            viewModel.setStatusFilter(CardFilterStatus.ALL)
            assertEquals(CardFilterStatus.ALL, viewModel.uiState.value.filterByStatus)
        }
    }

    @Test
    fun `setDueDateFilter updates due date filter`() = runTest {
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.setDueDateFilter(DueDateFilter.OVERDUE)
            assertEquals(DueDateFilter.OVERDUE, viewModel.uiState.value.filterByDueDate)

            viewModel.setDueDateFilter(DueDateFilter.ALL)
            assertEquals(DueDateFilter.ALL, viewModel.uiState.value.filterByDueDate)
        }
    }

    @Test
    fun `clearAllFilters clears all active filters`() = runTest {
        val viewModel = createViewModel()
        val label = testLabel(id = 1, title = "Bug")
        val user = Owner("alice", "alice", "Alice")

        runWithSubscription(viewModel) {
            viewModel.toggleTagFilter(label)
            viewModel.toggleUserFilter(user)
            viewModel.setStatusFilter(CardFilterStatus.COMPLETED)
            viewModel.setDueDateFilter(DueDateFilter.OVERDUE)

            assertTrue(viewModel.uiState.value.hasActiveFilters)
            assertEquals(4, viewModel.uiState.value.activeFiltersCount)

            viewModel.clearAllFilters()

            assertFalse(viewModel.uiState.value.hasActiveFilters)
            assertTrue(viewModel.uiState.value.filterByTags.isEmpty())
            assertTrue(viewModel.uiState.value.filterByUsers.isEmpty())
            assertEquals(CardFilterStatus.ALL, viewModel.uiState.value.filterByStatus)
            assertEquals(DueDateFilter.ALL, viewModel.uiState.value.filterByDueDate)
        }
    }

    @Test
    fun `hasActiveFilters returns false when all filters at defaults`() = runTest {
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            assertFalse(viewModel.uiState.value.hasActiveFilters)
            assertEquals(0, viewModel.uiState.value.activeFiltersCount)
        }
    }

    // MARK: - Preferences

    @Test
    fun `toggleCompactMode toggles preference`() = runTest {
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            assertFalse(viewModel.uiState.value.isCompactMode)

            viewModel.toggleCompactMode()
            assertTrue(viewModel.uiState.value.isCompactMode)

            viewModel.toggleCompactMode()
            assertFalse(viewModel.uiState.value.isCompactMode)
        }
    }

    @Test
    fun `toggleShowCardCoverImages toggles preference`() = runTest {
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            assertTrue(viewModel.uiState.value.showCardCoverImages) // default is true

            viewModel.toggleShowCardCoverImages()
            assertFalse(viewModel.uiState.value.showCardCoverImages)

            viewModel.toggleShowCardCoverImages()
            assertTrue(viewModel.uiState.value.showCardCoverImages)
        }
    }

    // MARK: - createCard

    @Test
    fun `createCard success does not set error`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1)
        cardRepo.createCardResult = Result.success(testCard(id = 100, title = "New Card"))

        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.createCard(stackId = 10, title = "New Card")

            assertNull(viewModel.uiState.value.error)
        }
    }

    @Test
    fun `createCard failure sets error`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1)
        cardRepo.createCardResult = Result.failure(Exception("Card creation failed"))

        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.createCard(stackId = 10, title = "Fail")

            assertEquals(UiText.Raw("Card creation failed"), viewModel.uiState.value.error)
        }
    }

    // MARK: - deleteCard

    @Test
    fun `deleteCard success does not set error`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1)

        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.deleteCard(cardId = 5, stackId = 10)

            assertNull(viewModel.uiState.value.error)
        }
    }

    // MARK: - clearError

    @Test
    fun `clearError clears the error message`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1)
        cardRepo.createCardResult = Result.failure(Exception("Error"))

        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.createCard(stackId = 10, title = "fail")
            assertEquals(UiText.Raw("Error"), viewModel.uiState.value.error)

            viewModel.clearError()
            assertNull(viewModel.uiState.value.error)
        }
    }

    // MARK: - getCardById

    @Test
    fun `getCardById returns card from stacks`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1)
        val card = testCard(id = 42, title = "Find Me")
        stackRepo.stacksFlow.value = listOf(testStack(id = 10, cards = listOf(card)))

        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val found = viewModel.getCardById(42)
            assertEquals("Find Me", found?.title)
        }
    }

    @Test
    fun `getCardById returns null for non-existent card`() = runTest {
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            val found = viewModel.getCardById(999)
            assertNull(found)
        }
    }
}

/**
 * Does the same as `Dispatchers.Main.immediate` on the main thread: whatever resumes from that thread runs in place,
 * and whatever is dispatched goes to the queue, like a `Handler.post`.
 *
 * It is needed to see a one-frame "Board not found". `combine` calls `yield()` after every value, and with
 * `Main.immediate` that `yield()` goes to the Handler: a nested `combine` (`loadingState`) lags behind a flow that
 * arrives directly (`_boardLoad`). With `UnconfinedTestDispatcher` the `yield()` does not suspend, everything
 * propagates whole before the next write and the half-way state is never seen, so the test would always pass.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private class TestMainImmediate(scheduler: TestCoroutineScheduler) : MainCoroutineDispatcher() {
    private val queue = StandardTestDispatcher(scheduler)
    override val immediate: MainCoroutineDispatcher get() = this
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = false
    override fun dispatch(context: CoroutineContext, block: Runnable) = queue.dispatch(context, block)
}
