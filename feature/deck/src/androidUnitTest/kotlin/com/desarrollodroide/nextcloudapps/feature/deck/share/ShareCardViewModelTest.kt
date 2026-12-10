package com.desarrollodroide.nextcloudapps.feature.deck.share

import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.FakeAuthRepository
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.FakeBoardRepository
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.FakeCardRepository
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.FakeStackRepository
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.MinimalFakeNewsRepository
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testAccount
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testBoard
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testCard
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testStack
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharedText
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.parseSharedText
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * La hoja «Add to Deck» que se abre al compartir desde otra app.
 *
 * Vive en `androidUnitTest` y no en `commonTest` porque [ShareCardViewModel] es de `androidMain`:
 * iOS comparte con su propia extensión (ver «Dónde va cada clase» en CLAUDE.md). Los fakes son los
 * de `commonTest` del módulo, que este source set ve.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShareCardViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: FakeBoardRepository
    private lateinit var stackRepo: FakeStackRepository
    private lateinit var cardRepo: FakeCardRepository

    /** Lo que se ha pedido recordar como destino para la próxima vez. */
    private val remembered = mutableListOf<Pair<Int, Int>>()

    private val sharedLink: SharedText = parseSharedText("Mira esto https://example.com/articulo", "Un artículo")!!

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository().apply { setSessionState(testAccount(username = "testuser")) }
        boardRepo = FakeBoardRepository()
        stackRepo = FakeStackRepository()
        cardRepo = FakeCardRepository()
        remembered.clear()
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1, title = "Trabajo"))
        stackRepo.stacksFlow.value = listOf(testStack(id = 10, title = "Por hacer", boardId = 1, order = 0))
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        shared: SharedText? = sharedLink,
        lastBoardId: Int? = null,
        lastStackId: Int? = null,
        fetchTitle: (suspend (String) -> String?)? = null,
        isOnline: () -> Boolean = { true }
    ) = ShareCardViewModel(
        shared = shared,
        sessionUseCase = SessionUseCase(authRepo, boardRepo, MinimalFakeNewsRepository()),
        observeBoards = ObserveBoardsUseCase(authRepo, boardRepo, stackRepo),
        manageCards = ManageCardsUseCase(cardRepo),
        lastBoardId = lastBoardId,
        lastStackId = lastStackId,
        remember = { boardId, stackId -> remembered += boardId to stackId },
        fetchTitle = fetchTitle,
        isOnline = isOnline
    )

    private fun ShareCardViewModel.ready() = assertIs<ShareCardState.Ready>(state.value)

    // MARK: - Arranque

    @Test
    fun `sin nada compartido no hay nada que guardar`() = runTest {
        val viewModel = createViewModel(shared = null)

        assertIs<ShareCardState.NothingToSave>(viewModel.state.value)
    }

    @Test
    fun `sin sesion pide entrar y guardar no crea nada`() = runTest {
        authRepo.setSessionState(null)
        val viewModel = createViewModel()

        viewModel.save()

        assertIs<ShareCardState.NotSignedIn>(viewModel.state.value)
        assertTrue(cardRepo.createCardCalls.isEmpty())
    }

    @Test
    fun `el titulo sale del asunto y la descripcion es lo compartido`() = runTest {
        val ready = createViewModel().ready()

        assertEquals("Un artículo", ready.title)
        assertEquals("Mira esto https://example.com/articulo", ready.description)
    }

    @Test
    fun `solo se ofrecen los tableros donde se pueden crear tarjetas`() = runTest {
        // En un tablero de sólo lectura el servidor rechaza la tarjeta: ni se ofrece.
        val ajeno = Owner("otra", "otra", "Otra")
        boardRepo.boardsFlow.value = listOf(
            testBoard(id = 1, title = "Mío"),
            testBoard(id = 2, title = "Ajeno de solo lectura")
                .copy(owner = ajeno, permissions = Permissions(read = true)),
            testBoard(id = 3, title = "Ajeno editable")
                .copy(owner = ajeno, permissions = Permissions(read = true, edit = true)),
            // El dueño siempre puede, aunque el permiso no venga marcado.
            testBoard(id = 4, title = "Mío sin permiso marcado").copy(permissions = Permissions(read = true))
        )

        val ready = createViewModel().ready()

        assertEquals(listOf(1, 3, 4), ready.boards.map { it.id })
    }

    @Test
    fun `abre en el tablero y la lista de la ultima vez`() = runTest {
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1), testBoard(id = 3, title = "Casa"))
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 10, boardId = 3, order = 0),
            testStack(id = 11, boardId = 3, order = 1)
        )

        val ready = createViewModel(lastBoardId = 3, lastStackId = 11).ready()

        assertEquals(3, ready.selectedBoardId)
        assertEquals(11, ready.selectedStackId)
    }

    @Test
    fun `si el destino de la ultima vez ya no esta abre el primero`() = runTest {
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 10, order = 0),
            testStack(id = 11, order = 1)
        )

        val ready = createViewModel(lastBoardId = 99, lastStackId = 99).ready()

        assertEquals(1, ready.selectedBoardId)
        assertEquals(10, ready.selectedStackId)
    }

    @Test
    fun `las listas borradas no se ofrecen y el resto va por orden`() = runTest {
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 12, title = "Hecho", order = 2),
            testStack(id = 10, title = "Por hacer", order = 0),
            testStack(id = 11, title = "Borrada", order = 1).copy(deletedAt = 1_700_000_000)
        )

        val ready = createViewModel().ready()

        assertEquals(listOf(10, 12), ready.stacks.map { it.id })
    }

    // MARK: - Título de la página

    @Test
    fun `con solo una URL el titulo de la pagina sustituye a la URL`() = runTest {
        val fetched = mutableListOf<String>()
        val viewModel = createViewModel(
            shared = parseSharedText("https://example.com/articulo", null),
            fetchTitle = { url -> fetched += url; "Título de la página" }
        )

        assertEquals(listOf("https://example.com/articulo"), fetched)
        assertEquals("Título de la página", viewModel.ready().title)
    }

    @Test
    fun `si el usuario ya ha tocado el titulo el de la web no lo pisa`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val viewModel = createViewModel(
            shared = parseSharedText("https://example.com/articulo", null),
            fetchTitle = { gate.await(); "Título de la página" }
        )

        viewModel.onTitleChange("El mío")
        gate.complete(Unit)

        assertEquals("El mío", viewModel.ready().title)
    }

    @Test
    fun `con asunto no se busca el titulo en la web`() = runTest {
        val fetched = mutableListOf<String>()

        val viewModel = createViewModel(fetchTitle = { url -> fetched += url; "Web" })

        assertTrue(fetched.isEmpty())
        assertEquals("Un artículo", viewModel.ready().title)
    }

    // MARK: - Guardar

    @Test
    fun `guardar crea la tarjeta en el destino elegido y lo recuerda`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("  Leer luego  ")
        viewModel.onDescriptionChange("  https://example.com/articulo  ")

        viewModel.save()

        val (boardId, stackId, request) = cardRepo.createCardCalls.single()
        assertEquals(1, boardId)
        assertEquals(10, stackId)
        assertEquals("Leer luego", request.title)
        assertEquals("https://example.com/articulo", request.description)
        assertEquals(listOf(1 to 10), remembered)
        assertEquals(
            ShareCardState.Saved(
                boardId = 1,
                stackId = 10,
                boardTitle = "Trabajo",
                stackTitle = "Por hacer",
                pending = false
            ),
            viewModel.state.value
        )
    }

    @Test
    fun `una descripcion en blanco se manda como null`() = runTest {
        val viewModel = createViewModel()
        viewModel.onDescriptionChange("   ")

        viewModel.save()

        assertNull(cardRepo.createCardCalls.single().third.description)
    }

    @Test
    fun `una tarjeta que vuelve con id negativo queda pendiente`() = runTest {
        // Id temporal negativo = sigue en la cola, sin subir.
        cardRepo.createCardResult = Result.success(testCard(id = -5))
        val viewModel = createViewModel()

        viewModel.save()

        assertTrue(assertIs<ShareCardState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `un titulo vacio no llega al servidor y se ve el error`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("   ")

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals("Card title cannot be empty", ready.error)
        assertFalse(ready.isSaving)
        assertTrue(cardRepo.createCardCalls.isEmpty())
        assertTrue(remembered.isEmpty())
    }

    @Test
    fun `si falla se ve el error la hoja sigue abierta y no se recuerda el destino`() = runTest {
        cardRepo.createCardResult = Result.failure(IllegalStateException("Sin permiso en este tablero"))
        val viewModel = createViewModel()

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals("Sin permiso en este tablero", ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty(), "sólo se recuerda un destino que ha funcionado")
    }

    @Test
    fun `dos toques seguidos en guardar crean una sola tarjeta`() = runTest {
        val gate = CompletableDeferred<Unit>()
        cardRepo.createCardGate = gate
        val viewModel = createViewModel()

        viewModel.save()
        viewModel.save()

        assertTrue(viewModel.ready().isSaving)
        gate.complete(Unit)

        assertEquals(1, cardRepo.createCardCalls.size)
        assertIs<ShareCardState.Saved>(viewModel.state.value)
    }

    @Test
    fun `antes de guardar una emision nueva de tableros actualiza la hoja sin perder lo escrito`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("Lo escrito")

        boardRepo.boardsFlow.value = boardRepo.boardsFlow.value + testBoard(id = 5, title = "Nuevo")

        val ready = viewModel.ready()
        assertEquals(listOf(1, 5), ready.boards.map { it.id })
        assertEquals("Lo escrito", ready.title)
    }

    @Test
    fun `guardada una emision tardia de tableros no la devuelve a Ready`() = runTest {
        // La pareja del anterior. Volver a Ready cancelaba el cierre de la hoja, que se quedaba
        // abierta con todo por hacer (ver ShareNoteViewModel).
        val viewModel = createViewModel()
        viewModel.save()
        assertIs<ShareCardState.Saved>(viewModel.state.value)

        boardRepo.boardsFlow.value = boardRepo.boardsFlow.value + testBoard(id = 5, title = "Nuevo")

        assertIs<ShareCardState.Saved>(viewModel.state.value)
    }

    // MARK: - Cambiar de destino

    @Test
    fun `cambiar de tablero pide las listas del nuevo`() = runTest {
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1), testBoard(id = 3, title = "Casa"))
        val viewModel = createViewModel()

        viewModel.onBoardSelected(3)

        assertEquals(3, viewModel.ready().selectedBoardId)
        assertEquals(3, stackRepo.getStacksCalls.last())
    }

    @Test
    fun `al elegir otra lista se ofrecen sus tarjetas y se marca la primera`() = runTest {
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 10, order = 0, cards = listOf(testCard(id = 1, title = "De la 10", stackId = 10))),
            testStack(
                id = 11,
                order = 1,
                cards = listOf(
                    testCard(id = 22, title = "Segunda", stackId = 11, order = 1),
                    testCard(id = 21, title = "Primera", stackId = 11, order = 0)
                )
            )
        )
        val viewModel = createViewModel()

        viewModel.onStackSelected(11)

        val ready = viewModel.ready()
        assertEquals(listOf(21, 22), ready.cards.map { it.id })
        assertEquals(21, ready.selectedCardId)
    }

    // MARK: - «Add to card»

    @Test
    fun `las tarjetas archivadas o borradas no se ofrecen para anadir`() = runTest {
        stackRepo.stacksFlow.value = listOf(
            testStack(
                id = 10,
                cards = listOf(
                    testCard(id = 1, title = "Viva"),
                    testCard(id = 2, title = "Archivada", archived = true),
                    testCard(id = 3, title = "Borrada").copy(deletedAt = 1_700_000_000)
                )
            )
        )

        val ready = createViewModel().ready()

        assertEquals(listOf(1), ready.cards.map { it.id })
    }

    @Test
    fun `anadir a una tarjeta solo manda la descripcion con lo compartido al final`() = runTest {
        // CARD-PUT-001: el PUT de Deck es un reemplazo total. Sólo viaja la descripción; el resto
        // lo rellena el repositorio desde la caché. Mandar más (o menos) borraría campos.
        stackRepo.stacksFlow.value = listOf(
            testStack(
                id = 10,
                title = "Por hacer",
                cards = listOf(testCard(id = 7, title = "Lecturas", description = "Notas previas"))
            )
        )
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertTrue(cardRepo.createCardCalls.isEmpty(), "«Add to card» no crea ninguna tarjeta")
        assertEquals(Triple(1, 10, 7), cardRepo.updateCardTargets.single())
        assertEquals(
            UpdateCardRequest(description = Patch.Set("Notas previas\n\nMira esto https://example.com/articulo")),
            cardRepo.updateCardRequests.single()
        )
        assertEquals(listOf(1 to 10), remembered)
        val saved = assertIs<ShareCardState.Saved>(viewModel.state.value)
        assertEquals("Lecturas", saved.cardTitle)
        assertFalse(saved.pending)
    }

    @Test
    fun `sin red lo anadido a una tarjeta queda pendiente`() = runTest {
        // La actualización no cambia el id, así que sin `isOnline` no habría forma de saberlo.
        stackRepo.stacksFlow.value = listOf(testStack(id = 10, cards = listOf(testCard(id = 7))))
        val viewModel = createViewModel(isOnline = { false })
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertTrue(assertIs<ShareCardState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `si falla anadir a la tarjeta se ve el error y no se recuerda el destino`() = runTest {
        cardRepo.updateCardResult = Result.failure(IllegalStateException("La tarjeta ya no existe"))
        stackRepo.stacksFlow.value = listOf(testStack(id = 10, cards = listOf(testCard(id = 7))))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals("La tarjeta ya no existe", ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty())
    }
}
