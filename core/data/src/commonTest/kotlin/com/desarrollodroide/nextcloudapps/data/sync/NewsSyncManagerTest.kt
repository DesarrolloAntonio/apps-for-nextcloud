package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.dao.FeedUnreadCount
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.model.response.news.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NewsSyncManagerTest {

    private lateinit var fakeNewsApi: FakeNewsApi
    private lateinit var fakeItemDao: FakeNewsItemDao
    private lateinit var fakeFeedDao: FakeNewsFeedDao
    private lateinit var fakeFolderDao: FakeNewsFolderDao
    private lateinit var syncManager: NewsSyncManager

    private val testAccountId = "test-account-id"

    @BeforeTest
    fun setup() {
        fakeNewsApi = FakeNewsApi()
        fakeItemDao = FakeNewsItemDao()
        fakeFeedDao = FakeNewsFeedDao()
        fakeFolderDao = FakeNewsFolderDao()
        syncManager = NewsSyncManager(
            newsApi = fakeNewsApi,
            newsItemDao = fakeItemDao,
            newsFeedDao = fakeFeedDao,
            newsFolderDao = fakeFolderDao
        )
    }

    // ==================== DATA-32: favoritos por identidad ====================

    private fun starredDto(id: Long) = NewsItemResponseDTO(items = listOf()).let { _ ->
        NewsItemDTO(id = id, guid = "g$id", guidHash = "h$id", feedId = 1, starred = true)
    }

    /** El servidor dice tener [starredCount] favoritos y devuelve [serverIds] al pedir la lista. */
    private fun givenServerStarred(serverIds: List<Long>, starredCount: Int = serverIds.size) {
        // Sin lastModified el pull se corta antes de reconciliar nada.
        fakeItemDao.maxLastModified = 1_000L
        fakeNewsApi.feedsResponse = NewsFeedResponseDTO(feeds = emptyList(), starredCount = starredCount)
        fakeNewsApi.starredItemsResponse = NewsItemResponseDTO(items = serverIds.map { starredDto(it) })
    }

    @Test
    fun `DATA-32 solo pierde la estrella lo que el servidor ya no tiene`() = runTest {
        // El usuario quitó el favorito al 7 desde la web. Los otros dos siguen siendo suyos.
        fakeItemDao.localStarredIds = listOf(7L, 8L, 9L)
        givenServerStarred(listOf(8L, 9L))

        syncManager.pullUpdates(testAccountId)

        assertEquals(expected = listOf(7L), actual = fakeItemDao.unstarred)
    }

    @Test
    fun `DATA-32 no des-favoritea por antiguedad`() = runTest {
        // Mismo desajuste de conteo (3 local vs 2 servidor) pero el que sobra es el MÁS NUEVO.
        // La versión vieja recortaba por fecha y se llevaba por delante el 1, que es de los buenos.
        fakeItemDao.localStarredIds = listOf(1L, 2L, 99L) // getStarredSyncedItemIds va de más antiguo a más nuevo
        givenServerStarred(listOf(1L, 2L))

        syncManager.pullUpdates(testAccountId)

        assertEquals(expected = listOf(99L), actual = fakeItemDao.unstarred)
    }

    @Test
    fun `DATA-32 si la lista de favoritos no se puede leer no se toca nada`() = runTest {
        fakeItemDao.localStarredIds = listOf(1L, 2L, 3L)
        fakeItemDao.maxLastModified = 1_000L
        fakeNewsApi.feedsResponse = NewsFeedResponseDTO(feeds = emptyList(), starredCount = 1)
        fakeNewsApi.starredItemsResponse = null // la petición revienta

        syncManager.pullUpdates(testAccountId)

        assertTrue(fakeItemDao.unstarred.isEmpty(), "sin datos no se puede decidir; los favoritos son del usuario")
    }

    @Test
    fun `DATA-32 una respuesta parcial no vacia la lista de favoritos`() = runTest {
        // El servidor dice 5 pero sólo manda 2: paginación, corte, lo que sea. Fiarse borraría 3.
        fakeItemDao.localStarredIds = listOf(1L, 2L, 3L, 4L, 5L, 6L)
        givenServerStarred(serverIds = listOf(1L, 2L), starredCount = 5)

        syncManager.pullUpdates(testAccountId)

        assertTrue(fakeItemDao.unstarred.isEmpty())
    }

    @Test
    fun `DATA-32 si los conteos cuadran ni se pregunta`() = runTest {
        fakeItemDao.localStarredIds = listOf(1L, 2L)
        givenServerStarred(listOf(1L, 2L))

        syncManager.pullUpdates(testAccountId)

        assertEquals(expected = 0, actual = fakeNewsApi.getStarredItemsCalls, "una petición de más en cada pull")
        assertTrue(fakeItemDao.unstarred.isEmpty())
    }

    // ==================== Push Tests ====================

    @Test
    fun `el push no pisa un cambio hecho mientras subia`() = runTest {
        // DATA-15: entre leer los pendientes, llamar al servidor y marcar SYNCED hay una ventana.
        // Si el usuario vuelve a tocar el artículo ahí dentro, el marcado a ciegas se llevaba su
        // cambio nuevo por delante: nunca subía y al siguiente pull el servidor lo revertía.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1).copy(readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )

        syncManager.pushPendingChanges(testAccountId)

        // Se marca con guardia, no a ciegas: sólo pasa a SYNCED si sigue en PENDING_READ.
        assertTrue(
            fakeItemDao.syncedGuarded.any { (ids, expected) ->
                ids == listOf(1L) && expected == NewsReadSyncStatus.PENDING_READ
            },
            "el marcado a SYNCED tiene que ir condicionado al estado que se subió"
        )
    }

    @Test
    fun `DATA-31 un articulo con leido Y estrella pendientes sube las dos cosas`() = runTest {
        // El caso normal de un lector de RSS: le das a la estrella y lo lees. Con una sola columna
        // `syncStatus`, el segundo gesto machacaba al primero y la estrella no subía jamás.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(
                id = 1,
                readSyncStatus = NewsReadSyncStatus.PENDING_READ,
                starSyncStatus = NewsStarSyncStatus.PENDING_STAR
            )
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(expected = listOf(1L), actual = fakeNewsApi.markedReadIds)
        assertEquals(expected = listOf(1L), actual = fakeNewsApi.markedStarredIds, "la estrella no se subía")
    }

    @Test
    fun `DATA-31 subir el leido no marca sincronizada la estrella pendiente`() = runTest {
        // La pareja negativa: cada eje se marca SYNCED por su cuenta. Si el push del favorito
        // fallara, no puede quedar dado por bueno porque el del leído sí funcionó.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(
                id = 1,
                readSyncStatus = NewsReadSyncStatus.PENDING_READ,
                starSyncStatus = NewsStarSyncStatus.PENDING_STAR
            )
        )

        syncManager.pushPendingChanges(testAccountId)

        assertTrue(
            fakeItemDao.syncedGuarded.any { (ids, expected) -> ids == listOf(1L) && expected == NewsReadSyncStatus.PENDING_READ },
            "falta el compare-and-set del eje de lectura"
        )
        assertTrue(
            fakeItemDao.syncedGuarded.any { (ids, expected) -> ids == listOf(1L) && expected == NewsStarSyncStatus.PENDING_STAR },
            "falta el compare-and-set del eje de favoritos"
        )
    }

    @Test
    fun `DATA-65 lo que entra en la cola mientras se sube tambien se sube`() = runTest {
        // El caso del usuario: marcas como leído un feed grande (tarda) y cambias de feed. Los
        // artículos que se marcan mientras la petición vuela entran DESPUÉS de la foto de
        // pendientes, y el intento de subirlos se encuentra el cerrojo cogido y se va sin hacer
        // nada. Antes se quedaban ahí para siempre y el botón de sincronizar no se apagaba.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        // Cuando el servidor acepta la primera tanda, aparece la segunda: es lo que hace la
        // marca-como-leído que seguía corriendo por detrás.
        fakeNewsApi.onMarkRead = {
            if (fakeItemDao.pendingSyncItems.none { it.id == 2L }) {
                fakeItemDao.pendingSyncItems = fakeItemDao.pendingSyncItems +
                    createTestItemEntity(id = 2, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
            }
        }

        val result = syncManager.pushPendingChanges(testAccountId)

        assertEquals(2, result.getOrNull(), "la fila que llegó tarde también cuenta")
        assertEquals(listOf(1L, 2L), fakeNewsApi.markedReadIds, "la segunda tanda no llegó a subir")
        assertTrue(
            fakeItemDao.getPendingSyncItems(testAccountId).isEmpty(),
            "queda cola pendiente: el botón de sincronizar se quedaría encendido"
        )
    }

    @Test
    fun `DATA-65 el drenado no gira sin fin si una fila no llega a marcarse`() = runTest {
        // La red de seguridad. Si el compare-and-set de DATA-15 deja la fila pendiente —el usuario
        // la tocó mientras volaba la petición—, esa fila sale en cada foto. Sin tope, el bucle no
        // termina nunca y el push se queda colgado con el cerrojo cogido.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        // El usuario la vuelve a tocar mientras vuela la petición, así que el compare-and-set no
        // aplica y la fila se queda pendiente vuelta tras vuelta.
        fakeItemDao.casNeverApplies = true

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(
            NewsSyncManager.MAX_PUSH_ROUNDS,
            fakeNewsApi.markReadCalls,
            "tiene que parar en el tope, ni antes ni después"
        )
    }

    @Test
    fun pushPendingChanges_noPending_returnsZero() = runTest {
        val result = syncManager.pushPendingChanges(testAccountId)
        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrNull())
    }

    @Test
    fun pushPendingChanges_pendingRead_callsApiAndMarksSync() = runTest {
        // Given: items pending read sync
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ),
            createTestItemEntity(id = 2, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )

        // When
        val result = syncManager.pushPendingChanges(testAccountId)

        // Then
        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull())
        assertEquals(listOf(1L, 2L), fakeNewsApi.markedReadIds)
        assertEquals(listOf(1L, 2L), fakeItemDao.syncStatusUpdatedIds)
    }

    @Test
    fun pushPendingChanges_pendingUnread_callsApiAndMarksSync() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 3, readSyncStatus = NewsReadSyncStatus.PENDING_UNREAD)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())
        assertEquals(listOf(3L), fakeNewsApi.markedUnreadIds)
    }

    @Test
    fun pushPendingChanges_pendingStar_callsApiAndMarksSync() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 4, starSyncStatus = NewsStarSyncStatus.PENDING_STAR)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())
        assertEquals(listOf(4L), fakeNewsApi.markedStarredIds)
    }

    @Test
    fun pushPendingChanges_pendingUnstar_callsApiAndMarksSync() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 5, starSyncStatus = NewsStarSyncStatus.PENDING_UNSTAR)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull())
        assertEquals(listOf(5L), fakeNewsApi.markedUnstarredIds)
    }

    @Test
    fun pushPendingChanges_mixedPending_pushesAll() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ),
            createTestItemEntity(id = 2, readSyncStatus = NewsReadSyncStatus.PENDING_UNREAD),
            createTestItemEntity(id = 3, starSyncStatus = NewsStarSyncStatus.PENDING_STAR),
            createTestItemEntity(id = 4, starSyncStatus = NewsStarSyncStatus.PENDING_UNSTAR)
        )

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(4, result.getOrNull())
    }

    // ==================== AND-727: el toque del usuario no se rinde ====================

    @Test
    fun pushPendingChanges_waitForInFlight_esperaAlPushEnVuelo() = runTest {
        // Con el push de fondo dentro del API, un segundo push sin la bandera se rinde en el acto
        // (`tryLock`) y devuelve success(0): el usuario tocaba el botón y no subía nada, así que la
        // cola seguía llena y el botón se quedaba visible. Con `waitForInFlight` hace cola.
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        val gate = CompletableDeferred<Unit>()
        fakeNewsApi.markReadGate = gate

        val inFlight = async { syncManager.pushPendingChanges(testAccountId) }
        runCurrent()

        val givesUp = async { syncManager.pushPendingChanges(testAccountId) }
        runCurrent()
        assertTrue(
            givesUp.isCompleted,
            "el push de fondo se encuentra el cerrojo y vuelve sin hacer nada"
        )
        assertEquals(0, givesUp.await().getOrNull())

        val waits = async { syncManager.pushPendingChanges(testAccountId, waitForInFlight = true) }
        runCurrent()
        assertFalse(
            waits.isCompleted,
            "el push del usuario tiene que esperar su turno, no rendirse"
        )

        fakeNewsApi.markReadGate = null
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(inFlight.await().isSuccess)
        assertTrue(waits.await().isSuccess, "y al final se ejecuta de verdad")
    }

    @Test
    fun pushPendingChanges_apiFails_returnsFailure() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        fakeNewsApi.shouldFail = true

        val result = syncManager.pushPendingChanges(testAccountId)

        assertTrue(result.isFailure)
    }

    // ==================== Pull Tests ====================

    @Test
    fun pullUpdates_noLastModified_skipsItemPull() = runTest {
        fakeItemDao.maxLastModified = null

        val result = syncManager.pullUpdates(testAccountId)

        assertTrue(result.isSuccess)
        // Should not have called getUpdatedItems
        assertEquals(0, fakeNewsApi.getUpdatedItemsCallCount)
    }

    @Test
    fun pullUpdates_withLastModified_pullsDelta() = runTest {
        fakeItemDao.maxLastModified = 1000L
        fakeNewsApi.updatedItemsResponse = NewsItemResponseDTO(
            items = listOf(
                createTestItemDTO(id = 10, lastModified = 2000L)
            )
        )

        val result = syncManager.pullUpdates(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, fakeNewsApi.getUpdatedItemsCallCount)
        assertEquals(1, fakeItemDao.upsertedItems.size)
    }

    @Test
    fun pullUpdates_refreshesFeedsAndFolders() = runTest {
        fakeItemDao.maxLastModified = 1000L
        fakeNewsApi.feedsResponse = NewsFeedResponseDTO(
            feeds = listOf(createTestFeedDTO(id = 1))
        )
        fakeNewsApi.foldersResponse = NewsFolderResponseDTO(
            folders = listOf(createTestFolderDTO(id = 1))
        )

        val result = syncManager.pullUpdates(testAccountId)

        assertTrue(result.isSuccess)
        assertEquals(1, fakeFeedDao.upsertedFeeds.size)
        assertEquals(1, fakeFolderDao.upsertedFolders.size)
    }

    // ==================== Full Sync Tests ====================

    @Test
    fun performFullSync_pushThenPull() = runTest {
        // Pending changes to push
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        fakeItemDao.maxLastModified = 1000L

        val result = syncManager.performFullSync(testAccountId)

        assertTrue(result.isSuccess)
        // Verify push happened
        assertEquals(listOf(1L), fakeNewsApi.markedReadIds)
        // Verify pull happened
        assertEquals(1, fakeNewsApi.getUpdatedItemsCallCount)
    }

    @Test
    fun performFullSync_pushFails_stillPulls() = runTest {
        fakeItemDao.pendingSyncItems = listOf(
            createTestItemEntity(id = 1, readSyncStatus = NewsReadSyncStatus.PENDING_READ)
        )
        fakeItemDao.maxLastModified = 1000L
        fakeNewsApi.shouldFailOnMarkRead = true

        val result = syncManager.performFullSync(testAccountId)

        // Pull should still succeed even if push failed
        assertTrue(result.isSuccess)
        assertEquals(1, fakeNewsApi.getUpdatedItemsCallCount)
    }

    // ==================== Test Helpers ====================

    private fun createTestItemEntity(
        id: Long,
        readSyncStatus: NewsReadSyncStatus = NewsReadSyncStatus.SYNCED,
        starSyncStatus: NewsStarSyncStatus = NewsStarSyncStatus.SYNCED
    ) = NewsItemEntity(
        id = id,
        guid = "guid-$id",
        guidHash = "hash-$id",
        url = "https://example.com/$id",
        title = "Item $id",
        author = "Author",
        pubDate = 1000L,
        body = "<p>Body</p>",
        enclosureMime = null,
        enclosureLink = null,
        mediaThumbnail = null,
        mediaDescription = null,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = 1000L,
        fingerprint = "fp-$id",
        rtl = false,
        accountId = testAccountId,
        readSyncStatus = readSyncStatus,
        starSyncStatus = starSyncStatus
    )

    private fun createTestItemDTO(id: Long, lastModified: Long = 1000L) = NewsItemDTO(
        id = id,
        guid = "guid-$id",
        guidHash = "hash-$id",
        url = "https://example.com/$id",
        title = "Item $id",
        author = "Author",
        pubDate = 1000L,
        body = "<p>Body</p>",
        enclosureMime = null,
        enclosureLink = null,
        mediaThumbnail = null,
        mediaDescription = null,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = lastModified,
        fingerprint = "fp-$id",
        rtl = false
    )

    private fun createTestFeedDTO(id: Long) = NewsFeedDTO(
        id = id,
        url = "https://feed.example.com/$id",
        title = "Feed $id",
        faviconLink = null,
        added = 1000L,
        folderId = null,
        unreadCount = 5,
        ordering = 0,
        link = null,
        pinned = false,
        updateErrorCount = 0,
        lastUpdateError = null
    )

    private fun createTestFolderDTO(id: Long) = NewsFolderDTO(
        id = id,
        name = "Folder $id"
    )
}

