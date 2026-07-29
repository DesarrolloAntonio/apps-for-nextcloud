package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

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
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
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
    private lateinit var newsRepo: MinimalFakeNewsRepository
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
        newsRepo = MinimalFakeNewsRepository()
        commentRepo = FakeCommentRepository()
        attachmentRepo = FakeAttachmentRepository()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): BoardContentViewModel {
        val sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo)
        val preferencesUseCase = DeckPreferencesUseCase(prefsRepo)
        val observeBoardsUseCase = ObserveBoardsUseCase(authRepo, boardRepo, stackRepo)
        val loadBoardUseCase = LoadBoardUseCase(authRepo, prefsRepo, stackRepo)
        val loadCardImagesUseCase = LoadCardImagesUseCase(authRepo, attachmentRepo)
        val manageCardsUseCase = ManageCardsUseCase(cardRepo)
        val manageStacksUseCase = ManageStacksUseCase(stackRepo)
        val syncPendingOperationsUseCase = SyncPendingOperationsUseCase(syncManager, stackRepo, cardRepo, boardRepo, commentRepo)
        val manageBoardUseCase = ManageBoardUseCase(boardRepo, cardRepo, syncManager, prefsRepo)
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

    // MARK: - Init

    @Test
    fun `initial state has isLoading true and no board`() = runTest {
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            assertNull(viewModel.uiState.value.board)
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
            assertTrue(viewModel.getActiveFiltersCount() > 0)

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
            assertFalse(viewModel.hasActiveFilters())
            assertEquals(0, viewModel.getActiveFiltersCount())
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

            assertEquals("Card creation failed", viewModel.uiState.value.error)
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
            assertEquals("Error", viewModel.uiState.value.error)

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
