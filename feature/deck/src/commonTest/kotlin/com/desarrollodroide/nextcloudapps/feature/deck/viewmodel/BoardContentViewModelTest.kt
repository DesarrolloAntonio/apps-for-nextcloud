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
        val sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo, clearWebViewCookies = {})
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

    // MARK: - Buscador dentro del tablero

    /** Siembra un tablero con dos columnas y arranca el ViewModel ya cargado. */
    private fun givenBoardWithStacks(): BoardContentViewModel {
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1, title = "Tablero")
        stackRepo.stacksFlow.value = listOf(
            testStack(
                id = 10, title = "Por hacer", boardId = 1,
                cards = listOf(
                    testCard(id = 1, title = "Comprar pan", stackId = 10),
                    testCard(id = 2, title = "Llamar al fontanero", stackId = 10)
                )
            ),
            testStack(
                id = 11, title = "Facturas", boardId = 1, order = 1,
                cards = listOf(
                    testCard(id = 3, title = "Revisar algo", description = "incluye el pan de molde", stackId = 11)
                )
            )
        )
        return createViewModel()
    }

    @Test
    fun `reordenar columnas con el buscador puesto NO manda un orden a medias`() = runTest {
        // QA-A5-11: el tablero enseña un subconjunto cuando hay búsqueda, y reordenar ese
        // subconjunto numerándolo 0..n-1 dejaba a las columnas escondidas con sus números viejos:
        // el orden que llegaba al servidor no era ni el de antes ni el que el usuario había dejado.
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val soloUna = viewModel.uiState.value.allStacks.take(1)

            viewModel.reorderStacks(soloUna)

            assertTrue(stackRepo.updateStackCalls.isEmpty(), "no se manda un orden calculado a medias")
            assertEquals("Clear the search to reorder lists", viewModel.uiState.value.error)
        }
    }

    @Test
    fun `reordenar el tablero entero sí se manda`() = runTest {
        // La pareja negativa: el guard no puede cargarse el reordenado normal.
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val alReves = viewModel.uiState.value.allStacks.reversed()

            viewModel.reorderStacks(alReves)

            assertEquals(
                listOf<Pair<Int, Int?>>(11 to 0, 10 to 1),
                stackRepo.updateStackCalls.toList(),
                "cada columna con su posición nueva"
            )
        }
    }

    @Test
    fun `reordenar columnas escribe el orden entero en local antes de subirlo`() = runTest {
        // Tablet, 2026-10-08: al soltar una columna volvía un instante a su sitio y luego saltaba
        // al bueno. Cada PUT guardaba su respuesta por separado y la pantalla pasaba por órdenes
        // intermedios. El orden nuevo tiene que estar en local, entero, antes del primer PUT.
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val alReves = viewModel.uiState.value.allStacks.reversed()

            viewModel.reorderStacks(alReves)

            assertEquals(listOf(1 to alReves.map { it.id }), stackRepo.applyLocalOrderCalls.toList())
            assertEquals(0, stackRepo.updateCallsWhenLocalOrderApplied, "el orden local va ANTES de los PUT")
        }
    }

    @Test
    fun `reordenar deja todas las columnas numeradas 0 a n-1 aunque el servidor tuviera empates`() = runTest {
        // Tableros reales con `order` repetidos o con huecos (0, 0, 999): sólo se subían las
        // columnas que cambiaban de posición y las demás se quedaban con su número viejo, que
        // podía empatar con el de la que acababa de llegar. Se sube toda la que no coincida.
        val account = testAccount()
        authRepo.currentSession = account
        authRepo.setSessionState(account)
        boardRepo.boardById = testBoard(id = 1, title = "Tablero")
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 10, title = "A", boardId = 1, order = 0),
            testStack(id = 11, title = "B", boardId = 1, order = 0),
            testStack(id = 12, title = "C", boardId = 1, order = 999)
        )
        val viewModel = createViewModel()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            val stacks = viewModel.uiState.value.allStacks
            val nuevo = listOf(stacks.first { it.id == 11 }, stacks.first { it.id == 10 }, stacks.first { it.id == 12 })

            viewModel.reorderStacks(nuevo)

            assertEquals(
                setOf<Pair<Int, Int?>>(10 to 1, 12 to 2),
                stackRepo.updateStackCalls.toSet(),
                "B ya tenía 0; A pasa a 1 y C, que estaba en 999, a 2"
            )
        }
    }

    @Test
    fun `COMMON-20 reordenar columnas sin permiso de manage avisa`() = runTest {
        // Autopass 2026-10-07: en el NAS, la cuenta sin `manage` recibe 403 «Permission denied» al
        // mover una columna. En el emulador no se puede sintetizar el arrastre de la hoja «Reorder
        // lists», así que el aviso se prueba aquí con el 403 que da el servidor de verdad.
        val viewModel = givenBoardWithStacks()
        stackRepo.updateStackResult = Result.failure(
            com.desarrollodroide.nextcloudapps.network.ktor.HttpException(403, "Permission denied")
        )

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.reorderStacks(viewModel.uiState.value.allStacks.reversed())

            assertTrue(
                viewModel.uiState.value.error?.startsWith("2 list(s) couldn't be reordered") == true,
                "sin aviso: ${viewModel.uiState.value.error}"
            )
        }
    }

    @Test
    fun `buscar deja solo las tarjetas que coinciden`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateBoardSearchQuery("pan")

            val stacks = viewModel.uiState.value.stacks
            // "Comprar pan" por título y "Revisar algo" por descripción; "Llamar al fontanero" no.
            assertEquals(listOf(1, 3), stacks.flatMap { it.cards }.map { it.id }.sorted())
        }
    }

    @Test
    fun `si coincide el titulo de la columna se enseña entera`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateBoardSearchQuery("factura")

            val stacks = viewModel.uiState.value.stacks
            assertEquals(1, stacks.size)
            assertEquals("Facturas", stacks[0].title)
            // Has encontrado la lista: no tiene sentido esconderle las tarjetas.
            assertEquals(1, stacks[0].cards.size)
        }
    }

    @Test
    fun `una columna sin coincidencias desaparece`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateBoardSearchQuery("fontanero")

            val stacks = viewModel.uiState.value.stacks
            assertEquals(listOf("Por hacer"), stacks.map { it.title })
        }
    }

    @Test
    fun `sin texto no se filtra nada`() = runTest {
        // La pareja: el estado normal del tablero no puede cambiar por existir el buscador.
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
    fun `limpiar filtros tambien limpia la busqueda`() = runTest {
        val viewModel = givenBoardWithStacks()

        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateBoardSearchQuery("pan")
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

    // MARK: - Título de la tarjeta (F5, QA 2026-11-13)

    @Test
    fun `un salto de linea en el titulo no llega al servidor`() = runTest {
        val viewModel = givenBoardWithStacks()
        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateCardTitle(testCard(id = 1, title = "Comprar pan", stackId = 10), "Comprar pan y leche\n")
        }
        advanceUntilIdle()

        val enviado = cardRepo.updateCardRequests.single().title
        assertEquals(Patch.Set("Comprar pan y leche"), enviado)
    }

    @Test
    fun `un titulo normal se manda tal cual`() = runTest {
        // La pareja: el saneado no puede tocar un título sin saltos.
        val viewModel = givenBoardWithStacks()
        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.updateCardTitle(testCard(id = 1, title = "Comprar pan", stackId = 10), "Comprar  pan y leche")
        }
        advanceUntilIdle()

        assertEquals(Patch.Set("Comprar  pan y leche"), cardRepo.updateCardRequests.single().title)
    }

    // MARK: - Archivadas (F32, QA 2026-11-13)

    @Test
    fun `si no se pueden traer las archivadas se dice`() = runTest {
        val viewModel = givenBoardWithStacks()
        stackRepo.fetchArchivedCardsResult = Result.failure(Exception("offline"))
        runWithSubscription(viewModel) {
            viewModel.loadBoard(1)
            viewModel.toggleShowArchivedCards()
            assertEquals(BoardContentViewModel.ARCHIVED_NOT_LOADED, viewModel.uiState.value.error)
        }
    }

    @Test
    fun `si llegan las archivadas no hay aviso`() = runTest {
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

    // MARK: - Cambiar de tablero sin pasar por «Board not found»

    /**
     * Lo que `BoardWorkspaceContent` pinta como «Board not found»: ni cargando, ni tablero, y la
     * carga ya dada por terminada. Si esa rama cambia, esto tiene que cambiar con ella.
     */
    private fun BoardUiState.pintaBoardNotFound() = !isLoading && board == null && initialLoadComplete

    /** Carga el tablero 1 (con tarjetas) y deja apuntado cada estado que emita el ViewModel. */
    private fun TestScope.givenBoardLoadedAndRecording(): Pair<BoardContentViewModel, MutableList<BoardUiState>> {
        Dispatchers.setMain(MainInmediatoDePrueba(testScheduler))
        val viewModel = givenBoardWithStacks()
        val vistos = mutableListOf<BoardUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { vistos += it }
        }
        viewModel.loadBoard(1)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.board?.id, "precondición: el tablero 1 está cargado")
        vistos.clear()
        return viewModel to vistos
    }

    @Test
    fun `cambiar de tablero nunca pasa por Board not found`() = runTest {
        // Tablet, vídeo de promoción (2026-11-19): al tocar otro tablero, el panel de la derecha
        // enseñaba «Board not found» un fotograma, luego el spinner, luego el tablero.
        // `loadBoard` pone `initialLoadComplete = false` y `board = null`, pero el primero llegaba
        // a `uiState` un salto más tarde (por `loadingState`): durante ese salto se veía el
        // tablero ya a null con el `initialLoadComplete = true` del tablero anterior.
        val (viewModel, vistos) = givenBoardLoadedAndRecording()
        boardRepo.boardById = testBoard(id = 2, title = "Otro tablero")

        viewModel.loadBoard(2)
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.board?.id, "acaba en el tablero nuevo")
        val rotos = vistos.filter { it.pintaBoardNotFound() }
        assertTrue(
            rotos.isEmpty(),
            "ningún estado intermedio puede pintar «Board not found»; vistos: " +
                vistos.map { "board=${it.board?.id} initial=${it.initialLoadComplete} loading=${it.isLoading}" }
        )
    }

    @Test
    fun `un tablero que no existe sigue acabando en Board not found`() = runTest {
        // La pareja negativa: el arreglo no puede esconder el caso de verdad.
        val (viewModel, _) = givenBoardLoadedAndRecording()
        boardRepo.boardById = null
        stackRepo.getStacksResult = Result.failure(Exception("404"))

        viewModel.loadBoard(99)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.pintaBoardNotFound(), "sin tablero, la carga terminada dice «not found»")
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

/**
 * Hace lo mismo que `Dispatchers.Main.immediate` en el hilo principal: lo que se reanuda desde ese
 * hilo corre en el sitio, y lo que sí se despacha va a la cola, como un `Handler.post`.
 *
 * Hace falta para ver el «Board not found» de un fotograma. `combine` hace `yield()` después de
 * cada valor, y con `Main.immediate` ese `yield()` se va al Handler: el `combine` anidado
 * (`loadingState`) se queda atrás mientras `_board` llega directo. Con `UnconfinedTestDispatcher`
 * el `yield()` no cede, todo se propaga entero antes de la siguiente escritura y el estado a medias
 * no se ve nunca — el test pasaría con el fallo dentro.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private class MainInmediatoDePrueba(scheduler: TestCoroutineScheduler) : MainCoroutineDispatcher() {
    private val cola = StandardTestDispatcher(scheduler)
    override val immediate: MainCoroutineDispatcher get() = this
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = false
    override fun dispatch(context: CoroutineContext, block: Runnable) = cola.dispatch(context, block)
}