// ==================== Fake Implementations ====================

class FakeNewsApi : NewsApi {
    var shouldFail = false
    var shouldFailOnMarkRead = false
    var getUpdatedItemsCallCount = 0
    var markedReadIds = mutableListOf<Long>()
    var markedUnreadIds = mutableListOf<Long>()
    var markedStarredIds = mutableListOf<Long>()
    var markedUnstarredIds = mutableListOf<Long>()
    var updatedItemsResponse = NewsItemResponseDTO(items = emptyList())
    var feedsResponse = NewsFeedResponseDTO(feeds = emptyList())
    var foldersResponse = NewsFolderResponseDTO(folders = emptyList())

    override suspend fun getFolders() = foldersResponse
    override suspend fun createFolder(name: String) = NewsFolderResponseDTO(folders = emptyList())
    override suspend fun deleteFolder(folderId: Long) {}
    override suspend fun renameFolder(folderId: Long, name: String) {}
    override suspend fun markFolderRead(folderId: Long, newestItemId: Long) {}
    override suspend fun getFeeds() = feedsResponse
    override suspend fun createFeed(url: String, folderId: Long?) = NewsFeedResponseDTO(feeds = emptyList())
    override suspend fun deleteFeed(feedId: Long) {}
    override suspend fun moveFeed(feedId: Long, folderId: Long?) {}
    override suspend fun renameFeed(feedId: Long, feedTitle: String) {}
    override suspend fun markFeedRead(feedId: Long, newestItemId: Long) {}
    /** DATA-32: la lista real de favoritos del servidor (`type = 2`). `null` = la petición falla. */
    var starredItemsResponse: NewsItemResponseDTO? = NewsItemResponseDTO(items = emptyList())
    var getStarredItemsCalls = 0
    override suspend fun getItems(batchSize: Int, offset: Long, type: Int, id: Long, getRead: Boolean, oldestFirst: Boolean): NewsItemResponseDTO {
        if (type != 2) return NewsItemResponseDTO(items = emptyList())
        getStarredItemsCalls++
        return starredItemsResponse ?: throw Exception("El servidor no responde")
    }
    override suspend fun getUpdatedItems(lastModified: Long, type: Int, id: Long): NewsItemResponseDTO {
        getUpdatedItemsCallCount++
        return updatedItemsResponse
    }
    override suspend fun markItemRead(itemId: Long) {}
    override suspend fun markItemUnread(itemId: Long) {}
    /** DATA-65: gancho para simular que llega más cola mientras el push está subiendo. */
    var onMarkRead: (() -> Unit)? = null

