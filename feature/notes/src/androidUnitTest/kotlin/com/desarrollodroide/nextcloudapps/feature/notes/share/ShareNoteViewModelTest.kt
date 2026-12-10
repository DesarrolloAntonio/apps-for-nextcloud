package com.desarrollodroide.nextcloudapps.feature.notes.share

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.FakeAuthRepository
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.FakeNotesRepository
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.MinimalFakeBoardRepository
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.MinimalFakeNewsRepository
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.testAccount
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.testNote
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharedText
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.parseSharedText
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
 * La hoja «Save to Notes» que se abre al compartir desde otra app.
 *
 * Vive en `androidUnitTest` y no en `commonTest` porque [ShareNoteViewModel] es de `androidMain`:
 * iOS comparte con su propia extensión (ver «Dónde va cada clase» en CLAUDE.md). Los fakes son los
 * de `commonTest` del módulo, que este source set ve.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShareNoteViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var notesRepo: FakeNotesRepository

    /** Las categorías que se han pedido recordar para la próxima vez. */
    private val remembered = mutableListOf<String>()

    private val sharedLink: SharedText = parseSharedText("Mira esto https://example.com/articulo", "Un artículo")!!

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository().apply { currentSession = testAccount() }
        notesRepo = FakeNotesRepository()
        remembered.clear()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        shared: SharedText? = sharedLink,
        lastCategory: String? = null,
        fetchTitle: (suspend (String) -> String?)? = null,
        isOnline: () -> Boolean = { true }
    ) = ShareNoteViewModel(
        shared = shared,
        sessionUseCase = SessionUseCase(authRepo, MinimalFakeBoardRepository(), MinimalFakeNewsRepository()),
        getNotes = GetNotesUseCase(notesRepo),
        manageNotes = ManageNotesUseCase(notesRepo),
        lastCategory = lastCategory,
        rememberCategory = { remembered += it },
        fetchTitle = fetchTitle,
        isOnline = isOnline
    )

    private fun ShareNoteViewModel.ready() = assertIs<ShareNoteState.Ready>(state.value)

    // MARK: - Arranque

    @Test
    fun `sin nada compartido no hay nada que guardar`() = runTest {
        assertIs<ShareNoteState.NothingToSave>(createViewModel(shared = null).state.value)
    }

    @Test
    fun `sin sesion pide entrar y guardar no crea nada`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.save()

        assertIs<ShareNoteState.NotSignedIn>(viewModel.state.value)
        assertTrue(notesRepo.createNoteCalls.isEmpty())
    }

    @Test
    fun `el titulo sale del asunto y el contenido es lo compartido`() = runTest {
        val ready = createViewModel().ready()

        assertEquals("Un artículo", ready.title)
        assertEquals("Mira esto https://example.com/articulo", ready.content)
    }

    @Test
    fun `las categorias salen de las notas sin repetir ni vacias y en orden alfabetico`() = runTest {
        // Sin red: las categorías son las de las notas que ya hay en el dispositivo.
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, category = "trabajo"),
            testNote(id = 2, category = ""),
            testNote(id = 3, category = "Casa"),
            testNote(id = 4, category = "trabajo"),
            testNote(id = 5, category = "alfa")
        )

        val ready = createViewModel().ready()

        assertEquals(listOf("alfa", "Casa", "trabajo"), ready.categories)
    }

    @Test
    fun `abre en la categoria de la ultima vez`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Casa"))

        assertEquals("Casa", createViewModel(lastCategory = "Casa").ready().selectedCategory)
    }

    @Test
    fun `si la categoria de la ultima vez ya no existe abre sin categoria`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Casa"))

        assertEquals(NO_CATEGORY, createViewModel(lastCategory = "Borrada").ready().selectedCategory)
    }

    @Test
    fun `sin notas al abrir la categoria de la ultima vez se elige cuando llegan`() = runTest {
        // Room arranca vacío y las notas llegan después (primera sincronización). Antes la categoría
        // de la última vez sólo se miraba en la primera emisión y la hoja se quedaba en «sin
        // categoría» (2026-12-09).
        val viewModel = createViewModel(lastCategory = "Casa")

        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Casa"))

        assertEquals("Casa", viewModel.ready().selectedCategory)
    }

    @Test
    fun `la categoria que elige el usuario no la pisa la de la ultima vez al llegar las notas`() = runTest {
        // La pareja del anterior: una vez que el usuario ha elegido, manda él.
        val viewModel = createViewModel(lastCategory = "Casa")
        viewModel.onCategorySelected("Trabajo")

        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Casa"), testNote(id = 2, category = "Trabajo"))

        assertEquals("Trabajo", viewModel.ready().selectedCategory)
    }

    // MARK: - Título de la página

    @Test
    fun `con solo una URL el titulo de la pagina sustituye a la URL`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val fetched = mutableListOf<String>()
        val viewModel = createViewModel(
            shared = parseSharedText("https://example.com/articulo", null),
            fetchTitle = { url -> fetched += url; gate.await(); "Título de la página" }
        )
        assertEquals("https://example.com/articulo", viewModel.ready().title)

        gate.complete(Unit)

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

    // MARK: - Guardar

    @Test
    fun `guardar crea la nota en la categoria elegida y la recuerda`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Casa"))
        val viewModel = createViewModel()
        viewModel.onCategorySelected("Casa")
        viewModel.onTitleChange("  Leer luego  ")

        viewModel.save()

        assertEquals(
            Triple("Leer luego", "Mira esto https://example.com/articulo", "Casa"),
            notesRepo.createNoteArgs.single()
        )
        assertEquals(listOf("Casa"), remembered)
        assertEquals(ShareNoteState.Saved(category = "Casa", pending = false), viewModel.state.value)
    }

    @Test
    fun `una nota que vuelve con id negativo queda pendiente`() = runTest {
        // Id temporal negativo = sigue en la cola, sin subir.
        notesRepo.createNoteResult = Result.success(testNote(id = -3))
        val viewModel = createViewModel()

        viewModel.save()

        assertTrue(assertIs<ShareNoteState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `sin titulo ni contenido no llega al repositorio y se ve el error`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("  ")
        viewModel.onContentChange("")

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals("Note must have a title or content", ready.error)
        assertFalse(ready.isSaving)
        assertTrue(notesRepo.createNoteCalls.isEmpty())
        assertTrue(remembered.isEmpty())
    }

    @Test
    fun `si falla se ve el error la hoja sigue abierta y no se recuerda la categoria`() = runTest {
        notesRepo.createNoteResult = Result.failure(IllegalStateException("Disco lleno"))
        val viewModel = createViewModel()

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals("Disco lleno", ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty(), "sólo se recuerda una categoría que ha funcionado")
    }

    @Test
    fun `antes de guardar una emision de Room actualiza las categorias sin perder lo escrito`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("Lo escrito")

        notesRepo.notesFlow.value = listOf(testNote(id = 9, category = "Nueva"))

        val ready = viewModel.ready()
        assertEquals(listOf("Nueva"), ready.categories)
        assertEquals("Lo escrito", ready.title)
    }

    @Test
    fun `guardada la re-emision de Room por la nota nueva no la devuelve a Ready`() = runTest {
        // La pareja del anterior. Medido en el emulador el 2026-10-18: la nota nueva hace que Room
        // emita otra vez, volver a Ready cancelaba el cierre de la hoja y se quedaba abierta.
        val viewModel = createViewModel()
        viewModel.save()
        assertIs<ShareNoteState.Saved>(viewModel.state.value)

        notesRepo.notesFlow.value = listOf(testNote(id = 100, title = "Un artículo"))

        assertIs<ShareNoteState.Saved>(viewModel.state.value)
    }

    // MARK: - «Add to note»

    @Test
    fun `la lista para anadir es la de la categoria elegida y la mas reciente primero`() = runTest {
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, title = "Vieja", category = "", modified = 100L),
            testNote(id = 2, title = "Nueva", category = "", modified = 300L),
            testNote(id = 3, title = "", category = "", modified = 200L),
            testNote(id = 4, title = "De Casa", category = "Casa", modified = 999L)
        )

        val ready = createViewModel().ready()

        assertEquals(listOf(2, 3, 1), ready.notes.map { it.id })
        assertEquals("Untitled", ready.notes[1].title)
        assertEquals(2, ready.selectedNoteId)
    }

    @Test
    fun `cambiar de categoria cambia la lista y marca su primera nota`() = runTest {
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, category = ""),
            testNote(id = 4, category = "Casa")
        )
        val viewModel = createViewModel()

        viewModel.onCategorySelected("Casa")

        assertEquals(listOf(4), viewModel.ready().notes.map { it.id })
        assertEquals(4, viewModel.ready().selectedNoteId)
    }

    @Test
    fun `buscar filtra por titulo y conserva la marcada si sigue en la lista`() = runTest {
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, title = "Lista de la compra", modified = 300L),
            testNote(id = 2, title = "Ideas", modified = 200L),
            testNote(id = 3, title = "Compra del mes", modified = 100L)
        )
        val viewModel = createViewModel()
        viewModel.onNoteSelected(3)

        viewModel.onQueryChange("  COMPRA ")

        assertEquals(listOf(1, 3), viewModel.ready().notes.map { it.id })
        assertEquals(3, viewModel.ready().selectedNoteId)
    }

    @Test
    fun `anadir a una nota parte del texto del servidor y solo cambia el contenido`() = runTest {
        // En la caché puede faltar lo último que se escribió desde la web: si hay red, manda el
        // servidor. Partir de la caché borraría eso.
        notesRepo.notesFlow.value = listOf(testNote(id = 5, title = "Lecturas", content = "lo de la caché"))
        notesRepo.getNoteResult = Result.success(testNote(id = 5, title = "Lecturas", content = "lo del servidor"))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertEquals(listOf(5), notesRepo.getNoteCalls)
        assertTrue(notesRepo.createNoteCalls.isEmpty(), "«Add to note» no crea ninguna nota")
        val update = notesRepo.updateNoteCalls.single()
        assertEquals(5, update.noteId)
        assertEquals("lo del servidor\n\nMira esto https://example.com/articulo", update.content)
        assertNull(update.title)
        assertNull(update.category)
        assertNull(update.favorite)
        assertEquals(listOf(NO_CATEGORY), remembered)
        assertEquals(
            ShareNoteState.Saved(category = NO_CATEGORY, pending = false, noteTitle = "Lecturas"),
            viewModel.state.value
        )
    }

    @Test
    fun `si el servidor no contesta se anade sobre el texto de la cache`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 5, content = "lo de la caché"))
        notesRepo.getNoteResult = Result.failure(IllegalStateException("Sin red"))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertEquals(
            "lo de la caché\n\nMira esto https://example.com/articulo",
            notesRepo.updateNoteCalls.single().content
        )
    }

    @Test
    fun `una nota local sin subir no se pide al servidor y lo anadido queda pendiente`() = runTest {
        // Id negativo = la nota aún no existe en el servidor: preguntarle no tiene sentido.
        notesRepo.notesFlow.value = listOf(testNote(id = -2, title = "Sin subir", content = "local"))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertTrue(notesRepo.getNoteCalls.isEmpty())
        assertEquals("local\n\nMira esto https://example.com/articulo", notesRepo.updateNoteCalls.single().content)
        assertTrue(assertIs<ShareNoteState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `sin red lo anadido a una nota queda pendiente`() = runTest {
        // La actualización no cambia el id, así que sin `isOnline` no habría forma de saberlo.
        notesRepo.notesFlow.value = listOf(testNote(id = 5))
        val viewModel = createViewModel(isOnline = { false })
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertTrue(assertIs<ShareNoteState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `si falla anadir a la nota se ve el error y no se recuerda la categoria`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 5))
        notesRepo.updateNoteResult = Result.failure(IllegalStateException("La nota ya no existe"))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals("La nota ya no existe", ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty())
    }
}
