package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarksApi
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.bookmarkDTO
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.bookmarkEntity
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.folderDTO
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.folderEntity
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.tagEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderResponseDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [BookmarksSyncManager] drain behaviour (F3.1): CREATE always POSTs (the server upserts by url),
 * UPDATE is a blind last-write-wins push, DELETE detaches from every parent folder, and the pull
 * never overwrites rows with unsynced local changes (anti-clobber, plan §5).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksSyncManagerTest {

    private lateinit var fakeApi: FakeBookmarksApi
    private lateinit var dao: FakeBookmarkDao
    private lateinit var folderDao: FakeBookmarkFolderDao
    private lateinit var tagDao: FakeBookmarkTagDao
    private lateinit var manager: BookmarksSyncManager

    private val account = NextcloudAccount(
        id = "test-id",
        serverUrl = "https://cloud.test.com",
        username = "alice",
        appPassword = "pass",
        displayName = "Alice"
    )
    private val accId = "alice@https://cloud.test.com"

    @BeforeTest
    fun setup() {
        fakeApi = FakeBookmarksApi()
        dao = FakeBookmarkDao()
        folderDao = FakeBookmarkFolderDao()
        tagDao = FakeBookmarkTagDao()
        manager = BookmarksSyncManager(
            bookmarksApi = fakeApi,
            bookmarkDao = dao,
            bookmarkFolderDao = folderDao,
            bookmarkTagDao = tagDao
        )
    }

    @Test
    fun `un marcador creado sin red se sube aunque la web ya tenga esa URL`() = runTest {
        // QA17-07b-06 (P0, medido en el device). Sin red se creó un marcador con título,
        // descripción y carpeta; mientras, alguien añadió la misma URL desde la web. El drenaje
        // «adoptaba» el del servidor en vez de POSTear: lo escrito aquí no se subía nunca y el
        // siguiente refresco lo borraba del móvil. El servidor no duplica por URL —un POST sobre una
        // URL que ya tiene la actualiza (medido)—, así que se POSTea siempre.
        dao.stored.add(
            bookmarkEntity(
                id = -100, accountId = accId, url = "https://x.com", title = "Mio",
                description = "mia", folders = "149", syncStatus = BookmarksSyncStatus.PENDING_CREATE
            )
        )
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(bookmarkDTO(id = 50, url = "https://x.com", title = "Web")),
            item = bookmarkDTO(id = 50, url = "https://x.com", title = "Mio")
        )

        manager.pushPending(account)

        assertEquals(1, fakeApi.createRequests.size, "lo creado aquí tiene que POSTearse, no adoptarse")
        val post = fakeApi.createRequests.single()
        assertEquals("Mio", post.title, "lo creado aquí tiene que llegar al servidor")
        assertEquals("mia", post.description)
        assertEquals(listOf(149), post.folders)
        assertNull(dao.getBookmarkById(-100, accId))
        assertEquals("Mio", dao.getBookmarkById(50, accId)!!.title)
    }

    @Test
    fun `un POST repetido cuya respuesta se perdio deja una sola fila`() = runTest {
        // La pareja: lo que la adopción quería evitar era el duplicado. El servidor devuelve el mismo
        // id (actualiza por URL) y aquí la fila temporal se reconcilia sobre la que trajo el pull:
        // queda UNA.
        dao.stored.add(
            bookmarkEntity(id = -100, accountId = accId, url = "https://x.com", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        dao.stored.add(bookmarkEntity(id = 50, accountId = accId, url = "https://x.com"))
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            item = bookmarkDTO(id = 50, url = "https://x.com")
        )

        manager.pushPending(account)

        assertEquals(1, dao.stored.count { it.accountId == accId && it.url == "https://x.com" })
        assertEquals(BookmarksSyncStatus.SYNCED, dao.getBookmarkById(50, accId)!!.syncStatus)
    }

    @Test
    fun push_create_postsWhenNoServerTwin() = runTest {
        dao.stored.add(
            bookmarkEntity(id = -100, accountId = accId, url = "https://x.com", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = emptyList(),
            item = bookmarkDTO(id = 60, url = "https://x.com")
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("createBookmark" in fakeApi.calledMethods)
        assertNull(dao.getBookmarkById(-100, accId))
        assertNotNull(dao.getBookmarkById(60, accId))
    }

    @Test
    fun push_update_blindPush_marksSynced() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 5, accountId = accId, title = "Edited", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("updateBookmark" in fakeApi.calledMethods)
        assertEquals(BookmarksSyncStatus.SYNCED, dao.getBookmarkById(5, accId)!!.syncStatus)
    }

    @Test
    fun `drenar una edicion offline solo manda lo que el usuario cambio`() = runTest {
        // QA17-07-02, medido el 2026-09-20: sin red se cambió el TÍTULO y, mientras, desde la web se
        // escribió la DESCRIPCIÓN. Al drenar se mandaba la fila entera —incluida la descripción vacía
        // de la copia local— y el PUT parcial de Bookmarks borraba lo de la web.
        dao.stored.add(
            bookmarkEntity(
                id = 5,
                accountId = accId,
                title = "QA_One_off",
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE,
                pendingFields = "title"
            )
        )

        manager.pushPending(account)

        val enviado = fakeApi.updateRequests.single()
        assertEquals("QA_One_off", enviado.title, "el título editado sin red sí tiene que subir")
        assertNull(enviado.description, "lo que no se tocó no se manda: el servidor lo conserva")
    }

    @Test
    fun `sin saber que campos se tocaron, se manda la fila entera`() = runTest {
        // La pareja: lo encolado por una versión anterior no trae esa información y hay que subirlo.
        dao.stored.add(
            bookmarkEntity(id = 6, accountId = accId, title = "Local", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        )

        manager.pushPending(account)

        val enviado = fakeApi.updateRequests.single()
        assertEquals("Local", enviado.title)
        assertNotNull(enviado.description)
    }

    @Test
    fun push_delete_detachesFromEveryFolderThenRemovesLocal() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 7, accountId = accId, folders = "1|2", syncStatus = BookmarksSyncStatus.PENDING_DELETE)
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertEquals(2, fakeApi.calledMethods.count { it == "removeBookmarkFromFolder" })
        assertNull(dao.getBookmarkById(7, accId))
    }

    @Test
    fun `un borrado que el servidor rechaza sale de la cola y el marcador vuelve`() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 790, accountId = accId, folders = "167", syncStatus = BookmarksSyncStatus.PENDING_DELETE)
        )
        fakeApi.failWith = com.desarrollodroide.nextcloudapps.network.ktor.HttpException(400, "Not found")

        manager.pushPending(account)

        assertEquals(BookmarksSyncStatus.SYNCED, dao.getBookmarkById(790, accId)?.syncStatus)
        assertTrue(manager.lastPushErrors.isNotEmpty(), "el rechazo tiene que llegar al usuario")
    }

    @Test
    fun pull_skipsRowsWithUnsyncedLocalChanges() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 5, accountId = accId, title = "Local", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        )
        dao.stored.add(
            bookmarkEntity(id = 6, accountId = accId, title = "OldSynced", syncStatus = BookmarksSyncStatus.SYNCED)
        )
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(bookmarkDTO(id = 5, title = "Server"), bookmarkDTO(id = 6, title = "NewServer"))
        )

        val result = manager.pullUpdates(account)

        assertTrue(result.isSuccess)
        assertEquals("Local", dao.getBookmarkById(5, accId)!!.title) // pending edit protected
        assertEquals("NewServer", dao.getBookmarkById(6, accId)!!.title) // clean row refreshed
    }

    @Test
    fun `el pull nunca pide mas de 500 marcadores y encadena paginas`() = runTest {
        // QA-A3-01. Esto pedía `limit = 1000` de un tirón y el servidor contesta **HTTP 500 con
        // cualquier limit por encima de 500** (medido contra el NAS el 2026-09-11/12: 500 → 200,
        // 501 → 500), así que el pull de Bookmarks fallaba SIEMPRE y la deduplicación al crear se
        // quedaba sin lista —en silencio, porque su catch devuelve vacío—.
        fakeApi.bookmarkPages = listOf(
            BookmarkResponseDTO(status = "success", data = (1..500).map { bookmarkDTO(id = it) }),
            BookmarkResponseDTO(status = "success", data = (501..503).map { bookmarkDTO(id = it) })
        )

        val result = manager.pullUpdates(account)

        assertTrue(result.isSuccess)
        assertTrue(
            fakeApi.getBookmarksCalls.all { (_, limit) -> limit <= 500 },
            "con limit > 500 el servidor devuelve 500: ${fakeApi.getBookmarksCalls}"
        )
        assertEquals(listOf(0, 1), fakeApi.getBookmarksCalls.map { it.first }, "la página llena pide la siguiente")
        assertEquals(503, dao.stored.count { it.accountId == accId }, "no se pierde ningún marcador")
    }

    @Test
    fun `una pagina corta cierra el pull, no se pide una de mas`() = runTest {
        // La pareja negativa: sin esto, «pagina» pasaría igual con un código que pidiera páginas
        // eternamente (o que se quedara en la primera y perdiera marcadores).
        fakeApi.bookmarkPages = listOf(
            BookmarkResponseDTO(status = "success", data = listOf(bookmarkDTO(id = 1), bookmarkDTO(id = 2)))
        )

        manager.pullUpdates(account)

        assertEquals(listOf(0), fakeApi.getBookmarksCalls.map { it.first })
    }

    @Test
    fun observePendingSyncCount_countsAllPendingStates() = runTest {
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE))
        dao.stored.add(bookmarkEntity(id = 2, accountId = accId, syncStatus = BookmarksSyncStatus.SYNCED))
        dao.stored.add(bookmarkEntity(id = 3, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        assertEquals(2, manager.observePendingSyncCount(account).first())
    }

    // ==================== folders (F3.2) ====================

    @Test
    fun `una carpeta cuyo POST esta saliendo desde el repositorio no se vuelve a crear`() = runTest {
        // F1 (QA 2026-11-13): crear una carpeta con red la duplicaba en el servidor, 2 de 2 veces.
        // El repositorio inserta la fila temporal y hace su POST; el drenaje que corría en ese hueco
        // la tomaba por pendiente y la subía otra vez.
        folderDao.stored.add(
            folderEntity(id = -100, accountId = accId, title = "QA_F1", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        fakeApi.folderResponse = FolderResponseDTO(status = "success", item = folderDTO(id = 50, title = "QA_F1"))

        InFlightCreates.track(InFlightCreates.BOOKMARK_FOLDERS, -100) { manager.pushPending(account) }

        assertTrue("createFolder" !in fakeApi.calledMethods, "el drenaje no puede crear la que ya está saliendo")
        assertEquals(BookmarksSyncStatus.PENDING_CREATE, folderDao.getFolderById(-100, accId)?.syncStatus)
    }

    @Test
    fun `sin POST en marcha, la carpeta pendiente se crea como siempre`() = runTest {
        // La pareja negativa: sin ella, la anterior pasaría con un drenaje que no subiese carpetas.
        folderDao.stored.add(
            folderEntity(id = -100, accountId = accId, title = "QA_F1", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        fakeApi.folderResponse = FolderResponseDTO(status = "success", item = folderDTO(id = 50, title = "QA_F1"))

        manager.pushPending(account)

        assertEquals(1, fakeApi.calledMethods.count { it == "createFolder" })
        assertNull(folderDao.getFolderById(-100, accId))
        assertNotNull(folderDao.getFolderById(50, accId))
    }


    @Test
    fun push_folderCreate_reconcilesAndRewritesBookmarkFolderReference() = runTest {
        // A folder created offline (-100) with a bookmark created offline inside it (folders="-100").
        folderDao.stored.add(
            folderEntity(id = -100, accountId = accId, title = "Work", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        dao.stored.add(
            bookmarkEntity(
                id = -200, accountId = accId, url = "https://x.com", folders = "-100",
                syncStatus = BookmarksSyncStatus.PENDING_CREATE
            )
        )
        fakeApi.folderResponse = FolderResponseDTO(status = "success", item = folderDTO(id = 50, title = "Work"))
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = emptyList(),
            item = bookmarkDTO(id = 60, url = "https://x.com", folders = listOf(50))
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        // Folder reconciled temp -> real.
        assertNull(folderDao.getFolderById(-100, accId))
        assertNotNull(folderDao.getFolderById(50, accId))
        // The bookmark's logical FK was rewritten to the real folder id, so it was NOT deferred —
        // it got created and reconciled (proves folders→bookmarks ordering + FK rewrite).
        assertNull(dao.getBookmarkById(-200, accId))
        assertNotNull(dao.getBookmarkById(60, accId))
    }

    @Test
    fun push_folderDelete_deletesOnServerAndLocally() = runTest {
        folderDao.stored.add(folderEntity(id = 9, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("deleteFolder" in fakeApi.calledMethods)
        assertNull(folderDao.getFolderById(9, accId))
    }

    @Test
    fun observePendingSyncCount_combinesBookmarksAndFolders() = runTest {
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE))
        folderDao.stored.add(folderEntity(id = 2, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        assertEquals(2, manager.observePendingSyncCount(account).first())
    }

    // ==================== tags (F3.3) ====================

    @Test
    fun push_tagRename_pushesRenameAndMarksSynced() = runTest {
        // Renamed work→job offline: the row's name is the NEW name, pendingOldName the original.
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingOldName = "work"
            )
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("renameTag" in fakeApi.calledMethods)
        assertEquals("work", fakeApi.lastRenamedFrom) // pushes the ORIGINAL name, not "job"
        val row = tagDao.getTagByName("job", accId)!!
        assertEquals(BookmarksSyncStatus.SYNCED, row.syncStatus)
        assertNull(row.pendingOldName)
    }

    @Test
    fun push_tagDelete_pushesDeleteThenRemovesLocal() = runTest {
        tagDao.stored.add(tagEntity(name = "work", accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("deleteTag" in fakeApi.calledMethods)
        assertEquals("work", fakeApi.lastDeletedTag)
        assertNull(tagDao.getTagByName("work", accId))
    }

    @Test
    fun push_tagDelete_afterOfflineRename_deletesOriginalServerName() = runTest {
        // Renamed work→job then deleted before the rename drained: the server still knows it as "work".
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_DELETE, pendingOldName = "work"
            )
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertEquals("work", fakeApi.lastDeletedTag) // deletes the original server name, not "job"
        assertNull(tagDao.getTagByName("job", accId))
    }

    @Test
    fun observePendingSyncCount_includesTags() = runTest {
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE))
        folderDao.stored.add(folderEntity(id = 2, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingOldName = "work"
            )
        )

        assertEquals(3, manager.observePendingSyncCount(account).first())
    }

    @Test
    fun pull_doesNotRevertBookmarkCsvWhileTagRenameIsPending() = runTest {
        // Offline rename work→job applied: bookmark 5 CSV rewritten to "job" but still SYNCED; the
        // catalog row is pending. The server still reports the old tag "work".
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingOldName = "work"
            )
        )
        dao.stored.add(bookmarkEntity(id = 5, accountId = accId, tags = "job", syncStatus = BookmarksSyncStatus.SYNCED))
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(bookmarkDTO(id = 5, tags = listOf("work")))
        )

        val result = manager.pullUpdates(account)

        assertTrue(result.isSuccess)
        assertEquals("job", dao.getBookmarkById(5, accId)!!.tags) // pull skipped the shadowed row
    }
}