    /** AND-727: deja el push **dentro** del API hasta que el test abra la puerta. */
    var markReadGate: CompletableDeferred<Unit>? = null
    var markReadCalls = 0
    override suspend fun markMultipleItemsRead(itemIds: List<Long>) {
        if (shouldFail || shouldFailOnMarkRead) throw Exception("API failure")
        markReadCalls++
        markedReadIds.addAll(itemIds)
        onMarkRead?.invoke()
        markReadGate?.await()
    }
    override suspend fun markMultipleItemsUnread(itemIds: List<Long>) {
        if (shouldFail) throw Exception("API failure")
        markedUnreadIds.addAll(itemIds)
    }
    override suspend fun markItemStarred(itemId: Long) {}
    override suspend fun markItemUnstarred(itemId: Long) {}
    override suspend fun markMultipleItemsStarred(itemIds: List<Long>) {
        if (shouldFail) throw Exception("API failure")
        markedStarredIds.addAll(itemIds)
    }
    override suspend fun markMultipleItemsUnstarred(itemIds: List<Long>) {
        if (shouldFail) throw Exception("API failure")
        markedUnstarredIds.addAll(itemIds)
    }
    override suspend fun markAllItemsRead(newestItemId: Long) {}
    override suspend fun getVersion() = NewsVersionDTO(version = "1.0")
    override suspend fun getStatus() = NewsStatusDTO(
        version = "1.0",
        warnings = NewsWarningsDTO(improperlyConfiguredCron = false, incorrectDbCharset = false)
    )
}

