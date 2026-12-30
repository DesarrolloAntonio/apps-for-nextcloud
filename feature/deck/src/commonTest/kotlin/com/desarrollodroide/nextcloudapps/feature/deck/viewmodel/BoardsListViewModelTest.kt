package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.SearchUsersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.CreateBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardOptions
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class BoardsListViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: FakeBoardRepository
    private lateinit var stackRepo: FakeStackRepository
    private lateinit var cardRepo: FakeCardRepository
    private lateinit var prefsRepo: FakeDeckPreferencesRepository
    private lateinit var userRepo: FakeUserRepository
    private lateinit var syncManager: FakeSyncManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        boardRepo = FakeBoardRepository()
        stackRepo = FakeStackRepository()
        cardRepo = FakeCardRepository()
        prefsRepo = FakeDeckPreferencesRepository()
        userRepo = FakeUserRepository()
        syncManager = FakeSyncManager()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): BoardsListViewModel {
        val createBoardUseCase = CreateBoardUseCase(boardRepo)
        val manageBoardUseCase = ManageBoardUseCase(boardRepo, syncManager)
        val manageStacksUseCase = ManageStacksUseCase(stackRepo)
        val manageCardsUseCase = ManageCardsUseCase(cardRepo)
        val syncPendingOperationsUseCase = SyncPendingOperationsUseCase(syncManager, stackRepo, cardRepo, boardRepo, FakeCommentRepository())
        val searchUsersUseCase = SearchUsersUseCase(userRepo)

        return BoardsListViewModel(
            authRepository = authRepo,
            createBoardUseCase = createBoardUseCase,
            manageBoardUseCase = manageBoardUseCase,
            manageStacksUseCase = manageStacksUseCase,
            manageCardsUseCase = manageCardsUseCase,
            syncPendingOperationsUseCase = syncPendingOperationsUseCase,
            preferencesRepository = prefsRepo,
            searchUsersUseCase = searchUsersUseCase
        )
    }

    /**
     * Helper to collect uiState (WhileSubscribed requires active subscriber)
     */
    private fun runWithSubscription(viewModel: BoardsListViewModel, block: () -> Unit) {
        val scope = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher())
        val job = scope.launch { viewModel.uiState.collect {} }
        try {
            block()
        } finally {
            job.cancel()
        }
    }

    // MARK: - Init and session

    @Test
    fun `init with no session shows empty boards`() = runTest {
        authRepo.setSessionState(null)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            assertTrue(viewModel.uiState.value.boards.isEmpty())
        }
    }

    @Test
    fun `init with session triggers board loading`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1, title = "My Board"))

        authRepo.setSessionState(account)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            assertEquals(1, viewModel.uiState.value.boards.size)
            assertEquals("My Board", viewModel.uiState.value.boards.first().title)
        }
    }

    @Test
    fun `session change clears state and reloads`() = runTest {
        val account1 = testAccount(id = "account-1")
        authRepo.currentSession = account1
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1, title = "Board A"))
        authRepo.setSessionState(account1)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            assertEquals(1, viewModel.uiState.value.boards.size)

            // Switch session
            val account2 = testAccount(id = "account-2")
            authRepo.currentSession = account2
            boardRepo.boardsFlow.value = listOf(testBoard(id = 2, title = "Board B"))
            authRepo.setSessionState(account2)

            assertEquals("Board B", viewModel.uiState.value.boards.first().title)
        }
    }

    // MARK: - loadBoards

    @Test
    fun `loadBoards with no account sets error`() = runTest {
        authRepo.currentSession = null
        authRepo.setSessionState(null)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoards()
            assertEquals(UiMessage.NOT_SIGNED_IN.text(), viewModel.uiState.value.error)
        }
    }

    @Test
    fun `loadBoards sync failure sets error but still observes`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        boardRepo.fetchBoardsResult = Result.failure(Exception("Network error"))
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1, title = "Cached"))
        authRepo.setSessionState(account)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            // Boards should still show from cache
            assertEquals(1, viewModel.uiState.value.boards.size)
        }
    }

    // MARK: - createNewBoard

    @Test
    fun `createNewBoard success does not set error`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.createBoardResult = Result.success(testBoard(title = "New Board"))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.createNewBoard("New Board", "FF0000")

            assertNull(viewModel.uiState.value.error)
            assertEquals(1, boardRepo.createBoardCalls.size)
            assertEquals("New Board", boardRepo.createBoardCalls[0].first)
        }
    }

    @Test
    fun `createNewBoard failure sets error`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.createBoardResult = Result.failure(Exception("Creation failed"))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.createNewBoard("Test", "FF0000")

            assertNotNull(viewModel.uiState.value.error)
        }
    }

    @Test
    fun `createNewBoard with no session sets error`() = runTest {
        authRepo.currentSession = null
        authRepo.setSessionState(null)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.createNewBoard("Test", "FF0000")

            assertEquals(UiMessage.NOT_SIGNED_IN.text(), viewModel.uiState.value.error)
        }
    }

    // MARK: - deleteBoard

    @Test
    fun `deleteBoard success does not set error`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardsFlow.value = listOf(testBoard(id = 5))
        boardRepo.deleteBoardResult = Result.success(Unit)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.deleteBoard(5)

            assertNull(viewModel.uiState.value.error)
            assertEquals(5, boardRepo.deleteBoardCalls.first())
        }
    }

    @Test
    fun `deleteBoard failure sets error`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.deleteBoardResult = Result.failure(Exception("Delete failed"))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.deleteBoard(5)

            assertNotNull(viewModel.uiState.value.error)
        }
    }

    // MARK: - Clone

    @Test
    fun `cloning without reaching the server says so`() = runTest {
        // It is not queued: the raw error of the HTTP client is one that iOS does not show.
        authRepo.setSessionState(testAccount())
        boardRepo.cloneBoardResult = Result.failure(Exception("Error Domain=NSURLErrorDomain Code=-1009"))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.cloneBoard(1, CloneBoardOptions())

            assertEquals(UiMessage.CLONE_NEEDS_SERVER.text(), viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.isLoading)
        }
    }

    @Test
    fun `if the server refuses to clone its reason is shown`() = runTest {
        authRepo.setSessionState(testAccount())
        boardRepo.cloneBoardResult = Result.failure(HttpException(403, "Permission denied"))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.cloneBoard(1, CloneBoardOptions())

            assertEquals(UiText.Raw("Permission denied"), viewModel.uiState.value.error)
        }
    }

    // MARK: - updateSearchQuery

    @Test
    fun `updateSearchQuery updates state`() = runTest {
        authRepo.setSessionState(null)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.updateSearchQuery("project")

            assertEquals("project", viewModel.uiState.value.searchQuery)
        }
    }

    // MARK: - toggleShowArchived

    @Test
    fun `toggleShowArchived toggles state`() = runTest {
        authRepo.setSessionState(null)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            assertFalse(viewModel.uiState.value.showArchived)
            viewModel.toggleShowArchived()
            assertTrue(viewModel.uiState.value.showArchived)
            viewModel.toggleShowArchived()
            assertFalse(viewModel.uiState.value.showArchived)
        }
    }

    // MARK: - searchUsers

    @Test
    fun `searchUsers success updates searched users`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        userRepo.searchResult = Result.success(listOf(
            User(id = "user1", username = "user1", displayName = "User One")
        ))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.searchUsers("user")

            assertEquals(1, viewModel.uiState.value.searchedUsers.size)
            assertEquals("User One", viewModel.uiState.value.searchedUsers.first().displayName)
        }
    }

    @Test
    fun `clearUserSearch clears searched users`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        userRepo.searchResult = Result.success(listOf(
            User(id = "u1", username = "u1", displayName = "U1")
        ))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.searchUsers("us")
            assertEquals(1, viewModel.uiState.value.searchedUsers.size)

            viewModel.clearUserSearch()
            assertTrue(viewModel.uiState.value.searchedUsers.isEmpty())
        }
    }

    // MARK: - clearError

    @Test
    fun `clearError clears error message`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.createBoardResult = Result.failure(Exception("Error"))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.createNewBoard("test", "000")
            assertNotNull(viewModel.uiState.value.error)

            viewModel.clearError()
            assertNull(viewModel.uiState.value.error)
        }
    }

    // MARK: - clearSelectedBoard

    @Test
    fun `clearSelectedBoard clears selection`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        val board = testBoard(id = 1, title = "Selected")
        boardRepo.boardById = board
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.initializeSelectedBoard(board)
            assertNotNull(viewModel.uiState.value.selectedBoard)

            viewModel.clearSelectedBoard()
            assertNull(viewModel.uiState.value.selectedBoard)
        }
    }

    // MARK: - selectBoard

    @Test
    fun `selectBoard shows the local board before the network answers - then the refreshed one`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 7, title = "Local", labels = listOf(testLabel(boardId = 7)))
        val network = CompletableDeferred<Unit>()
        boardRepo.refreshBoardGate = network
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.selectBoard(7)

            // The network has not answered yet (offline it takes ~9 s to fail): the Room data
            // must already be there, labels included.
            assertEquals("Local", viewModel.uiState.value.selectedBoard?.title)
            assertEquals(1, viewModel.uiState.value.selectedBoard?.labels?.size)

            // And when it answers, it is read again: the refreshed data replaces the local data.
            boardRepo.boardById = testBoard(id = 7, title = "Refreshed")
            network.complete(Unit)
            assertEquals("Refreshed", viewModel.uiState.value.selectedBoard?.title)
        }
    }

    @Test
    fun `selectBoard keeps the local board when the refresh fails`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 7, title = "Local", labels = listOf(testLabel(boardId = 7)))
        boardRepo.refreshBoardResult = Result.failure(Exception("Unable to resolve host"))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.selectBoard(7)

            assertEquals("Local", viewModel.uiState.value.selectedBoard?.title)
            assertEquals(1, viewModel.uiState.value.selectedBoard?.labels?.size)
            assertFalse(viewModel.uiState.value.isLoading)
        }
    }

    @Test
    fun `selectBoard of another board leaves nothing of the first one`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 7, title = "First")
        boardRepo.refreshBoardGate = CompletableDeferred()
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.selectBoard(7)
            boardRepo.boardById = testBoard(id = 8, title = "Second")
            viewModel.selectBoard(8)
            testScheduler.advanceUntilIdle()

            assertEquals("Second", viewModel.uiState.value.selectedBoard?.title)
            assertNull(viewModel.uiState.value.error, "the first one was not waited for: it is not an error")
            assertTrue(viewModel.uiState.value.isLoading, "the second one is still loading")
        }
    }

    // MARK: - initializeSelectedBoard

    @Test
    fun `initializeSelectedBoard sets selected board directly`() = runTest {
        authRepo.setSessionState(null)
        val viewModel = createViewModel()
        val board = testBoard(id = 99, title = "Direct Board")

        runWithSubscription(viewModel) {
            viewModel.initializeSelectedBoard(board)

            assertEquals(99, viewModel.uiState.value.selectedBoard?.id)
            assertEquals("Direct Board", viewModel.uiState.value.selectedBoard?.title)
        }
    }

    // MARK: - archiveBoard

    @Test
    fun `archiveBoard calls use case`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardsFlow.value = listOf(testBoard(id = 3, title = "To Archive"))
        boardRepo.updateBoardResult = Result.success(testBoard(id = 3, archived = true))
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.archiveBoard(3)
            assertNull(viewModel.uiState.value.error)
        }
    }

    // MARK: - a sync that drains nothing cannot report success

    @Test
    fun `syncAll reports the operations that stayed queued`() = runTest {
        // The drain catches the exception of each sub-operation and carries on, so it returns Result.success even if
        // it uploaded NOTHING (e.g. the server answered 429 to every operation).
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        syncManager.syncResult = Result.success(0)
        syncManager.setPendingCount(12)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.syncAll()
            assertEquals(UiMessage.CHANGES_STILL_QUEUED.count(12), viewModel.uiState.value.error)
        }
    }

    @Test
    fun `syncAll stays silent when everything drained`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        syncManager.syncResult = Result.success(3)
        syncManager.setPendingCount(0)
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.syncAll()
            assertNull(viewModel.uiState.value.error)
        }
    }
}
