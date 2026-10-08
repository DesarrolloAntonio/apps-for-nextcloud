package com.desarrollodroide.nextcloudapps.data.repository.deck.stack

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckComment
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.assertNull

/**
 * `DATA-23`: mover una card de un stack a otro **en el servidor** hacía que la app la borrase y la
 * volviese a crear, y por CASCADE se llevaba sus comentarios. La card reaparecía, así que lo único
 * que notaba el usuario es que sus comentarios se habían esfumado — y solo a veces, porque dependía
 * del orden en que se recorrieran los stacks.
 */
class StackRepositoryImplTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var api: FakeDeckApi
    private lateinit var repository: StackRepositoryImpl

    @BeforeTest
    fun setup() {
        db = FakeDeckDatabase()
        api = FakeDeckApi()
        repository = StackRepositoryImpl(deckApi = api, database = db, settings = MapSettings())
    }

    private fun stackDto(id: Int, boardId: Int, cards: List<CardDTO>) = StackDTO(
        id = id,
        title = "Stack $id",
        boardId = boardId,
        deletedAt = 0,
        lastModified = 2_000,
        cards = cards,
        order = 0
    )

    private fun cardDto(id: Int, stackId: Int, title: String) = CardDTO(
        id = id,
        title = title,
        description = null,
        stackId = stackId,
        type = "plain",
        lastModified = 2_000,
        createdAt = 0,
        labels = null,
        assignedUsers = null,
        attachments = null,
        attachmentCount = null,
        owner = OwnerDTO(primaryKey = "testuser", uid = "testuser", displayname = "Test User"),
        order = 0,
        archived = false,
        done = null,
        duedate = null,
        deletedAt = 0,
        commentsUnread = 0,
        overdue = 0
    )

    // ── COMMON-9: un tablero cuyas tarjetas nunca se descargaron no se enseña como vacío ──

    @Test
    fun `sin red un tablero nunca descargado da error aunque sus listas vengan de la lista de tableros`() = runTest {
        // Autopass 2026-10-07, medido: las listas llegan con `GET /boards?details=true` (sin
        // tarjetas). Abrir sin red un tablero que nunca se había abierto enseñaba sus listas
        // VACÍAS («No cards yet») en vez de un error con «Retry»: el servidor tenía una tarjeta.
        db.store.boards[1] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard(1)
        db.store.stacks[10] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack(10, 1)
        api.getStacksError = RuntimeException("Unable to resolve host")

        val result = repository.getStacks(stackTestAccount, boardId = 1)

        assertTrue(result.isFailure, "no hay nada descargado de este tablero: es un error, no un tablero vacío")
    }

    @Test
    fun `sin red un tablero ya descargado sigue saliendo de la cache`() = runTest {
        // La pareja: con sus tarjetas en Room (se abrió alguna vez con red), sin red se enseña.
        db.store.boards[1] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard(1)
        db.store.stacks[10] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack(10, 1)
        db.store.cards[100] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard(100, stackId = 10)
        api.getStacksError = RuntimeException("Unable to resolve host")

        val result = repository.getStacks(stackTestAccount, boardId = 1)

        assertTrue(result.isSuccess, "offline-first: lo descargado se enseña: ${result.exceptionOrNull()}")
    }

    @Test
    fun `DATA-23 una card movida de stack en el servidor conserva sus comentarios`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1, title = "Por hacer", order = 0)
        db.store.stacks[11] = deckStack(11, boardId = 1, title = "Hecho", order = 1)
        db.store.cards[100] = deckCard(100, stackId = 10, title = "Comprar pan")
        db.store.comments[1000] = deckComment(1000, cardId = 100, message = "En la panadería de abajo")

        // El servidor la devuelve ya en el stack 11: alguien la movió desde la web.
        val fromServer = listOf(
            stackDto(10, 1, emptyList()),
            stackDto(11, 1, listOf(cardDto(100, stackId = 11, title = "Comprar pan")))
        ).map { it.toDomain() }

        repository.mergeAndSaveStacksInTransaction(fromServer, boardId = 1)

        assertNotNull(db.store.cards[100], "la card solo ha cambiado de sitio, no se ha borrado")
        assertNotNull(
            db.store.comments[1000],
            "el comentario se perdía por CASCADE al borrar y recrear la card"
        )
    }

    @Test
    fun `una card borrada de verdad en el servidor si se limpia`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1)
        db.store.cards[100] = deckCard(100, stackId = 10, title = "Ya no existe")
        db.store.comments[1000] = deckComment(1000, cardId = 100)

        val fromServer = listOf(stackDto(10, 1, emptyList())).map { it.toDomain() }

        repository.mergeAndSaveStacksInTransaction(fromServer, boardId = 1)

        assertNull(db.store.cards[100], "el servidor ya no la tiene en ningún stack")
        assertNull(db.store.comments[1000])
    }

    @Test
    fun `una card creada sin conexion no la barre la sincronizacion`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1)
        db.store.cards[-2] = deckCard(
            -2,
            stackId = 10,
            title = "Escrita en el metro",
            syncStatus = SyncStatus.PENDING_CREATE
        )

        val fromServer = listOf(stackDto(10, 1, emptyList())).map { it.toDomain() }

        repository.mergeAndSaveStacksInTransaction(fromServer, boardId = 1)

        assertNotNull(db.store.cards[-2], "todavía no ha llegado al servidor: no puede estar en su respuesta")
    }

    // ── QA 2026-08-13: un 403 no es estar sin red ────────────────────────────

    private val stackTestAccount = NextcloudAccount(
        id = "test-id",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        displayName = "Test User",
        email = "test@test.com",
        appPassword = "pass",
        avatarUrl = null,
        isActive = true
    )

    @Test
    fun `si el servidor rechaza por permisos la columna NO se encola`() = runTest {
        // El caso real: cuenta con `edit` pero sin `manage` en un tablero compartido. Antes esto
        // caía en el `catch` genérico, se guardaba como PENDING_CREATE y se quedaba «pendiente»
        // para siempre reintentando contra un servidor que siempre iba a decir que no.
        api.createStackError = HttpException(403, "Forbidden")

        val result = repository.createStack(stackTestAccount, boardId = 1, title = "Nueva", order = 0)

        assertTrue(result.isFailure, "un 403 tiene que llegar al usuario como fallo")
        assertTrue(
            db.store.stacks.values.none { it.syncStatus == SyncStatus.PENDING_CREATE },
            "no puede quedarse encolada: ese reintento no va a funcionar nunca"
        )
    }

    @Test
    fun `sin red la columna SI se encola`() = runTest {
        // La pareja negativa. Sin esto, `createStack` podría fallar siempre y el test de arriba
        // seguiría pasando — y habríamos roto el modo offline, que es lo que sí debe encolar.
        api.createStackError = RuntimeException("Connection refused")

        val result = repository.createStack(stackTestAccount, boardId = 1, title = "Nueva", order = 0)

        assertTrue(result.isSuccess, "sin red se sigue trabajando: es una app offline-first")
        assertTrue(
            db.store.stacks.values.any { it.syncStatus == SyncStatus.PENDING_CREATE },
            "tenía que quedarse pendiente para subirla luego"
        )
    }

    @Test
    fun `sin red dos columnas seguidas quedan en el orden en que se crearon`() = runTest {
        // Medido 2026-10-08: las dos salían con `order = 999` (el valor por defecto del caso de
        // uso) y el empate ponía la SEGUNDA delante. La columna recién creada aparecía antes que
        // la anterior, y el E2E «Stack B should exist locally» la buscaba donde no estaba.
        api.createStackError = RuntimeException("Connection refused")

        val a = repository.createStack(stackTestAccount, boardId = 1, title = "A", order = 999).getOrThrow()
        val b = repository.createStack(stackTestAccount, boardId = 1, title = "B", order = 999).getOrThrow()

        val enPantalla = db.stackDao().getStacksByBoardId(1).map { it.title }
        assertTrue(b.order > a.order, "B se creó después: va detrás (A=${a.order}, B=${b.order})")
        assertTrue(enPantalla == listOf("A", "B"), "el orden de la pantalla es el de creación: $enPantalla")
    }

    @Test
    fun `el orden local se escribe entero con la posicion de cada columna`() = runTest {
        api.createStackError = RuntimeException("Connection refused")
        val a = repository.createStack(stackTestAccount, boardId = 1, title = "A", order = 0).getOrThrow()
        val b = repository.createStack(stackTestAccount, boardId = 1, title = "B", order = 0).getOrThrow()
        val c = repository.createStack(stackTestAccount, boardId = 1, title = "C", order = 0).getOrThrow()

        repository.applyLocalOrderInTransaction(boardId = 1, orderedStackIds = listOf(c.id, a.id, b.id))

        assertTrue(
            db.stackDao().getStacksByBoardId(1).map { it.title } == listOf("C", "A", "B"),
            "la pantalla tiene que ver ya el orden nuevo"
        )
    }
}