class FakeNewsItemDao : NewsItemDao {
    var pendingSyncItems = listOf<NewsItemEntity>()
    var maxLastModified: Long? = null
    var upsertedItems = mutableListOf<NewsItemEntity>()
    var syncStatusUpdatedIds = mutableListOf<Long>()

    override fun observeAllItems(accountId: String) = flowOf(emptyList<NewsItemEntity>())
    override fun observeUnreadItems(accountId: String) = flowOf(emptyList<NewsItemEntity>())
    override fun observeStarredItems(accountId: String) = flowOf(emptyList<NewsItemEntity>())
    override fun observeItemsByFeed(accountId: String, feedId: Long) = flowOf(emptyList<NewsItemEntity>())
    override fun observeItemsByFolder(accountId: String, folderId: Long) = flowOf(emptyList<NewsItemEntity>())
    override suspend fun getItemById(itemId: Long, accountId: String): NewsItemEntity? = null
    override suspend fun upsertItems(items: List<NewsItemEntity>) { upsertedItems.addAll(items) }
    override suspend fun updateReadStatus(itemId: Long, unread: Boolean, syncStatus: NewsReadSyncStatus) {}
    override suspend fun updateStarredStatus(itemId: Long, starred: Boolean, syncStatus: NewsStarSyncStatus) {}
    override suspend fun updateMultipleReadStatus(itemIds: List<Long>, unread: Boolean, syncStatus: NewsReadSyncStatus) {}
    override suspend fun updateMultipleStarredStatus(itemIds: List<Long>, starred: Boolean, syncStatus: NewsStarSyncStatus) {}

