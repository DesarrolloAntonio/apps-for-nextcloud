package com.desarrollodroide.nextcloudapps.data.repository.deck.board

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.StubActivityApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckAclRule
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckComment
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckLabel
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * `mergeAndSaveBoards` es la ruta que **borra tableros** cuando el servidor deja de mencionarlos, y
 * un tablero se lleva por cascade sus stacks, sus cards y los comentarios de esas cards. Hasta ahora
 * no tenía un solo test: `BoardRepositoryImpl` recibe la `DeckDatabase` entera y no había fakes de
 * sus DAO (`AND-29`). Estos tests son la red debajo de `DATA-28` y `O5-P0-2`.
 *
 * No hace falta red: `mergeAndSaveBoards` recibe ya los tableros del servidor.
 */
class BoardRepositoryImplTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var repository: BoardRepositoryImpl
    private lateinit var api: FakeDeckApi

    @BeforeTest
    fun setup() {
        db = FakeDeckDatabase()
        api = FakeDeckApi()
        repository = BoardRepositoryImpl(
            deckApi = api,
            activityApi = StubActivityApi(),
            database = db,
            settings = MapSettings()
        )
    }

    /** Un tablero tal y como lo devuelve el servidor. */
    private fun serverBoard(
        id: Int,
        title: String = "Board $id",
        lastModified: Long = 2_000L,
        stacks: List<Stack> = emptyList()
    ) = Board(
        id = id,
        title = title,
        owner = Owner(primaryKey = "testuser", uid = "testuser", displayname = "Test User"),
        color = "0082c9",
        permissions = Permissions(read = true, edit = true, manage = true, share = true),
        stacks = stacks,
        lastModified = lastModified
    )

    private fun serverStack(id: Int, boardId: Int, title: String = "Stack $id") =
        Stack(id = id, title = title, boardId = boardId, lastModified = 2_000L, order = 0)

    /** Tablero 1 sincronizado, con un stack, una card, un comentario, una etiqueta y una ACL. */
    private fun seedFullBoard(syncStatus: SyncStatus = SyncStatus.SYNCED, boardId: Int = 1) {
        db.store.boards[boardId] = deckBoard(boardId, syncStatus = syncStatus)
        db.store.stacks[10] = deckStack(10, boardId)
        db.store.cards[100] = deckCard(100, stackId = 10, title = "Comprar pan")
        db.store.comments[1000] = deckComment(1000, cardId = 100, message = "No te olvides")
        db.store.labels[50] = deckLabel(50, boardId)
        db.store.aclRules[7] = deckAclRule(7, boardId)
    }

    // ── El barrido tiene que funcionar ──────────────────────────────────────────────────────────

    @Test
    fun `un tablero borrado en el servidor desaparece con todo lo que colgaba de el`() = runTest {
        seedFullBoard()

        // El servidor ya no lo menciona y el tablero es viejo (fuera del periodo de gracia).
        val result = repository.mergeAndSaveBoards(emptyList())

        assertTrue(result.isSuccess)
        assertNull(db.store.boards[1], "el tablero debería haberse borrado")
        assertTrue(db.store.stacks.isEmpty(), "los stacks caen por cascade")
        assertTrue(db.store.cards.isEmpty(), "las cards caen por cascade")
        assertTrue(db.store.comments.isEmpty(), "los comentarios caen por cascade")
        assertTrue(db.store.aclRules.isEmpty())
    }

    // ── DATA-28: no barrer trabajo sin subir ────────────────────────────────────────────────────

    @Test
    fun `DATA-28 un tablero con cambios sin subir no se borra aunque el servidor no lo mencione`() = runTest {
        seedFullBoard(syncStatus = SyncStatus.PENDING_UPDATE)

        // Un fetch parcial, un permiso retirado o un 429: el tablero no viene. Eso NO es un borrado.
        repository.mergeAndSaveBoards(emptyList())

        assertNotNull(db.store.boards[1], "un tablero con cambios pendientes no se puede barrer")
        assertNotNull(db.store.stacks[10])
        assertNotNull(db.store.cards[100], "la card se iba por cascade con el tablero")
        assertNotNull(db.store.comments[1000], "y el comentario detrás de la card")
        assertEquals(SyncStatus.PENDING_UPDATE, db.store.boards[1]?.syncStatus)
    }

    @Test
    fun `DATA-28 un tablero creado sin conexion sobrevive al barrido`() = runTest {
        db.store.boards[-5] = deckBoard(-5, syncStatus = SyncStatus.PENDING_CREATE)
        db.store.stacks[-6] = deckStack(-6, boardId = -5, syncStatus = SyncStatus.PENDING_CREATE)
        db.store.cards[-7] = deckCard(-7, stackId = -6, syncStatus = SyncStatus.PENDING_CREATE)

        // Obviamente no viene del servidor: todavía no ha llegado allí.
        repository.mergeAndSaveBoards(listOf(serverBoard(1)))

        assertNotNull(db.store.boards[-5], "el tablero creado offline es lo único que tiene el usuario")
        assertNotNull(db.store.stacks[-6])
        assertNotNull(db.store.cards[-7])
        assertNotNull(db.store.boards[1], "y el del servidor se guarda igual")
    }

    // ── O5-P0-2: ausencia de datos ≠ datos vacíos ───────────────────────────────────────────────

    @Test
    fun `O5-P0-2 un tablero que no viene en el snapshot conserva sus etiquetas y sus ACL`() = runTest {
        // PENDING_UPDATE para que sobreviva al barrido y llegue al bucle de guardado sin que el
        // servidor haya dicho nada de él.
        seedFullBoard(syncStatus = SyncStatus.PENDING_UPDATE)

        repository.mergeAndSaveBoards(emptyList())

        assertNotNull(db.store.labels[50], "sin datos del servidor no se puede concluir que se borró")
        assertNotNull(db.store.aclRules[7], "lo mismo con los permisos")
    }

    // ── Una sincronización normal no puede tocar a los hijos ────────────────────────────────────

    @Test
    fun `sincronizar un tablero que sigue existiendo no pierde cards ni comentarios`() = runTest {
        seedFullBoard()

        repository.mergeAndSaveBoards(
            listOf(serverBoard(1, title = "Renombrado", stacks = listOf(serverStack(10, 1))))
        )

        // Si el upsert usara @Insert(REPLACE) en vez de IGNORE+UPDATE, la cascada se habría llevado
        // stack, card y comentario en una sincronización de rutina.
        assertEquals("Renombrado", db.store.boards[1]?.title)
        assertNotNull(db.store.stacks[10])
        assertNotNull(db.store.cards[100])
        assertNotNull(db.store.comments[1000])
        assertTrue(db.boards.deletedBoardIds.isEmpty(), "no debería haber borrado el tablero para reinsertarlo")
    }

    // ── Barrido de stacks huérfanos ─────────────────────────────────────────────────────────────

    @Test
    fun `un stack que ya no esta en el servidor se borra pero el creado offline no`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, 1, title = "Sigue")
        db.store.stacks[11] = deckStack(11, 1, title = "Borrado en el servidor")
        db.store.cards[110] = deckCard(110, stackId = 11)
        db.store.stacks[-3] = deckStack(-3, 1, title = "Creado sin red", syncStatus = SyncStatus.PENDING_CREATE)
        db.store.cards[-4] = deckCard(-4, stackId = -3, syncStatus = SyncStatus.PENDING_CREATE)

        repository.mergeAndSaveBoards(listOf(serverBoard(1, stacks = listOf(serverStack(10, 1)))))

        assertNotNull(db.store.stacks[10])
        assertNull(db.store.stacks[11], "el servidor ya no lo tiene")
        assertNull(db.store.cards[110], "y sus cards se van con él")
        assertNotNull(db.store.stacks[-3], "el stack creado sin red todavía no ha llegado al servidor")
        assertNotNull(db.store.cards[-4])
    }

    // ── Traspaso de propiedad ───────────────────────────────────────────────────────────────────

    @Test
    fun `transferir la propiedad llama al endpoint con el uid pedido`() = runTest {
        // Antes esto hacía un `updateBoard` con el título y el color que YA tenía, ignoraba el uid
        // y devolvía `success`: la UI decía «hecho» y en el servidor no cambiaba nada.
        val resultado = repository.transferBoardOwnership(cuenta, boardId = 7, newOwnerUid = "bea")

        assertTrue(resultado.isSuccess)
        assertEquals(7 to "bea", api.lastTransferOwner)
    }

    @Test
    fun `si el servidor lo rechaza - el traspaso NO dice que ha ido bien`() = runTest {
        // La pareja negativa: sin esto, «llama al endpoint» pasaría igual con el `Result.success`
        // incondicional de antes. El 401 de verdad es «no eres el propietario».
        api.transferOwnerError = IllegalStateException("Only the board owner can transfer ownership")

        val resultado = repository.transferBoardOwnership(cuenta, boardId = 7, newOwnerUid = "bea")

        assertTrue(resultado.isFailure)
    }

    // ── QA-A5-07: un rechazo del servidor no se encola ───────────────────────

    @Test
    fun `un 403 al editar el tablero NO lo deja pendiente para siempre`() = runTest {
        // El `catch` se tragaba cualquier excepción como «estamos sin red» y encolaba el cambio:
        // en un tablero compartido sin permiso de `manage`, renombrarlo dejaba el tablero
        // «Pending» para siempre, reintentándose en cada sync contra un servidor que siempre iba a
        // decir que no. Es el mismo arreglo que ya tenían las columnas.
        db.store.boards[7] = deckBoard(7, title = "Original")
        api.updateBoardError = HttpException(403, "Forbidden")

        val resultado = repository.updateBoard(cuenta, boardId = 7, request = UpdateBoardRequest(title = "Nuevo"))

        assertTrue(resultado.isFailure)
        val fila = db.store.boards.getValue(7)
        assertEquals(SyncStatus.SYNCED, fila.syncStatus, "no se encola lo que el servidor ha rechazado")
        assertEquals("Original", fila.title, "y el título local no se toca")
    }

    @Test
    fun `sin red - editar el tablero SÍ se encola`() = runTest {
        // La pareja negativa: el modo offline sigue funcionando igual.
        db.store.boards[7] = deckBoard(7, title = "Original")
        api.updateBoardError = RuntimeException("sin red")

        val resultado = repository.updateBoard(cuenta, boardId = 7, request = UpdateBoardRequest(title = "Nuevo"))

        assertTrue(resultado.isSuccess)
        val fila = db.store.boards.getValue(7)
        assertEquals(SyncStatus.PENDING_UPDATE, fila.syncStatus)
        assertEquals("Nuevo", fila.title)
    }

    @Test
    fun `un 403 al borrar el tablero no lo esconde`() = runTest {
        db.store.boards[7] = deckBoard(7)
        api.deleteBoardError = HttpException(403, "Forbidden")

        val resultado = repository.deleteBoard(cuenta, boardId = 7)

        assertTrue(resultado.isFailure)
        val fila = db.store.boards.getValue(7)
        assertEquals(SyncStatus.SYNCED, fila.syncStatus)
        assertEquals(0, fila.deletedAt, "el tablero sigue a la vista")
    }

    // ── DATA-22 (autopass 2026-10-07): descartar una edición devuelve la del servidor ──────────

    @Test
    fun `descartar un renombrado sin red deja ganar al servidor en el siguiente refresco`() = runTest {
        // Renombrado sin red: la fila local queda con la hora de la edición, más nueva que la del
        // servidor. Antes, descartar sólo la marcaba SYNCED y la mezcla «SYNCED contra SYNCED» se
        // quedaba con la más reciente: el título descartado no se iba nunca del móvil.
        db.store.boards[7] = deckBoard(7, title = "Descartado", lastModified = 5_000L, syncStatus = SyncStatus.PENDING_UPDATE)

        repository.discardPendingBoardUpdate(7)
        repository.mergeAndSaveBoards(listOf(serverBoard(7, title = "Del servidor", lastModified = 2_000L)))

        val fila = db.store.boards.getValue(7)
        assertEquals("Del servidor", fila.title)
        assertEquals(SyncStatus.SYNCED, fila.syncStatus)
    }

    @Test
    fun `marcar SYNCED tras subir de verdad no pisa el titulo local con uno mas viejo`() = runTest {
        // La pareja negativa: la regla «SYNCED más nuevo gana» sigue valiendo para lo que no se
        // descarta (una fila recién subida con la hora local, frente a un snapshot anterior).
        db.store.boards[7] = deckBoard(7, title = "Subido", lastModified = 5_000L, syncStatus = SyncStatus.PENDING_UPDATE)

        repository.markBoardAsSynced(7)
        repository.mergeAndSaveBoards(listOf(serverBoard(7, title = "Viejo", lastModified = 2_000L)))

        assertEquals("Subido", db.store.boards.getValue(7).title)
    }

    // ── El ETag de la lista sólo se guarda cuando lo descargado ya está en Room ──────────────────

    @Test
    fun `si la descarga no llega a guardarse el siguiente refresco no manda el ETag`() = runTest {
        // Autopass 2026-10-07, medido: la descarga de la lista dio 200 y guardó su ETag, pero el
        // sync se canceló (girar la pantalla) antes de `mergeAndSaveBoards`. Todos los refrescos
        // siguientes daban 304 «using cached data» y el tablero renombrado en la web no llegaba nunca.
        api.boardsResponse = com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse(
            boards = emptyList(), etag = "E1"
        )

        repository.fetchBoardsFromServer(cuenta)       // … y aquí se cancela: no hay merge
        repository.fetchBoardsFromServer(cuenta)

        assertEquals(listOf<String?>(null, null), api.boardsIfNoneMatch)
    }

    @Test
    fun `con la descarga guardada el siguiente refresco si manda el ETag`() = runTest {
        api.boardsResponse = com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse(
            boards = emptyList(), etag = "E1"
        )

        val tableros = repository.fetchBoardsFromServer(cuenta).getOrThrow()
        repository.mergeAndSaveBoards(tableros)
        repository.fetchBoardsFromServer(cuenta)

        assertEquals(listOf(null, "E1"), api.boardsIfNoneMatch)
    }

    private val cuenta = NextcloudAccount(
        id = "test@https://cloud.test.com",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        displayName = "Test User",
        appPassword = "pw"
    )
}
