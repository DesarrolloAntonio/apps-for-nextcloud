package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.news.GetNewsItemsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsFeedsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsItemsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.NewsPreferencesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.SyncNewsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class NewsViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: MinimalFakeBoardRepository
    private lateinit var newsRepo: FakeNewsRepository
    private lateinit var prefsRepo: FakeNewsPreferencesRepository
    private lateinit var syncManager: FakeNewsSyncManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        boardRepo = MinimalFakeBoardRepository()
        newsRepo = FakeNewsRepository()
        prefsRepo = FakeNewsPreferencesRepository()
        syncManager = FakeNewsSyncManager()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Creates a ViewModel with all use case dependencies wired to fakes.
     * By default, no session is set — call setupSession() before creating ViewModel
     * for tests that need an active account.
     */
    private fun createViewModel(): NewsViewModel {
        val sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo, clearWebViewCookies = {})
        val getNewsItemsUseCase = GetNewsItemsUseCase(newsRepo)
        val manageNewsItemsUseCase = ManageNewsItemsUseCase(newsRepo)
        val manageNewsFeedsUseCase = ManageNewsFeedsUseCase(newsRepo)
        val manageNewsFoldersUseCase = ManageNewsFoldersUseCase(newsRepo)
        val syncNewsUseCase = SyncNewsUseCase(newsRepo)
        val newsPreferencesUseCase = NewsPreferencesUseCase(prefsRepo)

        return NewsViewModel(
            getNewsItemsUseCase = getNewsItemsUseCase,
            manageNewsItemsUseCase = manageNewsItemsUseCase,
            manageNewsFeedsUseCase = manageNewsFeedsUseCase,
            manageNewsFoldersUseCase = manageNewsFoldersUseCase,
            syncNewsUseCase = syncNewsUseCase,
            sessionUseCase = sessionUseCase,
            newsPreferencesUseCase = newsPreferencesUseCase,
            newsSyncManager = syncManager
        )
    }

    /**
     * Sets up a valid session and pre-populates feeds to avoid
     * triggering the initial sync path (which is a separate concern).
     */
    private fun setupSession() {
        val account = testAccount()
        authRepo.currentSession = account
        // Pre-populate feeds so init doesn't trigger performInitialSync
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1, title = "Feed 1"))
    }

    // MARK: - Init

    @Test
    fun `init with no session sets error`() = runTest {
        authRepo.currentSession = null

        val viewModel = createViewModel()

        assertEquals("No active session found", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `init with valid session loads data and completes`() = runTest {
        setupSession()

        val viewModel = createViewModel()

        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.feeds.isNotEmpty())
    }

    @Test
    fun `init with valid session and sync failure still shows cached data`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1, title = "Cached Feed"))
        syncManager.fullSyncResult = Result.failure(Exception("Network error"))

        val viewModel = createViewModel()

        // Even if sync fails, cached data should be visible
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(1, viewModel.uiState.value.feeds.size)
    }

    // MARK: - SelectFeed

    @Test
    fun `selectFeed updates selectedFeed and clears folder`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val feed = testNewsFeed(id = 1, title = "Feed 1")
        viewModel.onAction(NewsUiAction.SelectFeed(feed))

        assertEquals(feed, viewModel.uiState.value.selectedFeed)
        assertNull(viewModel.uiState.value.selectedFolder)
        assertNull(viewModel.uiState.value.selectedItem)
    }

    // MARK: - SelectFolder

    @Test
    fun `selectFolder updates selectedFolder and clears feed`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val folder = testNewsFolder(id = 1, name = "My Folder")
        viewModel.onAction(NewsUiAction.SelectFolder(folder))

        assertEquals(folder, viewModel.uiState.value.selectedFolder)
        assertNull(viewModel.uiState.value.selectedFeed)
        assertNull(viewModel.uiState.value.selectedItem)
    }

    // MARK: - SelectItem

    @Test
    fun `selectItem sets selectedItem`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val item = testNewsItem(id = 10, title = "Article", unread = true)
        viewModel.onAction(NewsUiAction.SelectItem(item))

        assertEquals(item, viewModel.uiState.value.selectedItem)
    }

    @Test
    fun `the open article keeps its full body when a global list re-emits its cut row`() = runTest {
        // QA17-02-03: desde Starred, Unread, All o una búsqueda las listas traen el cuerpo cortado
        // a 500 caracteres. El artículo abierto se completaba con el cuerpo entero, pero la
        // siguiente emisión de la lista lo pisaba con la fila cortada: 20.676 caracteres en Room y
        // tres líneas en pantalla (medido en el emulador).
        setupSession()
        val completo = testNewsItem(id = 10, unread = false, starred = true, body = "x".repeat(2_000))
        val cortado = completo.copy(body = "x".repeat(500))
        newsRepo.fullItems[10] = completo
        newsRepo.itemsFlow.value = listOf(cortado)
        val viewModel = createViewModel()
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.STARRED))
        viewModel.onAction(NewsUiAction.SelectItem(cortado))
        advanceUntilIdle()

        newsRepo.itemsFlow.value = listOf(cortado.copy(starred = false)) // p. ej. quitar la estrella

        advanceUntilIdle()
        val abierto = viewModel.uiState.value.selectedItem
        assertEquals(2_000, abierto?.body?.length)
        // La pareja: lo que sí cambia en la lista (leído, estrella) tiene que seguir llegando.
        assertFalse(abierto!!.starred)
    }

    @Test
    fun `selectItem marks unread item as read`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val item = testNewsItem(id = 10, unread = true)
        viewModel.onAction(NewsUiAction.SelectItem(item))

        // markReadOnOpen defaults to true → should have called markItemRead
        // (through toggleItemRead with isCurrentlyRead=false)
        assertTrue(newsRepo.markItemReadCalls.contains(10L))
    }

    @Test
    fun `selectItem does not mark read when markReadOnOpen is disabled`() = runTest {
        setupSession()
        prefsRepo.setMarkReadOnOpen(false)
        val viewModel = createViewModel()

        val item = testNewsItem(id = 10, unread = true)
        viewModel.onAction(NewsUiAction.SelectItem(item))

        // Selection still happens, but the read state must not change (A6)
        assertEquals(item, viewModel.uiState.value.selectedItem)
        assertFalse(newsRepo.markItemReadCalls.contains(10L))
    }

    @Test
    fun `selectItem does not mark already read item`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val item = testNewsItem(id = 10, unread = false)
        viewModel.onAction(NewsUiAction.SelectItem(item))

        // Should NOT have called markItemRead
        assertFalse(newsRepo.markItemReadCalls.contains(10L))
    }

    // MARK: - ClearSelection

    @Test
    fun `clearSelection clears all selection state`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val feed = testNewsFeed(id = 1)
        viewModel.onAction(NewsUiAction.SelectFeed(feed))
        viewModel.onAction(NewsUiAction.SelectItem(testNewsItem(id = 1, unread = false)))

        viewModel.onAction(NewsUiAction.ClearSelection)

        assertNull(viewModel.uiState.value.selectedFeed)
        assertNull(viewModel.uiState.value.selectedFolder)
        assertNull(viewModel.uiState.value.selectedItem)
    }

    // MARK: - ToggleItemRead

    @Test
    fun `toggleItemRead with unread item calls markItemRead`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 5, isCurrentlyRead = false))

        assertTrue(newsRepo.markItemReadCalls.contains(5L))
    }

    @Test
    fun `toggleItemRead with read item calls markItemUnread`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 5, isCurrentlyRead = true))

        assertTrue(newsRepo.markItemUnreadCalls.contains(5L))
    }

    @Test
    fun `toggleItemRead failure sets error`() = runTest {
        setupSession()
        newsRepo.markItemReadResult = Result.failure(Exception("Network error"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 5, isCurrentlyRead = false))

        assertEquals("Failed to update item: Network error", viewModel.uiState.value.error)
    }

    // MARK: - ToggleItemStarred

    @Test
    fun `toggleItemStarred with unstarred item calls markItemStarred`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 5, isCurrentlyStarred = false))

        assertTrue(newsRepo.markItemStarredCalls.contains(5L))
    }

    @Test
    fun `toggleItemStarred with starred item calls markItemUnstarred`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 5, isCurrentlyStarred = true))

        assertTrue(newsRepo.markItemUnstarredCalls.contains(5L))
    }

    @Test
    fun `starring the open article updates it even if Room does not re-emit it`() = runTest {
        // Desde Unread el artículo abierto sale de la consulta al marcarse leído: la estrella sólo
        // puede llegar a `selectedItem` desde el propio toggle.
        setupSession()
        val viewModel = createViewModel()
        viewModel.onAction(NewsUiAction.SelectItem(testNewsItem(id = 7, unread = false, starred = false)))

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 7, isCurrentlyStarred = false))
        assertTrue(viewModel.uiState.value.selectedItem!!.starred)

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 7, isCurrentlyStarred = true))
        assertFalse(viewModel.uiState.value.selectedItem!!.starred)
        assertTrue(newsRepo.markItemUnstarredCalls.contains(7L))
    }

    @Test
    fun `a star or read change is pushed to the server shortly after - in one batch`() = runTest {
        // F4 (QA 2026-11-13): leído y destacado sólo quedaban en Room hasta la siguiente
        // sincronización; el otro dispositivo no veía la estrella (más de 30 s, medido).
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        val antes = syncManager.pushPendingCalls.size

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 7, isCurrentlyStarred = false))
        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 8, isCurrentlyRead = false))
        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 9, isCurrentlyRead = false))
        advanceUntilIdle()

        assertEquals(antes + 1, syncManager.pushPendingCalls.size, "una subida para la ráfaga entera")
    }

    @Test
    fun `nothing is pushed before the batching delay has passed`() = runTest {
        // La pareja: sin espera, cada artículo leído bajando por la lista sería una petición.
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        val antes = syncManager.pushPendingCalls.size

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 7, isCurrentlyStarred = false))
        advanceTimeBy(500)

        assertEquals(antes, syncManager.pushPendingCalls.size)
    }

    @Test
    fun `toggleItemStarred adds sticky id when unstarring in starred filter`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        // Set filter to STARRED
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.STARRED))

        // Unstar an item (isCurrentlyStarred = true → toggle to unstarred)
        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 42, isCurrentlyStarred = true))

        // Item should be in sticky set so it remains visible
        assertTrue(viewModel.uiState.value.stickyStarredIds.contains(42L))
    }

    // MARK: - MarkAllRead

    @Test
    fun `markAllRead calls use case`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkAllRead(newestItemId = 100))

        assertTrue(newsRepo.markAllItemsReadCalls.contains(100L))
    }

    @Test
    fun `markAllRead triggers push pending changes`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkAllRead(newestItemId = 100))

        // Should have pushed pending changes after marking all read
        assertTrue(syncManager.pushPendingCalls.size > 0)
    }

    // MARK: - MarkFeedRead

    @Test
    fun `markFeedRead calls use case with correct parameters`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkFeedRead(feedId = 5, newestItemId = 200))

        assertTrue(newsRepo.markFeedReadCalls.contains(5L to 200L))
    }

    // MARK: - MarkFolderRead

    @Test
    fun `markFolderRead marks only that folder and never the whole account`() = runTest {
        // IOS-9: la rama de carpeta caía en markAllRead, que corta por id sobre TODA la cuenta.
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkFolderRead(folderId = 7, newestItemId = 200))

        assertTrue(newsRepo.markFolderReadCalls.contains(7L to 200L))
        assertTrue(newsRepo.markAllItemsReadCalls.isEmpty())
    }

    // MARK: - MarkItemsRead (QA-A4-01)

    @Test
    fun `marcar leidos en Starred toca SOLO esos articulos - nunca la cuenta entera`() = runTest {
        // QA-A4-01. En *Starred* (y con una búsqueda puesta) no hay feed ni carpeta, así que la
        // pantalla caía en `MarkAllRead`, que es `unread = 1 AND id <= :newest` sobre TODA la
        // cuenta —mientras el diálogo prometía «every article in "Starred"»—. No se puede deshacer.
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkItemsRead(listOf(11L, 12L, 13L)))

        assertEquals(listOf(11L, 12L, 13L), newsRepo.marcadosPorId)
        assertTrue(newsRepo.markAllItemsReadCalls.isEmpty(), "la cuenta entera no se toca")
    }

    @Test
    fun `sin articulos que marcar no se llama a nadie`() = runTest {
        // La pareja negativa: una lista vacía no debe convertirse en «márcalo todo».
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkItemsRead(emptyList()))

        assertTrue(newsRepo.marcadosPorId.isEmpty())
        assertTrue(newsRepo.markAllItemsReadCalls.isEmpty())
    }

    // MARK: - Filtro ALL global (QA-A4-05)

    @Test
    fun `con la lista abierta - el filtro All ensena articulos`() = runTest {
        // QA-A4-05: sin feed ni carpeta, «All» caía en la rama de «no hay nada que observar» y la
        // lista se quedaba VACÍA: la pantalla decía «No articles yet» con «2001 unread» en la
        // cabecera (medido en el emulador el 2026-09-12).
        setupSession()
        newsRepo.itemsFlow.value = listOf(testNewsItem(id = 10, title = "Article", unread = true))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.SetArticlesPaneVisible(true))
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.ALL))

        assertTrue(viewModel.uiState.value.items.isNotEmpty(), "con la lista abierta hay artículos")
    }

    @Test
    fun `en la pantalla de feeds - All no carga la cuenta entera`() = runTest {
        // La pareja negativa: la pantalla de entrada sólo enseña feeds, y cargar todos los
        // artículos —con su cuerpo— para no pintarlos es tirar memoria (el aviso S10: 9.470
        // artículos y ~50 MB de cuerpos en la cuenta real).
        setupSession()
        newsRepo.itemsFlow.value = listOf(testNewsItem(id = 10, title = "Article", unread = true))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.SetArticlesPaneVisible(false))
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.ALL))

        assertTrue(viewModel.uiState.value.items.isEmpty())
    }

    // MARK: - Avisos (QA-A13-03)

    @Test
    fun `el aviso no repite el prefijo que ya trae la excepcion`() = runTest {
        // Medido en el emulador: al añadir un feed con una URL que no existe salía
        // «Failed to create feed: Failed to create feed: 404 Not Found».
        setupSession()
        newsRepo.createFeedResult = Result.failure(IllegalStateException("Failed to create feed: 404 Not Found"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed("https://no-existe.example.com/rss", null))

        assertEquals("Failed to create feed: 404 Not Found", viewModel.uiState.value.error)
    }

    @Test
    fun `si la excepcion no trae el prefijo - se le pone`() = runTest {
        // La pareja negativa: quitar el prefijo a secas dejaría avisos sin contexto («404»).
        setupSession()
        newsRepo.createFeedResult = Result.failure(IllegalStateException("404 Not Found"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed("https://no-existe.example.com/rss", null))

        assertEquals("Failed to create feed: 404 Not Found", viewModel.uiState.value.error)
    }

    // MARK: - UpdateSearchQuery

    @Test
    fun `updateSearchQuery updates search query in state`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.UpdateSearchQuery("kotlin"))

        assertEquals("kotlin", viewModel.uiState.value.searchQuery)
    }

    // MARK: - UpdateFilter

    @Test
    fun `updateFilter updates filter and clears selection`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        // First select a feed
        viewModel.onAction(NewsUiAction.SelectFeed(testNewsFeed(id = 1)))

        // Then apply filter
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))

        assertEquals(NewsFilter.UNREAD, viewModel.uiState.value.currentFilter)
        assertNull(viewModel.uiState.value.selectedFeed)
        assertNull(viewModel.uiState.value.selectedFolder)
    }

    // MARK: - CreateFeed

    @Test
    fun `createFeed success does not set error`() = runTest {
        setupSession()
        newsRepo.createFeedResult = Result.success(testNewsFeed(id = 10, title = "New Feed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed(url = "https://example.com/feed", folderId = null))

        assertNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `createFeed failure sets error`() = runTest {
        setupSession()
        newsRepo.createFeedResult = Result.failure(Exception("Invalid feed URL"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed(url = "invalid", folderId = null))

        assertEquals("Failed to create feed: Invalid feed URL", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    // MARK: - DeleteFeed

    @Test
    fun `deleteFeed success clears selection when deleting selected feed`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val feed = testNewsFeed(id = 5)
        viewModel.onAction(NewsUiAction.SelectFeed(feed))
        assertEquals(5L, viewModel.uiState.value.selectedFeed?.id)

        viewModel.onAction(NewsUiAction.DeleteFeed(feedId = 5))

        assertNull(viewModel.uiState.value.selectedFeed)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `deleteFeed failure sets error`() = runTest {
        setupSession()
        newsRepo.deleteFeedResult = Result.failure(Exception("Cannot delete"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.DeleteFeed(feedId = 1))

        assertEquals("Failed to delete feed: Cannot delete", viewModel.uiState.value.error)
    }

    // MARK: - RenameFeed

    @Test
    fun `renameFeed failure sets error`() = runTest {
        setupSession()
        newsRepo.renameFeedResult = Result.failure(Exception("Rename failed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.RenameFeed(feedId = 1, newTitle = "New Name"))

        assertEquals("Failed to rename feed: Rename failed", viewModel.uiState.value.error)
    }

    // MARK: - MoveFeed

    @Test
    fun `moveFeed manda el feed a la carpeta pedida`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MoveFeed(feedId = 7, folderId = 3))

        assertEquals(7L to 3L, newsRepo.lastMoveFeed)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `moveFeed con folderId null lo saca a la raiz`() = runTest {
        // La pareja del anterior: sin esto, «se mueve» pasaría igual con un código que ignorase el
        // null y dejase el feed donde estaba.
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MoveFeed(feedId = 7, folderId = null))

        assertEquals(7L to null, newsRepo.lastMoveFeed)
    }

    @Test
    fun `moveFeed failure sets error`() = runTest {
        setupSession()
        newsRepo.moveFeedResult = Result.failure(Exception("Move failed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MoveFeed(feedId = 1, folderId = 2))

        assertEquals("Failed to move feed: Move failed", viewModel.uiState.value.error)
    }

    // MARK: - CreateFolder

    @Test
    fun `createFolder success does not set error`() = runTest {
        setupSession()
        newsRepo.createFolderResult = Result.success(testNewsFolder(id = 10, name = "New Folder"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFolder(name = "New Folder"))

        assertNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `createFolder failure sets error`() = runTest {
        setupSession()
        newsRepo.createFolderResult = Result.failure(Exception("Folder exists"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFolder(name = "Duplicate"))

        assertEquals("Failed to create folder: Folder exists", viewModel.uiState.value.error)
    }

    // MARK: - DeleteFolder

    @Test
    fun `deleteFolder success clears selection when deleting selected folder`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val folder = testNewsFolder(id = 3)
        viewModel.onAction(NewsUiAction.SelectFolder(folder))
        assertEquals(3L, viewModel.uiState.value.selectedFolder?.id)

        viewModel.onAction(NewsUiAction.DeleteFolder(folderId = 3))

        assertNull(viewModel.uiState.value.selectedFolder)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `deleteFolder failure sets error`() = runTest {
        setupSession()
        newsRepo.deleteFolderResult = Result.failure(Exception("Cannot delete"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.DeleteFolder(folderId = 1))

        assertEquals("Failed to delete folder: Cannot delete", viewModel.uiState.value.error)
    }

    // MARK: - RenameFolder

    @Test
    fun `renameFolder failure sets error`() = runTest {
        setupSession()
        newsRepo.renameFolderResult = Result.failure(Exception("Rename failed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.RenameFolder(folderId = 1, newName = "New Name"))

        assertEquals("Failed to rename folder: Rename failed", viewModel.uiState.value.error)
    }

    // MARK: - ClearError

    @Test
    fun `clearError clears error state`() = runTest {
        setupSession()
        newsRepo.createFeedResult = Result.failure(Exception("Some error"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed(url = "bad", folderId = null))
        assertNotNull(viewModel.uiState.value.error)

        viewModel.onAction(NewsUiAction.ClearError)

        assertNull(viewModel.uiState.value.error)
    }

    // MARK: - SyncPendingChanges

    @Test
    fun `syncPendingChanges success clears syncing state`() = runTest {
        setupSession()
        syncManager.pushPendingResult = Result.success(5)
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.SyncPendingChanges)
        // AND-759: el indicador se queda un mínimo visible, así que hay que dejar correr
        // el reloj virtual; si no, `isSyncing` sigue en true al llegar aquí.
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSyncing)
    }

    @Test
    fun `syncPendingChanges failure sets error`() = runTest {
        setupSession()
        syncManager.pushPendingResult = Result.failure(Exception("Sync failed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.SyncPendingChanges)
        advanceUntilIdle()

        assertEquals("Sync failed: Sync failed", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isSyncing)
    }

    // MARK: - Refresh

    @Test
    fun `refresh performs full sync`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        // Clear calls from init
        syncManager.fullSyncCalls.clear()

        viewModel.onAction(NewsUiAction.Refresh)

        assertTrue(syncManager.fullSyncCalls.isNotEmpty())
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun `refresh with articles already stored completes a first sync that was cut`() = runTest {
        // QA17-02-06: con feeds guardados la primera sincronización no se repetía nunca, y si se
        // había cortado la cuenta se quedaba con lo que llegó (400 de 4.653 artículos, medido).
        setupSession()
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1))
        newsRepo.itemsFlow.value = listOf(testNewsItem(id = 10))
        val viewModel = createViewModel()
        advanceUntilIdle()
        newsRepo.fetchOlderItemsCalls = 0

        viewModel.onAction(NewsUiAction.Refresh)
        advanceUntilIdle()

        assertEquals(1, newsRepo.fetchOlderItemsCalls)
    }

    @Test
    fun `refresh failure sets error`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        // Now make sync fail
        syncManager.fullSyncResult = Result.failure(Exception("No network"))

        viewModel.onAction(NewsUiAction.Refresh)

        assertEquals("Failed to sync: No network", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    // MARK: - AutoSelectFirstUnreadFeed

    @Test
    fun `autoSelectFirstUnreadFeed selects feed with unread articles`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        val feedWithUnread = testNewsFeed(id = 1, title = "Has Unread", unreadCount = 3)
        val feedNoUnread = testNewsFeed(id = 2, title = "All Read", unreadCount = 0)
        newsRepo.feedsFlow.value = listOf(feedNoUnread, feedWithUnread)

        val viewModel = createViewModel()
        // Init-time auto-select isn't guaranteed: the sync fold can run before
        // the Room observers deliver the first feeds emission (on devices the
        // adaptive screen retries the auto-select once loading ends). Flush the
        // observers and assert the explicit-call contract instead.
        advanceUntilIdle()

        val result = viewModel.autoSelectFirstUnreadFeed()

        assertEquals(feedWithUnread, result)
        assertEquals(feedWithUnread, viewModel.uiState.value.selectedFeed)
    }

    @Test
    fun `autoSelectFirstUnreadFeed does not override existing selection`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        // Manually select a feed
        val selectedFeed = testNewsFeed(id = 99, title = "Manual Selection", unreadCount = 0)
        viewModel.onAction(NewsUiAction.SelectFeed(selectedFeed))

        // Auto-select should not override
        val result = viewModel.autoSelectFirstUnreadFeed()

        assertEquals(selectedFeed, viewModel.uiState.value.selectedFeed)
        assertEquals(selectedFeed, result)
    }

    // MARK: - UpdateSettings

    @Test
    fun `updateSettings updates ui state`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val newSettings = viewModel.uiState.value.settings.copy(
            showThumbnails = false,
            dimReadArticles = false
        )
        viewModel.onAction(NewsUiAction.UpdateSettings(newSettings))

        assertFalse(viewModel.uiState.value.settings.showThumbnails)
        assertFalse(viewModel.uiState.value.settings.dimReadArticles)
    }

    // MARK: - PendingSyncCount

    @Test
    fun `pending sync count is observed from sync manager`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        syncManager.pendingSyncCountFlow.value = 7

        assertEquals(7, viewModel.uiState.value.pendingSyncCount)
    }

    // MARK: - No session guard

    @Test
    fun `actions with no session do not crash`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        // These should all be no-ops without crashing
        viewModel.onAction(NewsUiAction.Refresh)
        viewModel.onAction(NewsUiAction.ToggleItemRead(1, false))
        viewModel.onAction(NewsUiAction.ToggleItemStarred(1, false))
        viewModel.onAction(NewsUiAction.MarkAllRead(1))
        viewModel.onAction(NewsUiAction.CreateFeed("url", null))
        viewModel.onAction(NewsUiAction.DeleteFeed(1))
        viewModel.onAction(NewsUiAction.CreateFolder("name"))
        viewModel.onAction(NewsUiAction.SyncPendingChanges)

        // Should not crash — just verify we get here
        assertNotNull(viewModel.uiState.value)
    }

    // ── COMMON-31: «ocultar carpetas vacías» tiene que sobrevivir al reinicio ──

    @Test
    fun `COMMON-31 activar ocultar carpetas vacias lo persiste`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val settings = viewModel.uiState.value.settings
        viewModel.onAction(NewsUiAction.UpdateSettings(settings.copy(hideEmptyFolders = true)))
        advanceUntilIdle()

        assertEquals(listOf(true), prefsRepo.setHideEmptyFoldersCalls)
        assertTrue(viewModel.uiState.value.settings.hideEmptyFolders)
    }

    @Test
    fun `COMMON-31 al arrancar se lee lo que estaba guardado`() = runTest {
        // La otra mitad: sin esto, guardarlo no serviría de nada porque al abrir la app
        // se volvía a construir el ajuste con el valor por defecto.
        setupSession()
        prefsRepo.setHideEmptyFolders(true)

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertTrue(
            viewModel.uiState.value.settings.hideEmptyFolders,
            "el ajuste guardado tiene que aparecer ya activado al arrancar"
        )
    }

    // MARK: - AND-727 · el botón de sync se quedaba visible

    @Test
    fun `AND-727 el indicador sigue girando mientras quede un push en vuelo`() = runTest {
        // La tarjeta: «marcas como leídos un feed grande y cambias a otro mientras sincroniza, se
        // queda el botón sync visible». Cambiar de feed lanza un push silencioso; cambiar OTRA VEZ
        // lanza un segundo que se encuentra el cerrojo cogido y vuelve en el acto sin subir nada.
        // Con `isSyncing` de booleano, ese segundo camino apagaba el indicador de los dos: rueda
        // parada, cola llena y el botón plantado en pantalla.
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val gate = CompletableDeferred<Unit>()
        syncManager.pushGate = gate

        viewModel.onAction(NewsUiAction.SelectFeed(testNewsFeed(id = 2, title = "Feed 2")))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isSyncing, "el push silencioso debería estar en vuelo")

        // Segundo cambio de feed a mitad: este se rinde y termina enseguida.
        viewModel.onAction(NewsUiAction.SelectFeed(testNewsFeed(id = 3, title = "Feed 3")))
        advanceUntilIdle()
        assertTrue(
            viewModel.uiState.value.isSyncing,
            "el que se rinde no puede apagar el indicador: el primero sigue subiendo"
        )

        // Se abre la puerta: ahora sí termina el que quedaba y el indicador se apaga.
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(
            viewModel.uiState.value.isSyncing,
            "al terminar todos los pushes el indicador tiene que apagarse"
        )
    }

    @Test
    fun `AND-727 el toque del usuario espera al push de fondo en vez de rendirse`() = runTest {
        // El contrapunto del anterior: sin `waitForInFlight`, el `tryLock` del SyncManager devolvía
        // `success(0)` en el acto y el toque no subía nada. Con la bandera, el toque hace cola.
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        syncManager.pushPendingCalls.clear()
        syncManager.pushPendingWaitFlags.clear()

        viewModel.onAction(NewsUiAction.SelectFeed(testNewsFeed(id = 2, title = "Feed 2")))
        advanceUntilIdle()
        viewModel.onAction(NewsUiAction.SyncPendingChanges)
        advanceUntilIdle()

        assertEquals(
            listOf(false, true),
            syncManager.pushPendingWaitFlags,
            "el push de fondo puede rendirse; el del usuario tiene que esperar"
        )
    }

    // MARK: - Filtro «solo sin leer»

    /**
     * QA iPad 2026-08-13 (Antonio): con el filtro «solo sin leer», al volver del detalle de un
     * artículo la lista se iba al principio.
     *
     * La causa está aquí, no en el scroll: el artículo se marca como leído al abrirlo y la consulta
     * de Room —que sólo devuelve lo no leído— reemitía sin él, así que **la lista encogía bajo el
     * dedo**. Ahora se repone en memoria, marcado como leído.
     */
    @Test
    fun `con el filtro sin leer - un articulo que se lee sigue en la lista`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        newsRepo.unreadItemsFlow.value = listOf(
            testNewsItem(id = 1, unread = true),
            testNewsItem(id = 2, unread = true)
        )

        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.items.size, "de partida se ven los dos sin leer")

        // Abrir el artículo 1 lo marca como leído: la consulta de no-leídos deja de devolverlo.
        newsRepo.unreadItemsFlow.value = listOf(testNewsItem(id = 2, unread = true))
        advanceUntilIdle()

        val items = viewModel.uiState.value.items
        assertEquals(
            listOf(2L, 1L),
            items.map { it.id },
            "el que se acaba de leer sigue en su sitio, y en su orden por fecha"
        )
        assertEquals(false, items.first { it.id == 1L }.unread, "y se ve como leído, no como nuevo")
    }

    /**
     * La pareja: sin esto, «que no se caiga de la lista» lo cumpliría igual una lista que no suelta
     * nada nunca. Lo repuesto dura la sesión de lectura, no más.
     */
    @Test
    fun `al refrescar - los articulos ya leidos se sueltan`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        newsRepo.unreadItemsFlow.value = listOf(
            testNewsItem(id = 1, unread = true),
            testNewsItem(id = 2, unread = true)
        )
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))
        advanceUntilIdle()
        newsRepo.unreadItemsFlow.value = listOf(testNewsItem(id = 2, unread = true))
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.items.size, "sigue repuesto antes de refrescar")

        viewModel.onAction(NewsUiAction.Refresh)
        advanceUntilIdle()

        assertEquals(
            listOf(2L),
            viewModel.uiState.value.items.map { it.id },
            "tras refrescar sólo queda lo que de verdad está sin leer"
        )
    }
}