    /**
     * DATA-15: compare-and-set. Sólo pasa a SYNCED si la fila **sigue** en el estado que se subió;
     * si el usuario la tocó mientras volaba la petición, se queda pendiente. El fake tiene que
     * modelarlo o los tests no verían la diferencia.
     *
     * DATA-31: y cada eje con su columna, para que subir el «leído» no toque la estrella pendiente.
     */
    val syncedGuarded = mutableListOf<Pair<List<Long>, Enum<*>>>()

    /** DATA-65: el compare-and-set no llega a aplicar nunca (el usuario toca la fila a la vez). */
    var casNeverApplies = false

    override suspend fun markReadSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsReadSyncStatus,
        newStatus: NewsReadSyncStatus
    ) {
        syncedGuarded.add(itemIds to expected)
        if (casNeverApplies) return
        val affected = itemIds.filter { id ->
            pendingSyncItems.firstOrNull { it.id == id }?.readSyncStatus == expected
        }
        syncStatusUpdatedIds.addAll(affected)
        // DATA-65: la fila deja de estar pendiente de verdad. Sin esto, `getPendingSyncItems`
        // seguiría devolviéndola y el drenado no podría distinguir «queda cola» de «no queda».
        pendingSyncItems = pendingSyncItems.map {
            if (it.id in affected) it.copy(readSyncStatus = newStatus) else it
        }
    }

    override suspend fun markStarSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsStarSyncStatus,
        newStatus: NewsStarSyncStatus
    ) {
        syncedGuarded.add(itemIds to expected)
        val affected = itemIds.filter { id ->
            pendingSyncItems.firstOrNull { it.id == id }?.starSyncStatus == expected
        }
        syncStatusUpdatedIds.addAll(affected)
        pendingSyncItems = pendingSyncItems.map {
            if (it.id in affected) it.copy(starSyncStatus = newStatus) else it
        }
    }
    override suspend fun getMaxLastModified(accountId: String): Long? = maxLastModified
    override suspend fun getMinItemId(accountId: String): Long? = null
    override suspend fun getPendingSyncItems(accountId: String): List<NewsItemEntity> =
        pendingSyncItems.filter {
            it.readSyncStatus != NewsReadSyncStatus.SYNCED || it.starSyncStatus != NewsStarSyncStatus.SYNCED
        }
    override fun observePendingSyncCount(accountId: String): Flow<Int> = flowOf(pendingSyncItems.size)
    override fun observeUnreadCount(accountId: String): Flow<Int> = flowOf(0)
    override fun observeStarredCount(accountId: String): Flow<Int> = flowOf(0)
    override fun observeUnreadCountByFeed(accountId: String, feedId: Long): Flow<Int> = flowOf(0)
    override suspend fun markAllAsRead(accountId: String, newestItemId: Long, syncStatus: NewsReadSyncStatus) {}
    override suspend fun markFeedAsRead(accountId: String, feedId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus) {}
    override suspend fun markFolderAsRead(accountId: String, folderId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus) {}
    override suspend fun getUnreadCountByFeed(accountId: String): List<FeedUnreadCount> = emptyList()
    override suspend fun getUnreadSyncedItemIds(accountId: String, feedId: Long): List<Long> = emptyList()
    override suspend fun markItemsAsRead(itemIds: List<Long>) {}
    /** QA-A4-01: ids marcados con alcance exacto. */
    val leidosPorId = mutableListOf<Long>()
    override suspend fun marcarLeidosPendientes(
        accountId: String,
        itemIds: List<Long>,
        syncStatus: NewsReadSyncStatus
    ) {
        leidosPorId += itemIds
    }
    /** DATA-32: favoritos SYNCED que tiene el móvil, y a cuáles se les acabó quitando la estrella. */
    var localStarredIds = listOf<Long>()
    val unstarred = mutableListOf<Long>()
    override suspend fun getSyncedStarredCount(accountId: String): Int = localStarredIds.size
    override suspend fun getStarredSyncedItemIds(accountId: String): List<Long> = localStarredIds
    override suspend fun unstarItems(itemIds: List<Long>) { unstarred.addAll(itemIds) }
    override suspend fun deleteAll() {}
    override suspend fun deleteAllForAccount(accountId: String) {}
}

