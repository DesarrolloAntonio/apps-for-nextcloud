package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.deck.GetUpcomingCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class UpcomingCardsViewModelTest {

    private lateinit var cardRepo: FakeCardRepository
    private lateinit var authRepo: FakeAuthRepository
    private lateinit var stackRepo: FakeStackRepository
    private lateinit var useCase: GetUpcomingCardsUseCase
    private lateinit var viewModel: UpcomingCardsViewModel

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        cardRepo = FakeCardRepository()
        useCase = GetUpcomingCardsUseCase(cardRepo)
        // The ViewModel also takes three dependencies for the card menu and the cold load. Here they
        // are empty fakes: this test looks at the sections and the grouping by date, not at the
        // menu actions.
        authRepo = FakeAuthRepository()
        val boardRepo = FakeBoardRepository()
        stackRepo = FakeStackRepository()
        viewModel = UpcomingCardsViewModel(
            getUpcomingCardsUseCase = useCase,
            sessionUseCase = SessionUseCase(authRepo, offlineModules = emptyList(), clearWebViewCookies = {}),
            manageCardsUseCase = ManageCardsUseCase(cardRepo),
            observeBoardsUseCase = ObserveBoardsUseCase(authRepo, boardRepo, stackRepo)
        )
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Helper that subscribes to uiState to trigger WhileSubscribed upstream,
     * then runs the assertion block, then cancels the subscription.
     */
    private fun runWithSubscription(block: () -> Unit) {
        val scope = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher())
        val job = scope.launch { viewModel.uiState.collect {} }
        try {
            block()
        } finally {
            job.cancel()
        }
    }

    // MARK: - Initial state

    @Test
    fun `initial state has all sections expanded`() = runTest {
        runWithSubscription {
            val state = viewModel.uiState.value
            assertEquals(DateUtils.UpcomingCategory.entries.toSet(), state.expandedSections)
        }
    }

    @Test
    fun `initial state with no cards has empty lists`() = runTest {
        cardRepo.allCardsFlow.value = emptyList()

        runWithSubscription {
            val state = viewModel.uiState.value
            assertTrue(state.overdueCards.isEmpty())
            assertTrue(state.todayCards.isEmpty())
            assertTrue(state.tomorrowCards.isEmpty())
            assertTrue(state.next7DaysCards.isEmpty())
            assertTrue(state.laterCards.isEmpty())
            assertTrue(state.noDueDateCards.isEmpty())
        }
    }

    // MARK: - Card categorization

    @Test
    fun `cards without duedate go to noDueDateCards`() = runTest {
        cardRepo.allCardsFlow.value = listOf(
            testCard(id = 1, title = "No due date", duedate = null)
        )

        runWithSubscription {
            val state = viewModel.uiState.value
            assertEquals(1, state.noDueDateCards.size)
            assertEquals("No due date", state.noDueDateCards.first().title)
        }
    }

    @Test
    fun `overdue cards go to overdueCards`() = runTest {
        cardRepo.allCardsFlow.value = listOf(
            testCard(id = 1, title = "Overdue", duedate = "2020-01-01T00:00:00+00:00")
        )

        runWithSubscription {
            val state = viewModel.uiState.value
            assertEquals(1, state.overdueCards.size)
            assertEquals("Overdue", state.overdueCards.first().title)
        }
    }

    @Test
    fun `future cards go to laterCards`() = runTest {
        cardRepo.allCardsFlow.value = listOf(
            testCard(id = 1, title = "Future", duedate = "2099-12-31T00:00:00+00:00")
        )

        runWithSubscription {
            val state = viewModel.uiState.value
            assertEquals(1, state.laterCards.size)
            assertEquals("Future", state.laterCards.first().title)
        }
    }

    @Test
    fun `archived cards are filtered out by use case`() = runTest {
        cardRepo.allCardsFlow.value = listOf(
            testCard(id = 1, title = "Active", archived = false, duedate = null),
            testCard(id = 2, title = "Archived", archived = true, duedate = null)
        )

        runWithSubscription {
            val state = viewModel.uiState.value
            val totalCards = state.overdueCards.size + state.todayCards.size +
                state.tomorrowCards.size + state.next7DaysCards.size +
                state.laterCards.size + state.noDueDateCards.size
            assertEquals(1, totalCards)
        }
    }

    @Test
    fun `done cards are filtered out by use case`() = runTest {
        cardRepo.allCardsFlow.value = listOf(
            testCard(id = 1, title = "Active", done = null, duedate = null),
            testCard(id = 2, title = "Done", done = "2024-01-01T00:00:00+00:00", duedate = null)
        )

        runWithSubscription {
            val state = viewModel.uiState.value
            val totalCards = state.overdueCards.size + state.todayCards.size +
                state.tomorrowCards.size + state.next7DaysCards.size +
                state.laterCards.size + state.noDueDateCards.size
            assertEquals(1, totalCards)
        }
    }

    // MARK: - toggleSection

    @Test
    fun `a collapsed section stays collapsed when returning to Upcoming`() = runTest {
        // Kept only in the ViewModel, the collapsed state would be lost when leaving and coming back, or when the
        // process dies.
        val settings = object : com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository by
            NoSettings() {
            var saved: Set<String> = emptySet()
            override fun getCollapsedUpcomingSections() = saved
            override suspend fun setCollapsedUpcomingSections(sections: Set<String>) { saved = sections }
        }
        val authRepo = FakeAuthRepository()
        val boardRepo = FakeBoardRepository()
        fun newViewModel() = UpcomingCardsViewModel(
            getUpcomingCardsUseCase = useCase,
            sessionUseCase = SessionUseCase(authRepo, offlineModules = emptyList(), clearWebViewCookies = {}),
            manageCardsUseCase = ManageCardsUseCase(cardRepo),
            observeBoardsUseCase = ObserveBoardsUseCase(authRepo, boardRepo, FakeStackRepository()),
            settingsRepository = settings
        )
        newViewModel().toggleSection(DateUtils.UpcomingCategory.OVERDUE)

        val again = newViewModel()
        val scope = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher())
        val job = scope.launch { again.uiState.collect {} }
        assertFalse(again.uiState.value.expandedSections.contains(DateUtils.UpcomingCategory.OVERDUE))
        job.cancel()
    }

    @Test
    fun `toggleSection removes section from expanded set`() = runTest {
        runWithSubscription {
            viewModel.toggleSection(DateUtils.UpcomingCategory.OVERDUE)
            assertFalse(viewModel.uiState.value.expandedSections.contains(DateUtils.UpcomingCategory.OVERDUE))
        }
    }

    @Test
    fun `toggleSection adds section back to expanded set`() = runTest {
        runWithSubscription {
            viewModel.toggleSection(DateUtils.UpcomingCategory.TODAY)
            viewModel.toggleSection(DateUtils.UpcomingCategory.TODAY)
            assertTrue(viewModel.uiState.value.expandedSections.contains(DateUtils.UpcomingCategory.TODAY))
        }
    }

    @Test
    fun `toggleSection only affects targeted section`() = runTest {
        runWithSubscription {
            val allCategories = DateUtils.UpcomingCategory.entries.toSet()
            viewModel.toggleSection(DateUtils.UpcomingCategory.LATER)
            val expected = allCategories - DateUtils.UpcomingCategory.LATER
            assertEquals(expected, viewModel.uiState.value.expandedSections)
        }
    }

    // MARK: - findBoardIdOfStack

    @Test
    fun `findBoardIdOfStack delegates to the use case`() = runTest {
        cardRepo.boardIdForStackResult = 42

        val result = viewModel.findBoardIdOfStack(10)

        assertEquals(42, result)
    }

    // MARK: - Lists of another board, for the move and copy dialog

    @Test
    fun `assigning a card to me sends the id of the server and not what I sign in with`() = runTest {
        authRepo.setSessionState(testAccount(username = "ana@example.com").copy(userId = "ana"))

        viewModel.assignToMe(testCard(id = 1))
        viewModel.unassignMyself(testCard(id = 1))

        assertEquals(listOf("+ana", "-ana"), cardRepo.assignments)
    }

    @Test
    fun `choosing another board while the lists arrive is not a failure`() = runTest {
        authRepo.currentSession = testAccount()
        stackRepo.getStacksGate[2] = CompletableDeferred()

        runWithSubscription {
            val lists = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.getStacksForBoard(2) }
            assertEquals(listOf(2), stackRepo.getStacksCalls.toList(), "it is waiting for them")
            lists.cancel()
            testScheduler.advanceUntilIdle()

            assertNull(viewModel.uiState.value.actionError)
        }
    }

    // MARK: - Reactive updates

    @Test
    fun `ui state updates when cards flow emits new data`() = runTest {
        runWithSubscription {
            cardRepo.allCardsFlow.value = listOf(testCard(id = 1, duedate = null))
            assertEquals(1, viewModel.uiState.value.noDueDateCards.size)

            cardRepo.allCardsFlow.value = listOf(
                testCard(id = 1, duedate = null),
                testCard(id = 2, duedate = null),
                testCard(id = 3, duedate = null)
            )
            assertEquals(3, viewModel.uiState.value.noDueDateCards.size)
        }
    }

    @Test
    fun `refresh fetches all the boards again`() = runTest {
        // On iOS the ViewModel lives as long as the app: fetching the boards only at startup would leave in Upcoming
        // a card deleted on another device.
        val authRepo = FakeAuthRepository().apply { currentSession = testAccount(); setSessionState(testAccount()) }
        val boardRepo = FakeBoardRepository().apply { boardsFlow.value = listOf(testBoard(id = 1), testBoard(id = 2)) }
        val stackRepo = FakeStackRepository()
        val vm = UpcomingCardsViewModel(
            getUpcomingCardsUseCase = useCase,
            sessionUseCase = SessionUseCase(authRepo, offlineModules = emptyList(), clearWebViewCookies = {}),
            manageCardsUseCase = ManageCardsUseCase(cardRepo),
            observeBoardsUseCase = ObserveBoardsUseCase(authRepo, boardRepo, stackRepo)
        )
        assertEquals(listOf(1, 2), stackRepo.getStacksCalls, "on creation it fetches both boards")

        vm.refresh()

        assertEquals(listOf(1, 2, 1, 2), stackRepo.getStacksCalls)
        assertFalse(vm.uiState.value.isFetchingBoards)
    }

    @Test
    fun `isLoading becomes false after cards are received`() = runTest {
        runWithSubscription {
            cardRepo.allCardsFlow.value = listOf(testCard())
            assertFalse(viewModel.uiState.value.isLoading)
        }
    }
}

/** A SettingsRepository that does nothing: only to delegate what the test does not look at. */
private class NoSettings : com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository {
    private val f = kotlinx.coroutines.flow.MutableStateFlow(false)
    override fun getThemeMode() = kotlinx.coroutines.flow.MutableStateFlow(com.desarrollodroide.nextcloudapps.model.ThemeMode.AUTO)
    override suspend fun setThemeMode(themeMode: com.desarrollodroide.nextcloudapps.model.ThemeMode) {}
    override fun getUseDynamicColors() = f
    override suspend fun setUseDynamicColors(useDynamicColors: Boolean) {}
    override fun getUseBlurEffects() = f
    override suspend fun setUseBlurEffects(useBlurEffects: Boolean) {}

    override fun getSeedColor() = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
    override suspend fun setSeedColor(seedColor: Int?) {}
    override fun getNotesListStyle() = kotlinx.coroutines.flow.MutableStateFlow(com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle.COMPACT)
    override suspend fun setNotesListStyle(style: com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle) {}
}
