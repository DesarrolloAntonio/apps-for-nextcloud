package com.desarrollodroide.nextcloudapps.data.repository.deck.stack

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckComment
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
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
}