class FakeNewsFeedDao : NewsFeedDao {
    /** DATA-33: los feeds de una carpeta borrada se mueven a la raíz, no se quedan huérfanos. */
    val movedToRoot = mutableListOf<Long>()
    override suspend fun moveFeedsToRoot(accountId: String, folderId: Long) {
        movedToRoot.add(folderId)
    }

    var upsertedFeeds = mutableListOf<NewsFeedEntity>()

    override fun observeFeeds(accountId: String) = flowOf(emptyList<NewsFeedEntity>())
    override fun observeFeedsByFolder(accountId: String, folderId: Long) = flowOf(emptyList<NewsFeedEntity>())
    override suspend fun getFeeds(accountId: String): List<NewsFeedEntity> = emptyList()
    override suspend fun upsertFeeds(feeds: List<NewsFeedEntity>) { upsertedFeeds.addAll(feeds) }
    override suspend fun deleteRemovedFeeds(accountId: String, serverIds: List<Long>) {}
    override suspend fun deleteAll() {}
    override suspend fun deleteAllForAccount(accountId: String) {}
}

class FakeNewsFolderDao : NewsFolderDao {
    var upsertedFolders = mutableListOf<NewsFolderEntity>()

    override fun observeFolders(accountId: String) = flowOf(emptyList<NewsFolderEntity>())
    override suspend fun getFolders(accountId: String): List<NewsFolderEntity> = emptyList()
    override suspend fun upsertFolders(folders: List<NewsFolderEntity>) { upsertedFolders.addAll(folders) }
    override suspend fun deleteRemovedFolders(accountId: String, serverIds: List<Long>) {}
    override suspend fun deleteAll() {}
    override suspend fun deleteAllForAccount(accountId: String) {}
}
