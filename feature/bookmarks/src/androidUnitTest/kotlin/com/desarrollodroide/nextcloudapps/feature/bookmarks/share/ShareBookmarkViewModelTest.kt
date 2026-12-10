package com.desarrollodroide.nextcloudapps.feature.bookmarks.share

import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.FakeAuthRepository
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.FakeBookmarksRepository
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.MinimalFakeBoardRepository
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.MinimalFakeNewsRepository
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.testAccount
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.testBookmark
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.testFolder
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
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
 * La hoja «Save to Bookmarks» que se abre al compartir un enlace desde otra app.
 *
 * Vive en `androidUnitTest` y no en `commonTest` porque [ShareBookmarkViewModel] es de
 * `androidMain`: iOS comparte con su propia extensión (ver «Dónde va cada clase» en CLAUDE.md). Los
 * fakes son los de `commonTest` del módulo, que este source set ve.
 *
 * Ojo con el fake: al abrir, el ViewModel pide el árbol al servidor y el fake lo vuelca en
 * `foldersFlow` (como hace Room). Por eso las carpetas se siembran en los dos sitios — la caché y
 * la respuesta del servidor —, o la respuesta por defecto (vacía) las borraría.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShareBookmarkViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var bookmarksRepo: FakeBookmarksRepository

    /** Las carpetas que se han pedido recordar para la próxima vez. */
    private val remembered = mutableListOf<Int>()

    private val link = SharedLink(url = "https://example.com/articulo", title = "Un artículo")

    private val tree = listOf(
        testFolder(
            id = 1,
            title = "Trabajo",
            children = listOf(testFolder(id = 2, title = "Lecturas", parentFolder = 1))
        ),
        testFolder(id = 3, title = "Casa")
    )

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository().apply { currentSession = testAccount(username = "testuser") }
        bookmarksRepo = FakeBookmarksRepository()
        remembered.clear()
        seedFolders(tree)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** La caché y lo que contesta el servidor al refrescar, iguales. */
    private fun seedFolders(folders: List<Folder>) {
        bookmarksRepo.foldersFlow.value = folders
        bookmarksRepo.getFolderHierarchyResult = Result.success(folders)
    }

    private fun createViewModel(
        sharedLink: SharedLink? = link,
        lastFolderId: Int? = null
    ) = ShareBookmarkViewModel(
        sharedLink = sharedLink,
        sessionUseCase = SessionUseCase(authRepo, MinimalFakeBoardRepository(), MinimalFakeNewsRepository()),
        manageBookmarks = ManageBookmarksUseCase(bookmarksRepo),
        manageFolders = ManageFoldersUseCase(bookmarksRepo),
        getBookmarks = GetBookmarksUseCase(bookmarksRepo),
        lastFolderId = lastFolderId,
        rememberFolder = { remembered += it }
    )

    private fun ShareBookmarkViewModel.ready() = assertIs<ShareBookmarkState.Ready>(state.value)

    // MARK: - Arranque

    @Test
    fun `sin enlace no hay nada que guardar`() = runTest {
        assertIs<ShareBookmarkState.NoLink>(createViewModel(sharedLink = null).state.value)
    }

    @Test
    fun `sin sesion pide entrar y guardar no crea nada`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.save()

        assertIs<ShareBookmarkState.NotSignedIn>(viewModel.state.value)
        assertTrue(bookmarksRepo.createBookmarkCalls.isEmpty())
    }

    @Test
    fun `la url y el titulo salen del enlace compartido`() = runTest {
        val ready = createViewModel().ready()

        assertEquals("https://example.com/articulo", ready.url)
        assertEquals("Un artículo", ready.title)
        assertEquals("", createViewModel(sharedLink = link.copy(title = null)).ready().title)
    }

    @Test
    fun `solo se ofrecen las carpetas propias con su profundidad`() = runTest {
        // En las compartidas conmigo el servidor puede no dejar escribir: no se ofrecen, ni lo que
        // cuelga de ellas.
        seedFolders(
            tree + testFolder(
                id = 7,
                title = "De otra",
                userId = "otra",
                children = listOf(testFolder(id = 8, title = "Dentro de la de otra", parentFolder = 7))
            ) + testFolder(id = 9, title = "Mía con uid", userId = "testuser")
        )

        val ready = createViewModel().ready()

        assertEquals(
            listOf(
                ShareFolderOption(1, "Trabajo", 0),
                ShareFolderOption(2, "Lecturas", 1),
                ShareFolderOption(3, "Casa", 0),
                ShareFolderOption(9, "Mía con uid", 0)
            ),
            ready.folders
        )
    }

    @Test
    fun `abre en la carpeta de la ultima vez`() = runTest {
        assertEquals(2, createViewModel(lastFolderId = 2).ready().selectedFolderId)
    }

    @Test
    fun `si la carpeta de la ultima vez ya no esta abre en la raiz`() = runTest {
        assertEquals(ROOT_FOLDER_ID, createViewModel(lastFolderId = 99).ready().selectedFolderId)
    }

    @Test
    fun `con la cache vacia al abrir la carpeta de la ultima vez se elige cuando llegan las carpetas`() = runTest {
        // La primera vez en el dispositivo la caché está vacía: la hoja sale en la raíz y las carpetas
        // llegan después, con la respuesta del servidor. Antes la de la última vez sólo se miraba en
        // la primera emisión y se perdía (2026-12-09).
        bookmarksRepo.foldersFlow.value = emptyList()
        bookmarksRepo.getFolderHierarchyResult = Result.success(tree)

        assertEquals(2, createViewModel(lastFolderId = 2).ready().selectedFolderId)
    }

    @Test
    fun `la carpeta que elige el usuario no la pisa la de la ultima vez al llegar mas carpetas`() = runTest {
        // La pareja del anterior: una vez que el usuario ha elegido, manda él.
        val casa = listOf(testFolder(id = 3, title = "Casa"))
        seedFolders(casa)
        val viewModel = createViewModel(lastFolderId = 2)
        viewModel.onFolderSelected(3)

        bookmarksRepo.foldersFlow.value = tree

        assertEquals(3, viewModel.ready().selectedFolderId)
    }

    // MARK: - Ya guardado

    @Test
    fun `avisa si el enlace ya esta guardado y dice en que carpetas`() = runTest {
        // La misma dirección salvo la barra final cuenta como la misma.
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 50, url = "https://example.com/articulo/", folders = listOf(ROOT_FOLDER_ID, 1, 42))
        )

        val ready = createViewModel().ready()

        assertEquals(listOf("No folder", "Trabajo", "a folder"), ready.alreadySavedIn)
    }

    @Test
    fun `un marcador guardado sin carpetas cuenta como guardado en la raiz`() = runTest {
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 50, url = "https://example.com/articulo", folders = emptyList())
        )

        assertEquals(listOf("No folder"), createViewModel().ready().alreadySavedIn)
    }

    @Test
    fun `si el enlace no esta guardado no avisa`() = runTest {
        // La pareja de los dos anteriores: otra URL no dispara el aviso.
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 50, url = "https://example.com/otro"))

        assertNull(createViewModel().ready().alreadySavedIn)
    }

    // MARK: - Guardar

    @Test
    fun `guardar crea el marcador en la carpeta elegida y la recuerda`() = runTest {
        val viewModel = createViewModel()
        viewModel.onFolderSelected(2)
        viewModel.onTitleChange("  Leer luego  ")

        viewModel.save()

        assertEquals(listOf("https://example.com/articulo"), bookmarksRepo.createBookmarkCalls)
        assertEquals(listOf(listOf(2)), bookmarksRepo.createBookmarkFolders)
        assertEquals(listOf<String?>("Leer luego"), bookmarksRepo.createBookmarkTitles)
        assertEquals(listOf(2), remembered)
        assertEquals(
            ShareBookmarkState.Saved(folderId = 2, folderTitle = "Lecturas", pending = false),
            viewModel.state.value
        )
    }

    @Test
    fun `un titulo en blanco se manda como null para que lo ponga el servidor`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("   ")

        viewModel.save()

        assertEquals(listOf<String?>(null), bookmarksRepo.createBookmarkTitles)
    }

    @Test
    fun `un marcador en la raiz que vuelve con id negativo queda pendiente`() = runTest {
        // El repositorio crea el marcador con un id temporal negativo y lo cambia por el del
        // servidor al subirlo; si sigue negativo, se ha quedado en la cola.
        bookmarksRepo.createBookmarkResult = Result.success(testBookmark(id = -4))
        val viewModel = createViewModel()

        viewModel.save()

        assertEquals(
            ShareBookmarkState.Saved(folderId = ROOT_FOLDER_ID, folderTitle = null, pending = true),
            viewModel.state.value
        )
        assertEquals(listOf(listOf(ROOT_FOLDER_ID)), bookmarksRepo.createBookmarkFolders)
    }

    @Test
    fun `si falla se ve el error la hoja sigue abierta y no se recuerda la carpeta`() = runTest {
        bookmarksRepo.createBookmarkResult = Result.failure(IllegalStateException("Sin permiso en la carpeta"))
        val viewModel = createViewModel()
        viewModel.onFolderSelected(3)

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals("Sin permiso en la carpeta", ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty(), "sólo se recuerda una carpeta que ha funcionado")
    }

    @Test
    fun `dos toques seguidos en guardar crean un solo marcador`() = runTest {
        val gate = CompletableDeferred<Unit>()
        bookmarksRepo.createBookmarkGate = gate
        val viewModel = createViewModel()

        viewModel.save()
        viewModel.save()

        assertTrue(viewModel.ready().isSaving)
        gate.complete(Unit)

        assertEquals(1, bookmarksRepo.createBookmarkCalls.size)
        assertIs<ShareBookmarkState.Saved>(viewModel.state.value)
    }

    // MARK: - Re-emisiones de carpetas

    @Test
    fun `si la carpeta elegida sigue en el arbol nuevo se conserva`() = runTest {
        val viewModel = createViewModel()
        viewModel.onFolderSelected(2)
        viewModel.onTitleChange("Lo escrito")

        bookmarksRepo.foldersFlow.value = tree + testFolder(id = 4, title = "Nueva")

        val ready = viewModel.ready()
        assertEquals(listOf(1, 2, 3, 4), ready.folders.map { it.id })
        assertEquals(2, ready.selectedFolderId)
        assertEquals("Lo escrito", ready.title)
    }

    @Test
    fun `si la carpeta elegida desaparece del arbol se vuelve a la raiz`() = runTest {
        // La pareja del anterior: guardar en una carpeta que ya no existe acabaría en un error del
        // servidor (o en un marcador perdido en la cola).
        val viewModel = createViewModel()
        viewModel.onFolderSelected(2)

        bookmarksRepo.foldersFlow.value = listOf(testFolder(id = 3, title = "Casa"))

        assertEquals(ROOT_FOLDER_ID, viewModel.ready().selectedFolderId)
    }

    @Test
    fun `guardado la emision que provoca el propio marcador no lo devuelve a Ready`() = runTest {
        // Volver a Ready cancelaba el cierre de la hoja, que se quedaba abierta (ver
        // ShareNoteViewModel). La pareja es el test de arriba: antes de guardar, sí se actualiza.
        val viewModel = createViewModel()
        viewModel.save()
        assertIs<ShareBookmarkState.Saved>(viewModel.state.value)

        bookmarksRepo.foldersFlow.value = tree + testFolder(id = 4, title = "Nueva")

        assertIs<ShareBookmarkState.Saved>(viewModel.state.value)
    }
}
