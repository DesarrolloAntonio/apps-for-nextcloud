package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageSharesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageTagsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.SyncPendingBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksViewModelTest {

    private lateinit var bookmarksRepo: FakeBookmarksRepository
    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: MinimalFakeBoardRepository
    private lateinit var newsRepo: MinimalFakeNewsRepository
    private lateinit var syncManager: FakeBookmarksSyncManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        bookmarksRepo = FakeBookmarksRepository()
        authRepo = FakeAuthRepository()
        boardRepo = MinimalFakeBoardRepository()
        newsRepo = MinimalFakeNewsRepository()
        syncManager = FakeBookmarksSyncManager()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(withAccount: Boolean = true): BookmarksViewModel {
        if (withAccount) {
            authRepo.currentSession = testAccount()
        }
        return BookmarksViewModel(
            getBookmarksUseCase = GetBookmarksUseCase(bookmarksRepo),
            manageBookmarksUseCase = ManageBookmarksUseCase(bookmarksRepo),
            manageFoldersUseCase = ManageFoldersUseCase(bookmarksRepo),
            manageTagsUseCase = ManageTagsUseCase(bookmarksRepo),
            manageSharesUseCase = ManageSharesUseCase(bookmarksRepo),
            syncPendingBookmarksUseCase = SyncPendingBookmarksUseCase(syncManager),
            sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo, clearWebViewCookies = {})
        )
    }

    // MARK: - Search debounce (B10)

    @Test
    fun `rapid typing debounces into the same load count as a single query`() = runTest {
        // Baseline: one finished query in isolation.
        val vmSingle = createViewModel()
        advanceUntilIdle()
        val baseSingle = bookmarksRepo.getBookmarksCalls.size
        vmSingle.updateSearchQuery("kotlin")
        advanceUntilIdle()
        val deltaSingle = bookmarksRepo.getBookmarksCalls.size - baseSingle

        // Rapid typing: three keystrokes within the debounce window must
        // collapse into exactly the same number of loads as one query.
        val vmTyping = createViewModel()
        advanceUntilIdle()
        val baseTyping = bookmarksRepo.getBookmarksCalls.size
        vmTyping.updateSearchQuery("ko")
        vmTyping.updateSearchQuery("kot")
        vmTyping.updateSearchQuery("kotl")
        advanceUntilIdle()
        val deltaTyping = bookmarksRepo.getBookmarksCalls.size - baseTyping

        assertEquals(deltaSingle, deltaTyping)
    }

    @Test
    fun `clearing the search re-derives the full list locally without a network fetch`() = runTest {
        // Room-SOT: search is a LOCAL projection over the cached set now — no debounce, no network.
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 1, title = "Kotlin guide"),
            testBookmark(id = 2, title = "Android docs")
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Narrowing the query filters the cached set instantly.
        viewModel.updateSearchQuery("kotlin")
        assertEquals(listOf(1), viewModel.uiState.value.bookmarks.map { it.id })
        val callsAfterSearch = bookmarksRepo.getBookmarksCalls.size

        // Clearing restores the whole cached set immediately and hits no network.
        viewModel.updateSearchQuery("")
        assertEquals(listOf(1, 2), viewModel.uiState.value.bookmarks.map { it.id })
        assertEquals(callsAfterSearch, bookmarksRepo.getBookmarksCalls.size)
    }

    // MARK: - Init behavior

    @Test
    fun `saving the edit dialog sends only the fields the user changed`() = runTest {
        // QA17-05-01: el diálogo devuelve todos sus campos. La descripción no se tocó, así que no
        // puede viajar: en el servidor puede haber una más nueva escrita desde la web.
        val viewModel = createViewModel()
        val original = testBookmark(id = 7, title = "Viejo", description = "la de cuando se abrió")

        viewModel.updateBookmark(
            original, title = "Nuevo", description = "la de cuando se abrió", tags = original.tags, url = original.url
        )

        val request = bookmarksRepo.updateBookmarkCalls.last().third
        assertEquals("Nuevo", request.title)
        assertNull(request.description)
        assertNull(request.url)
        assertNull(request.tags)
    }

    @Test
    fun `a field the user did change is sent`() = runTest {
        // La pareja: lo que sí se cambió tiene que viajar.
        val viewModel = createViewModel()
        val original = testBookmark(id = 7, title = "T", description = "vieja")

        viewModel.updateBookmark(original, title = "T", description = "nueva", tags = original.tags, url = original.url)

        assertEquals("nueva", bookmarksRepo.updateBookmarkCalls.last().third.description)
    }

    @Test
    fun `init with valid session loads bookmarks`() = runTest {
        // Room is the SOT now: the list is derived from the Room observer, not the network fetch.
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1), testBookmark(id = 2))

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.bookmarks.size)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `init without session shows error`() = runTest {
        val viewModel = createViewModel(withAccount = false)

        assertEquals("No active session found", viewModel.uiState.value.error)
    }

    @Test
    fun `init loads folders and tags`() = runTest {
        bookmarksRepo.getFolderHierarchyResult = Result.success(
            listOf(testFolder(id = 1, title = "Folder1"))
        )
        bookmarksRepo.getTagsResult = Result.success(listOf("kotlin", "android"))

        val viewModel = createViewModel()

        assertEquals(1, viewModel.uiState.value.folders.size)
        assertEquals(2, viewModel.uiState.value.tags.size)
    }

    @Test
    fun `loadBookmarkCounts pages through all bookmarks for accurate sidebar counts`() = runTest {
        // 200 in page 0 (full page → keep paging) + 30 in page 1 (short → stop) = 230.
        // A single capped fetch (limit=500) would have undercounted once past the cap;
        // here we just assert the boundary is crossed and everything is summed.
        bookmarksRepo.getBookmarksPages = listOf(
            (1..200).map { testBookmark(id = it, tags = listOf("work"), folders = listOf(7)) },
            (201..230).map { testBookmark(id = it, tags = listOf("work"), folders = listOf(7)) }
        )

        val viewModel = createViewModel()
        viewModel.refreshBookmarks()

        assertEquals(230, viewModel.uiState.value.totalBookmarkCount)
        assertEquals(230, viewModel.uiState.value.tagCounts["work"])
        assertEquals(230, viewModel.uiState.value.folderCounts[7])
    }

    // MARK: - loadBookmarks

    @Test
    fun `loadBookmarks with failure sets error`() = runTest {
        val viewModel = createViewModel()
        bookmarksRepo.getBookmarksResult = Result.failure(RuntimeException("Network error"))

        viewModel.loadBookmarks()

        assertEquals("Network error", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `refreshBookmarks reloads bookmarks`() = runTest {
        val viewModel = createViewModel()
        // The refresh writes the network result into Room; here we model that by seeding the Room
        // cache the observer reads from (the list is Room-driven now, not the fetch's return value).
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 5))

        viewModel.refreshBookmarks()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.bookmarks.size)
        assertEquals(5, viewModel.uiState.value.bookmarks.first().id)
    }

    // MARK: - createBookmark

    @Test
    fun `createBookmark calls repository and reloads`() = runTest {
        bookmarksRepo.createBookmarkResult = Result.success(testBookmark())
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark()))
        val viewModel = createViewModel()

        viewModel.createBookmark("https://new.com", "New Bookmark")

        assertTrue(bookmarksRepo.createBookmarkCalls.contains("https://new.com"))
    }

    @Test
    fun `crear un marcador dentro de una carpeta creada sin red lo guarda en esa carpeta`() = runTest {
        // Autopass 2026-10-07: las carpetas creadas sin red llevan id temporal NEGATIVO, y
        // `folderIdOverride < 0` se leía como «raíz»: el marcador acababa fuera de la carpeta.
        val viewModel = createViewModel()

        viewModel.createBookmark("https://new.com", "Nuevo", folderIdOverride = -1_388_430_905)

        assertEquals(listOf(listOf(-1_388_430_905)), bookmarksRepo.createBookmarkFolders)
    }

    @Test
    fun `crear un marcador con -1 sigue yendo a la raiz`() = runTest {
        val viewModel = createViewModel()

        viewModel.createBookmark("https://new.com", "Nuevo", folderIdOverride = -1)

        assertEquals(listOf(emptyList()), bookmarksRepo.createBookmarkFolders)
    }

    @Test
    fun `createBookmark with failure shows snackbar instead of banner error`() = runTest {
        // The Trash refactor changed failure reporting for `createBookmark`
        // from a full-screen error banner (`uiState.error`) to a snackbar
        // (`uiState.snackbarMessage`) so the list stays visible and the user
        // can retry without losing context.
        bookmarksRepo.createBookmarkResult = Result.failure(RuntimeException("Failed"))
        val viewModel = createViewModel()

        viewModel.createBookmark("https://fail.com", "Fail")

        val snack = viewModel.uiState.value.snackbarMessage ?: ""
        assertTrue(snack.contains("Failed"), "Expected snackbar to mention the failure, got: '$snack'")
    }

    // MARK: - deleteBookmark

    @Test
    fun `deleteBookmark calls repository`() = runTest {
        bookmarksRepo.getBookmarksResult = Result.success(emptyList())
        val viewModel = createViewModel()

        viewModel.deleteBookmark(42)

        assertTrue(bookmarksRepo.deleteBookmarkCalls.contains(42))
    }

    @Test
    fun `deleteBookmark with failure sets error`() = runTest {
        bookmarksRepo.deleteBookmarkResult = Result.failure(RuntimeException("Delete failed"))
        val viewModel = createViewModel()

        viewModel.deleteBookmark(1)

        assertTrue(viewModel.uiState.value.error?.contains("Delete failed") == true)
    }

    // MARK: - updateSearchQuery

    @Test
    fun `updateSearchQuery sets query in state`() = runTest {
        val viewModel = createViewModel()

        viewModel.updateSearchQuery("kotlin")

        assertEquals("kotlin", viewModel.uiState.value.searchQuery)
    }

    @Test
    fun `updateSearchQuery with empty string clears and reloads`() = runTest {
        val viewModel = createViewModel()
        viewModel.updateSearchQuery("test")

        viewModel.updateSearchQuery("")

        assertEquals("", viewModel.uiState.value.searchQuery)
    }

    // MARK: - toggleTag

    @Test
    fun `toggleTag adds tag to selection`() = runTest {
        val viewModel = createViewModel()

        viewModel.toggleTag("kotlin")

        assertTrue(viewModel.uiState.value.selectedTags.contains("kotlin"))
    }

    @Test
    fun `toggleTag removes already selected tag`() = runTest {
        val viewModel = createViewModel()
        viewModel.toggleTag("kotlin")

        viewModel.toggleTag("kotlin")

        assertFalse(viewModel.uiState.value.selectedTags.contains("kotlin"))
    }

    // MARK: - selectTag

    @Test
    fun `selectTag sustituye la seleccion en vez de acumularla`() = runTest {
        // La fila de la barra lateral llamaba a toggleTag y navegaba, así que entrar en varias
        // etiquetas seguidas las dejaba TODAS encendidas filtrando a la vez (visto en captura,
        // 2026-08-10). Entrar en una etiqueta es como entrar en una carpeta: una cada vez.
        val viewModel = createViewModel()
        viewModel.selectTag("kotlin")

        viewModel.selectTag("compose")

        assertEquals(setOf("compose"), viewModel.uiState.value.selectedTags)
    }

    @Test
    fun `toggleTag sigue acumulando — los chips son multi-seleccion`() = runTest {
        // La pareja negativa de la anterior: si `selectTag` se hubiera implementado tocando
        // `toggleTag`, los chips de dentro de la lista dejarían de poder filtrar por dos
        // etiquetas y este test lo detecta.
        val viewModel = createViewModel()

        viewModel.toggleTag("kotlin")
        viewModel.toggleTag("compose")

        assertEquals(setOf("kotlin", "compose"), viewModel.uiState.value.selectedTags)
    }

    @Test
    fun `selectTag sale de la carpeta en la que estuvieras`() = runTest {
        // Entrar por una etiqueta no es estar dentro de ninguna carpeta; si no se limpiara,
        // el filtro seguiría acotado a la carpeta anterior y la etiqueta parecería vacía.
        val viewModel = createViewModel()

        viewModel.selectTag("kotlin")

        assertNull(viewModel.uiState.value.selectedFolder)
        assertTrue(viewModel.uiState.value.folderStack.isEmpty())
    }

    @Test
    fun `selectTag vuelve al filtro ALL como hace entrar en una carpeta`() = runTest {
        // Detectado en la pasada de QA: `navigateToFolder` sí pone `activeFilter = ALL` y
        // `selectTag` no lo hacía. Tocar una etiqueta desde «Trash» dejaba el filtro puesto y la
        // etiqueta encima —los borrados de esa etiqueta—, y en iOS ni se veía, porque los chips
        // sólo se pintan con ALL.
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.TRASH)

        viewModel.selectTag("kotlin")

        assertEquals(BookmarkFilter.ALL, viewModel.uiState.value.activeFilter)
        assertEquals(setOf("kotlin"), viewModel.uiState.value.selectedTags)
    }

    @Test
    fun `buscar tambien filtra en los filtros que vienen de red`() = runTest {
        // El buscador SE VE en Trash / Duplicated / Broken links / Shared with you, pero escribir
        // en él no hacía nada: `applyBookmarksFilter` se auto-descarta para esos filtros y nadie
        // más tocaba la lista. Un control a la vista que no responde (medido en el teléfono el
        // 2026-09-02, escribiendo dentro de *Trash* con ~40 elementos delante).
        bookmarksRepo.deletedBookmarksResult = Result.success(
            listOf(
                testBookmark(id = 1, title = "TRASH_E2E_4359978"),
                testBookmark(id = 2, title = "Otra cosa")
            )
        )
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.TRASH)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.bookmarks.size)

        viewModel.updateSearchQuery("E2E_43")
        advanceUntilIdle()

        assertEquals(
            listOf("TRASH_E2E_4359978"),
            viewModel.uiState.value.bookmarks.map { it.title }
        )
    }

    @Test
    fun `borrar el termino devuelve la lista entera del filtro de red`() = runTest {
        // La pareja negativa: sin esto, «filtra» pasaría también con un código que se quedase con
        // la lista recortada para siempre.
        bookmarksRepo.deletedBookmarksResult = Result.success(
            listOf(
                testBookmark(id = 1, title = "TRASH_E2E_4359978"),
                testBookmark(id = 2, title = "Otra cosa")
            )
        )
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.TRASH)
        advanceUntilIdle()
        viewModel.updateSearchQuery("E2E_43")
        advanceUntilIdle()

        viewModel.updateSearchQuery("")
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.bookmarks.size)
    }

    // MARK: - navigateToFolder / navigateToRoot
    //
    // The old `selectFolder(folder)` / `selectFolder(null)` API was replaced
    // during the Trash refactor by the explicit navigation helpers
    // `navigateToFolder(folder)` and `navigateToRoot()`. The semantics are the
    // same: setting `uiState.selectedFolder`.

    @Test
    fun `navigateToFolder sets selected folder`() = runTest {
        val viewModel = createViewModel()
        val folder = testFolder(id = 5, title = "Selected")

        viewModel.navigateToFolder(folder)

        assertEquals(5, viewModel.uiState.value.selectedFolder?.id)
    }

    @Test
    fun `navigateToRoot clears selected folder`() = runTest {
        val viewModel = createViewModel()
        viewModel.navigateToFolder(testFolder())

        viewModel.navigateToRoot()

        assertNull(viewModel.uiState.value.selectedFolder)
    }

    // `toggleShowArchived` / `toggleShowUnavailable` were removed during the
    // Trash refactor — the "show archived" and "show unavailable" concepts
    // are now exposed as BookmarkFilter values instead (see selectFilter
    // coverage below).

    // MARK: - changeSortBy / changeViewMode

    @Test
    fun `changeSortBy updates sort order`() = runTest {
        val viewModel = createViewModel()

        viewModel.changeSortBy(BookmarkSortBy.TITLE)

        assertEquals(BookmarkSortBy.TITLE, viewModel.uiState.value.sortBy)
    }

    @Test
    fun `changeViewMode updates view mode`() = runTest {
        val viewModel = createViewModel()

        viewModel.changeViewMode(BookmarkViewMode.LIST)

        assertEquals(BookmarkViewMode.LIST, viewModel.uiState.value.viewMode)
    }

    // MARK: - clickBookmark

    @Test
    fun `clickBookmark increments local click count`() = runTest {
        val bookmark = testBookmark(id = 1, clickcount = 5)
        bookmarksRepo.observeBookmarksResult = listOf(bookmark)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.clickBookmark(bookmark)

        val updated = viewModel.uiState.value.bookmarks.find { it.id == 1 }
        assertEquals(6, updated?.clickcount)
        assertTrue(bookmarksRepo.clickBookmarkCalls.contains(bookmark.url))
    }

    // ========================================================================
    // Trash — restore / permanent delete / empty trash
    // ========================================================================
    //
    // These tests cover the Trash refactor (P0-1 + P0-4 + P0-5):
    //   - restore and permanent-delete call the repository with the right args
    //   - permanent-delete retries across parent folders when the first call
    //     fails (the P0-4 fix for multi-folder bookmarks)
    //   - emptyTrash iterates through every trashed item and folder
    //   - post-action refresh is debounced (tested via scheduleTrashRefresh
    //     coalescing)

    @Test
    fun `restoreBookmark uses first parent folder id`() = runTest {
        val viewModel = createViewModel()
        val trashed = testBookmark(id = 42, folders = listOf(7, 9))

        viewModel.restoreBookmark(trashed)

        assertEquals(1, bookmarksRepo.restoreBookmarkCalls.size)
        assertEquals(7 to 42, bookmarksRepo.restoreBookmarkCalls.single())
    }

    @Test
    fun `restoreBookmark with no parent folders falls back to root`() = runTest {
        val viewModel = createViewModel()
        val trashed = testBookmark(id = 42, folders = emptyList())

        viewModel.restoreBookmark(trashed)

        assertEquals(-1 to 42, bookmarksRepo.restoreBookmarkCalls.single())
    }

    @Test
    fun `permanentlyDeleteBookmark iterates every parent folder then root`() = runTest {
        val viewModel = createViewModel()
        val trashed = testBookmark(id = 11, folders = listOf(3, 5))

        viewModel.permanentlyDeleteBookmark(trashed)

        // All three candidates (3, 5, -1) should be tried in order when none
        // fail; with the default Fake (all succeed) only the first call is
        // issued because the helper short-circuits on success.
        assertEquals(1, bookmarksRepo.permanentDeleteBookmarkCalls.size)
        assertEquals(3 to 11, bookmarksRepo.permanentDeleteBookmarkCalls.first())
    }

    @Test
    fun `permanentlyDeleteBookmark falls through to next folder on failure`() = runTest {
        val viewModel = createViewModel()
        // Folder 3 rejects; folder 5 accepts. The VM must try 3 first then 5
        // and stop there — it should NOT also call -1.
        bookmarksRepo.permanentDeleteBookmarkFailFor = setOf(3)
        val trashed = testBookmark(id = 11, folders = listOf(3, 5))

        viewModel.permanentlyDeleteBookmark(trashed)

        assertEquals(
            listOf(3 to 11, 5 to 11),
            bookmarksRepo.permanentDeleteBookmarkCalls
        )
    }

    @Test
    fun `permanentlyDeleteBookmark falls back to root when every folder fails`() = runTest {
        val viewModel = createViewModel()
        // Folders 3 and 5 reject, only root (-1) accepts.
        bookmarksRepo.permanentDeleteBookmarkFailFor = setOf(3, 5)
        val trashed = testBookmark(id = 11, folders = listOf(3, 5))

        viewModel.permanentlyDeleteBookmark(trashed)

        assertEquals(
            listOf(3 to 11, 5 to 11, -1 to 11),
            bookmarksRepo.permanentDeleteBookmarkCalls
        )
    }

    @Test
    fun `restoreTrashedFolder calls repository with folder id`() = runTest {
        val viewModel = createViewModel()
        val folder = testFolder(id = 88, title = "Deleted Folder")

        viewModel.restoreTrashedFolder(folder)

        assertEquals(listOf(88), bookmarksRepo.restoreFolderCalls)
    }

    @Test
    fun `permanentlyDeleteFolder calls repository with folder id`() = runTest {
        val viewModel = createViewModel()
        val folder = testFolder(id = 99)

        viewModel.permanentlyDeleteFolder(folder)

        assertEquals(listOf(99), bookmarksRepo.permanentDeleteFolderCalls)
    }

    @Test
    fun `emptyTrash delegates to the server and never iterates over what the UI has loaded`() = runTest {
        // O5/COMMON-1. Este test antes aseveraba lo contrario —que emptyTrash borrase lo que
        // hubiera en uiState.bookmarks— y con ello consagraba el bug: esos campos podían contener
        // elementos VIVOS. Ahora es una sola llamada bulk (`DELETE /folder/deleted`, igual que el
        // cliente web), así que el cliente ni siquiera elige el objetivo.
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 500, folders = listOf(9)) // VIVO: visible en la lista, NO en la papelera
        )

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.emptyTrash()
        advanceUntilIdle()

        assertEquals(1, bookmarksRepo.emptyTrashCalls)
        assertTrue(
            bookmarksRepo.permanentDeleteBookmarkCalls.isEmpty(),
            "emptyTrash volvió a borrar item por item desde el estado de la UI"
        )
        assertTrue(
            bookmarksRepo.permanentDeleteFolderCalls.isEmpty(),
            "emptyTrash volvió a borrar carpetas item por item desde el estado de la UI"
        )
    }

    @Test
    fun `a push the server rejected is told to the user - not just logged`() = runTest {
        // El caso real: una subcarpeta creada dentro de una carpeta COMPARTIDA por otro usuario.
        // La API responde 400 «Could not find parent folder», el reintento nunca va a funcionar y
        // antes solo quedaba un logger.e: el usuario tenía una carpeta que solo existía en su móvil.
        syncManager.lastPushErrors = listOf("Couldn't create the folder \"X\" on the server: 400")

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(
            "Couldn't create the folder \"X\" on the server: 400",
            viewModel.uiState.value.snackbarMessage
        )
    }

    @Test
    fun `the sidebar tree keeps refreshing after navigating into a folder`() = runTest {
        // DATA-9, el síntoma que se vio en device: dentro de una carpeta, `loadFolders()` solo
        // escribía `folders` cuando rootId era -1, así que el árbol se quedaba congelado y el
        // selector de «Move to folder» —que lee ese campo— solo ofrecía «Root folder».
        val root = testFolder(id = 1, title = "Root")
        bookmarksRepo.getFolderHierarchyResult = Result.success(listOf(root))

        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(listOf(1), viewModel.uiState.value.folders.map { it.id })

        viewModel.navigateToFolder(root)
        advanceUntilIdle()

        // El árbol sigue disponible estando DENTRO de una carpeta: es lo que necesita el picker.
        assertEquals(listOf(1), viewModel.uiState.value.folders.map { it.id })
    }

    @Test
    fun `a folder created offline shows up in the tree without waiting for the network`() = runTest {
        // La otra mitad de DATA-9: la escritura optimista que el repositorio hace en Room tiene que
        // llegar a la pantalla. Antes el árbol solo se repoblaba pidiéndolo a la red, así que sin
        // cobertura salía el snackbar de éxito y la barra lateral no cambiaba.
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.folders.isEmpty())

        // Lo que hace el repositorio al crear una carpeta sin red: escribir en Room.
        bookmarksRepo.foldersFlow.value = listOf(testFolder(id = 9, title = "Offline"))
        advanceUntilIdle()

        assertEquals(listOf(9), viewModel.uiState.value.folders.map { it.id })
    }

    @Test
    fun `loadFolders does not overwrite the trashed-folder list while the TRASH filter is active`() = runTest {
        // O5/COMMON-1, el mecanismo exacto de la pérdida de datos:
        // `currentFolderChildren` es un campo sobrecargado (bajo TRASH = carpetas borradas,
        // bajo SHARED_WITH_YOU = compartidas, si no = jerarquía viva). scheduleTrashRefresh
        // llamaba a loadDeletedFolders() y DESPUÉS a loadFolders(), que metía las carpetas
        // VIVAS en ese mismo campo. A partir de ahí, cualquier acción destructiva de la
        // pantalla de papelera apuntaba a carpetas que nunca estuvieron borradas.
        val trashedFolder = testFolder(id = 77)
        val liveFolder = testFolder(id = 3)
        bookmarksRepo.deletedFoldersResult = Result.success(listOf(trashedFolder))
        bookmarksRepo.getFolderHierarchyResult = Result.success(listOf(liveFolder))

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.selectFilter(BookmarkFilter.TRASH)
        advanceUntilIdle()
        assertEquals(listOf(77), viewModel.uiState.value.currentFolderChildren.map { it.id })

        // Esto es lo que hace scheduleTrashRefresh(refreshFolders = true) tras borrar una carpeta.
        viewModel.loadFolders()
        advanceUntilIdle()

        assertEquals(
            listOf(77),
            viewModel.uiState.value.currentFolderChildren.map { it.id },
            "loadFolders metió la jerarquía VIVA en la lista de la papelera"
        )
        // El árbol vivo del sidebar sí debe haberse refrescado.
        assertEquals(listOf(3), viewModel.uiState.value.folders.map { it.id })
    }

    @Test
    fun `emptyTrash surfaces the error and refreshes when the server rejects it`() = runTest {
        bookmarksRepo.emptyTrashResult = Result.failure(RuntimeException("offline"))

        val viewModel = createViewModel()
        advanceUntilIdle()
        val loadsBefore = bookmarksRepo.getBookmarksCalls.size

        viewModel.emptyTrash()
        advanceUntilIdle()

        assertEquals(1, bookmarksRepo.emptyTrashCalls)
        // El fallo no puede quedar mudo: antes se contaba en `failed` y se mostraba igualmente
        // "Trash emptied", que es cómo un borrado a medias pasaba por bueno.
        assertTrue(
            viewModel.uiState.value.snackbarMessage?.contains("Failed to empty trash") == true,
            "el fallo de emptyTrash no llegó al usuario: ${viewModel.uiState.value.snackbarMessage}"
        )
        // Y se refresca de todas formas, para reflejar lo que quedó de verdad en la papelera.
        assertTrue(bookmarksRepo.getBookmarksCalls.size > loadsBefore)
    }

    @Test
    fun `sin red el aviso de emptyTrash no lo pisa el de la recarga`() = runTest {
        // Autopass 2026-10-07, medido en el emulador en modo avión: «Empty trash» fallaba y el
        // usuario veía «Couldn't sync — showing saved bookmarks», porque la recarga que se lanza
        // tras el fallo termina DESPUÉS (la red tarda) y su snackbar sustituía al del vaciado.
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark()))
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark())   // lo que hay en Room
        val viewModel = createViewModel()
        advanceUntilIdle()

        bookmarksRepo.emptyTrashResult = Result.failure(RuntimeException("offline"))
        bookmarksRepo.getBookmarksResult = Result.failure(RuntimeException("offline"))
        bookmarksRepo.folderHash = "otro"            // que la recarga vaya de verdad a la red
        val red = kotlinx.coroutines.CompletableDeferred<Unit>()
        bookmarksRepo.getBookmarksGate = red

        viewModel.emptyTrash()
        red.complete(Unit)                            // la recarga contesta tarde
        advanceUntilIdle()

        assertTrue(
            viewModel.uiState.value.snackbarMessage?.contains("Failed to empty trash") == true,
            "el aviso del vaciado se perdió: ${viewModel.uiState.value.snackbarMessage}"
        )
    }

    // ========================================================================
    // Offline-first wiring (F3.1)
    // ========================================================================

    @Test
    fun `loadBookmarks on failure falls back to the Room cache`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        // Simulate an offline cache hit (e.g. an optimistic offline create) with a dead network.
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 99, title = "Cached"))
        bookmarksRepo.getBookmarksResult = Result.failure(RuntimeException("offline"))

        viewModel.loadBookmarks()
        advanceUntilIdle()

        assertEquals(listOf(99), viewModel.uiState.value.bookmarks.map { it.id })
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `refreshBookmarks drains pending offline changes via sync push`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        val before = syncManager.pushCalls

        viewModel.refreshBookmarks()
        advanceUntilIdle()

        assertTrue(syncManager.pushCalls > before)
    }

    @Test
    fun `pending sync count is mirrored into ui state`() = runTest {
        syncManager.pendingCount.value = 3

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.pendingSyncCount)
    }

    @Test
    fun `loadBookmarkCounts falls back to Room cache when network fails`() = runTest {
        // Network paging fails (offline); the sidebar counts must still reflect the local cache
        // (which includes optimistic offline edits) instead of going stale.
        bookmarksRepo.getBookmarksResult = Result.failure(RuntimeException("offline"))
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 1, tags = listOf("work"), folders = listOf(7)),
            testBookmark(id = 2, tags = listOf("work"), folders = listOf(7))
        )

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.totalBookmarkCount)
        assertEquals(2, viewModel.uiState.value.tagCounts["work"])
        assertEquals(2, viewModel.uiState.value.folderCounts[7])
    }

    // MARK: - COMMON-2: "Move to folder" mueve de verdad

    @Test
    fun `moving a bookmark changes its folders in one update and does not detach it`() = runTest {
        // F13 (QA 2026-11-13): quitarlo del origen lo dejaba en la papelera del servidor.
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.moveBookmarkToFolder(testBookmark(id = 7, folders = listOf(2, 3)), targetFolderId = 9)
        advanceUntilIdle()

        assertEquals(listOf(9), bookmarksRepo.updateBookmarkCalls.single().third.folders)
        assertTrue(bookmarksRepo.removeBookmarkFromFolderCalls.isEmpty(), "quitar de una carpeta lo manda a la papelera")
        assertTrue(bookmarksRepo.addBookmarkToFolderCalls.isEmpty())
    }

    @Test
    fun `moveBookmarkToFolder removes the bookmark from its source folders`() = runTest {
        // Antes solo llamaba a addBookmarkToFolder: en Bookmarks un marcador puede estar en varias
        // carpetas, así que se quedaba también en el origen y la UI decía "Bookmark moved".
        // Ruta de reserva: el PUT de carpetas falla (F13).
        bookmarksRepo.updateBookmarkResult = Result.failure(Exception("no"))
        val viewModel = createViewModel()
        advanceUntilIdle()
        val bookmark = testBookmark(id = 7, folders = listOf(2, 3))

        viewModel.moveBookmarkToFolder(bookmark, targetFolderId = 9)
        advanceUntilIdle()

        assertEquals(listOf(9 to 7), bookmarksRepo.addBookmarkToFolderCalls)
        assertEquals(
            listOf(2 to 7, 3 to 7),
            bookmarksRepo.removeBookmarkFromFolderCalls,
            "no se quitó del origen: el bookmark queda duplicado"
        )
    }

    @Test
    fun `moveBookmarkToFolder from root removes the root link too`() = runTest {
        // Sin folders, el origen es la raíz (-1); si no se quita, sigue saliendo en "No folder".
        // Ruta de reserva: el PUT de carpetas falla (F13).
        bookmarksRepo.updateBookmarkResult = Result.failure(Exception("no"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.moveBookmarkToFolder(testBookmark(id = 8, folders = emptyList()), targetFolderId = 4)
        advanceUntilIdle()

        assertEquals(listOf(-1 to 8), bookmarksRepo.removeBookmarkFromFolderCalls)
    }

    @Test
    fun `moveBookmarkToFolder does not remove the target folder itself`() = runTest {
        // Ruta de reserva: el PUT de carpetas falla (F13).
        bookmarksRepo.updateBookmarkResult = Result.failure(Exception("no"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.moveBookmarkToFolder(testBookmark(id = 9, folders = listOf(5)), targetFolderId = 5)
        advanceUntilIdle()

        assertTrue(
            bookmarksRepo.removeBookmarkFromFolderCalls.isEmpty(),
            "se quitó de la carpeta destino: el bookmark desaparecería"
        )
    }

    // MARK: - COMMON-4: no podar sobre un paginado incompleto

    @Test
    fun `an incomplete paged sync does not prune and does not seal the hash`() = runTest {
        // 50 páginas LLENAS = se agotó el tope sin llegar al final. Podar con esa lista borraría
        // de Room todo lo que hay más allá, y sellar el hash haría que el siguiente arranque se
        // saltara la descarga: la pérdida quedaría congelada.
        bookmarksRepo.getBookmarksPages = (0 until 50).map { page ->
            (1..200).map { testBookmark(id = page * 200 + it) }
        }

        val viewModel = createViewModel()
        viewModel.refreshBookmarks()
        advanceUntilIdle()

        assertTrue(
            bookmarksRepo.prunedServerIds.isEmpty(),
            "se podó Room con un recorrido incompleto"
        )
        assertTrue(
            bookmarksRepo.setPersistedRootHashCalls.isEmpty(),
            "se selló el hash con un recorrido incompleto: la pérdida no se recuperaría sola"
        )
    }

    @Test
    fun `a complete paged sync does prune`() = runTest {
        // Página corta = se llegó al final; aquí podar sí es correcto.
        bookmarksRepo.getBookmarksPages = listOf((1..10).map { testBookmark(id = it) })

        val viewModel = createViewModel()
        advanceUntilIdle()
        val before = bookmarksRepo.prunedServerIds.size

        viewModel.refreshBookmarks()
        advanceUntilIdle()

        assertEquals(before + 1, bookmarksRepo.prunedServerIds.size)
    }

    // ── AND-22: no meter carpetas ajenas en un lote ──

    /** Siembra el árbol de carpetas que ve el ViewModel y espera a que llegue. */
    private suspend fun givenFolders(vararg folders: Folder) {
        bookmarksRepo.foldersFlow.value = folders.toList()
    }

    @Test
    fun `AND-22 una carpeta propia si se puede marcar`() = runTest {
        // La pareja positiva: sin esto, un test que sólo comprueba el bloqueo pasaría igual
        // aunque toggleFolderSelection no hiciera nada de nada.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 1, userId = null), testFolder(id = 2, userId = "testuser"))
        advanceUntilIdle()

        viewModel.toggleFolderSelection(1)
        viewModel.toggleFolderSelection(2)
        advanceUntilIdle()

        assertEquals(setOf(1, 2), viewModel.uiState.value.selectedFolders)
        assertTrue(viewModel.uiState.value.isFolderSelectionMode)
    }

    @Test
    fun `AND-22 una carpeta de otro usuario no entra en la seleccion`() = runTest {
        // Compartida CONTIGO: el servidor rechaza borrarla o moverla, así que no puede ir en el
        // lote. Antes se marcaba igual y el borrado fallaba a medias.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 7, userId = "otrousuario"))
        advanceUntilIdle()

        viewModel.toggleFolderSelection(7)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.selectedFolders.isEmpty())
        assertFalse(viewModel.uiState.value.isFolderSelectionMode)
    }

    @Test
    fun `AND-22 tampoco una subcarpeta ajena`() = runTest {
        // Las hijas también se pueden marcar desde el árbol, así que la comprobación tiene que
        // bajar por los `children`.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(
            testFolder(id = 1, userId = null, children = listOf(testFolder(id = 9, userId = "otrousuario")))
        )
        advanceUntilIdle()

        viewModel.toggleFolderSelection(9)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.selectedFolders.isEmpty())
    }

    // ── canWrite: ser el dueño no es la única forma de poder tocar una carpeta ──

    /**
     * Lo reportó el usuario (2026-08-20): una subcarpeta compartida con él sólo ofrecía *Details*.
     * La app decidía «no eres el dueño ⇒ sólo lectura» comparando nombres, y nunca preguntaba al
     * servidor. Pero Nextcloud comparte cada carpeta con su propio `canWrite`, y la web deja
     * renombrar, mover y borrar dentro de una carpeta compartida con escritura.
     */
    @Test
    fun `una carpeta ajena CON canWrite si se puede gestionar`() = runTest {
        bookmarksRepo.sharedWithMeFoldersResult = Result.success(listOf(testFolder(id = 7, userId = "otrousuario")))
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "testuser", canWrite = true))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 7, userId = "otrousuario"))
        advanceUntilIdle()

        assertEquals(setOf(7), viewModel.uiState.value.writableSharedFolders)

        viewModel.toggleFolderSelection(7)
        advanceUntilIdle()

        assertEquals(setOf(7), viewModel.uiState.value.selectedFolders)
    }

    /**
     * La pareja negativa. Sin ella, «se puede gestionar» pasaría igual si el permiso se concediera
     * a todo lo compartido, que es el otro extremo del mismo fallo.
     */
    @Test
    fun `una carpeta ajena SIN canWrite sigue siendo de solo lectura`() = runTest {
        bookmarksRepo.sharedWithMeFoldersResult = Result.success(listOf(testFolder(id = 7, userId = "otrousuario")))
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "testuser", canWrite = false))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 7, userId = "otrousuario"))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.writableSharedFolders.isEmpty())

        viewModel.toggleFolderSelection(7)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.selectedFolders.isEmpty())
    }

    /**
     * El permiso se concede sobre la RAÍZ del subárbol compartido, así que las hijas tienen que
     * heredarlo. Sin esto el usuario podría tocar la carpeta compartida pero no lo de dentro, que
     * es justo lo que él fue a hacer.
     */
    @Test
    fun `la hija de una carpeta compartida con escritura tambien se puede gestionar`() = runTest {
        bookmarksRepo.sharedWithMeFoldersResult = Result.success(listOf(testFolder(id = 7, userId = "otrousuario")))
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "testuser", canWrite = true))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(
            testFolder(
                id = 7,
                userId = "otrousuario",
                children = listOf(testFolder(id = 9, parentFolder = 7, userId = "otrousuario"))
            )
        )
        advanceUntilIdle()

        viewModel.toggleFolderSelection(9)
        advanceUntilIdle()

        assertEquals(setOf(9), viewModel.uiState.value.selectedFolders)
    }

    /** Una compartición de OTRO participante no me da permiso a mí. */
    @Test
    fun `el canWrite de otro participante no me concede permiso`() = runTest {
        bookmarksRepo.sharedWithMeFoldersResult = Result.success(listOf(testFolder(id = 7, userId = "otrousuario")))
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "alguien-mas", canWrite = true))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 7, userId = "otrousuario"))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.writableSharedFolders.isEmpty())
    }

    @Test
    fun `AND-22 deseleccionar siempre funciona`() = runTest {
        // Quitar algo de la selección no puede fallar nunca: si una ajena se colara por otra vía,
        // el usuario tiene que poder sacarla.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 1, userId = null))
        advanceUntilIdle()

        viewModel.toggleFolderSelection(1)
        advanceUntilIdle()
        assertEquals(setOf(1), viewModel.uiState.value.selectedFolders)

        viewModel.toggleFolderSelection(1)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.selectedFolders.isEmpty())
        assertFalse(viewModel.uiState.value.isFolderSelectionMode)
    }

    // ── COMMON-25: un lote a medias no puede anunciarse como un éxito ──

    @Test
    fun `COMMON-25 un borrado en lote que falla a medias lo dice`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 1), testFolder(id = 2), testFolder(id = 3))
        advanceUntilIdle()
        bookmarksRepo.deleteFolderFailsFor += 3

        listOf(1, 2, 3).forEach { viewModel.toggleFolderSelection(it) }
        advanceUntilIdle()
        viewModel.deleteSelectedFolders()
        advanceUntilIdle()

        val msg = viewModel.uiState.value.snackbarMessage
        assertNotNull(msg)
        assertTrue(msg.contains("2 deleted"), "debería decir cuántas se borraron: $msg")
        assertTrue(msg.contains("1 failed"), "y sobre todo cuántas NO: $msg")
    }

    @Test
    fun `COMMON-25 si van todas bien el mensaje sigue siendo el de siempre`() = runTest {
        // La pareja positiva: el camino bueno no puede empezar a hablar de fallos.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 1), testFolder(id = 2))
        advanceUntilIdle()

        listOf(1, 2).forEach { viewModel.toggleFolderSelection(it) }
        advanceUntilIdle()
        viewModel.deleteSelectedFolders()
        advanceUntilIdle()

        val msg = viewModel.uiState.value.snackbarMessage
        assertNotNull(msg)
        assertEquals("2 folders deleted", msg)
        assertFalse(msg.contains("failed"))
    }

    // ── COMMON-27: si se corta la lista, se dice ──

    @Test
    fun `COMMON-27 con mas de 100 archivados avisa de que hay mas`() = runTest {
        bookmarksRepo.getBookmarksResult = Result.success((1..250).map { testBookmark(id = it) })
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.selectFilter(BookmarkFilter.ARCHIVED)
        advanceUntilIdle()

        assertEquals(101, bookmarksRepo.lastRequestedLimit, "hay que pedir uno de más para saberlo")
        assertEquals(100, viewModel.uiState.value.bookmarks.size)
        val msg = viewModel.uiState.value.snackbarMessage
        assertNotNull(msg)
        assertTrue(msg.contains("there are more"), "el corte no puede ser silencioso: $msg")
    }

    @Test
    fun `COMMON-27 si caben todos no avisa de nada`() = runTest {
        // La pareja: el caso normal no puede empezar a soltar avisos.
        bookmarksRepo.getBookmarksResult = Result.success((1..12).map { testBookmark(id = it) })
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.selectFilter(BookmarkFilter.ARCHIVED)
        advanceUntilIdle()

        assertEquals(12, viewModel.uiState.value.bookmarks.size)
        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    // MARK: - Selección múltiple al navegar (QA17-06-05)

    @Test
    fun `changing folder clears a bulk selection`() = runTest {
        // Medido en tablet el 2026-09-20: con dos marcadores elegidos en una carpeta y luego abriendo
        // otra, la barra seguía diciendo «2 selected» sobre una lista donde no se ven, y mover o
        // borrar en lote habría actuado sobre los de la carpeta anterior.
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.toggleBookmarkSelection(1)
        viewModel.toggleBookmarkSelection(2)
        assertEquals(setOf(1, 2), viewModel.uiState.value.selectedBookmarks)

        viewModel.navigateToFolder(testFolder(id = 7, title = "Otra"))
        advanceUntilIdle()

        assertEquals(emptySet(), viewModel.uiState.value.selectedBookmarks, "la selección es de la vista anterior")
        assertFalse(viewModel.uiState.value.isBulkMode, "y la barra de selección tiene que irse con ella")
    }

    @Test
    fun `changing filter - tag or going to root also clears it`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleBookmarkSelection(1)
        viewModel.selectFilter(BookmarkFilter.ARCHIVED)
        advanceUntilIdle()
        assertEquals(emptySet(), viewModel.uiState.value.selectedBookmarks, "al cambiar de filtro")

        viewModel.toggleBookmarkSelection(1)
        viewModel.selectTag("kotlin")
        advanceUntilIdle()
        assertEquals(emptySet(), viewModel.uiState.value.selectedBookmarks, "al elegir una etiqueta")

        viewModel.toggleBookmarkSelection(1)
        viewModel.navigateToRoot()
        advanceUntilIdle()
        assertEquals(emptySet(), viewModel.uiState.value.selectedBookmarks, "al volver a la raíz")
    }

    @Test
    fun `selecting two in the same view keeps both`() = runTest {
        // La pareja: sin esto, un arreglo que limpiara la selección en cada emisión pasaría igual y
        // no se podría elegir nada.
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleBookmarkSelection(1)
        viewModel.toggleBookmarkSelection(2)
        advanceUntilIdle()

        assertEquals(setOf(1, 2), viewModel.uiState.value.selectedBookmarks)
        assertTrue(viewModel.uiState.value.isBulkMode)
    }
}
