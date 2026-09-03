package com.desarrollodroide.nextcloudapps.data.repository.deck.attachment

import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentDTO
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * El endpoint de adjuntos de Deck devuelve **también los borrados**, con `deletedAt` puesto.
 *
 * Nadie los filtraba: la tarjeta seguía enseñando el fichero con su tamaño y su botón de borrar,
 * pero en el servidor ya no estaba y abrirlo daba un 404. Se ve sobre todo al volver a subir un
 * fichero con el mismo nombre que uno ya borrado — Deck no lo repone, y la fila fantasma hacía
 * creer que sí (medido contra el NAS el 2026-09-03).
 */
class AttachmentRepositoryImplTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var api: FakeAttachmentsApi
    private lateinit var repository: AttachmentRepositoryImpl

    private val cuenta = NextcloudAccount(
        id = "test@https://cloud.test.com",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        displayName = "Test User",
        appPassword = "pw"
    )

    @BeforeTest
    fun setup() {
        db = FakeDeckDatabase()
        api = FakeAttachmentsApi()
        repository = AttachmentRepositoryImpl(attachmentsApi = api, database = db)
    }

    @Test
    fun `los adjuntos borrados no se devuelven`() = runTest {
        api.attachments = listOf(
            adjunto(id = 5, nombre = "borrado.txt", deletedAt = 1_788_417_253),
            adjunto(id = 6, nombre = "vivo.txt")
        )

        val resultado = repository.getAttachments(cuenta, boardId = 1, stackId = 2, cardId = 3)

        val nombres = resultado.getOrThrow().map { it.data }
        assertEquals(listOf("vivo.txt"), nombres, "el borrado no puede seguir en la tarjeta")
    }

    @Test
    fun `un adjunto vivo SI se devuelve y se guarda en la cache`() = runTest {
        // La pareja negativa: sin esto, «filtra los borrados» pasaría igual con un código que se
        // los cargase todos.
        api.attachments = listOf(adjunto(id = 6, nombre = "vivo.txt"))

        val resultado = repository.getAttachments(cuenta, boardId = 1, stackId = 2, cardId = 3)

        assertEquals(1, resultado.getOrThrow().size)
        assertTrue(db.store.attachments.containsKey(6), "tiene que quedarse en la caché")
    }

    @Test
    fun `un adjunto que estaba en cache y el servidor da por borrado se purga`() = runTest {
        // Sin esto el fantasma sobrevive al filtro: la fila la pinta la caché, no la respuesta.
        db.store.attachments[5] = AttachmentEntity(
            id = 5,
            cardId = 3,
            type = "deck_file",
            data = "borrado.txt",
            lastModified = 0,
            createdAt = 0,
            createdBy = "testuser",
            deletedAt = 0
        )
        api.attachments = listOf(adjunto(id = 5, nombre = "borrado.txt", deletedAt = 1_788_417_253))

        repository.getAttachments(cuenta, boardId = 1, stackId = 2, cardId = 3)

        assertNull(db.store.attachments[5], "la caché no puede resucitar un adjunto borrado")
    }

    private fun adjunto(id: Int, nombre: String, deletedAt: Int = 0) = AttachmentDTO(
        id = id,
        cardId = 3,
        type = "deck_file",
        data = nombre,
        lastModified = 0,
        createdAt = 0,
        createdBy = "testuser",
        deletedAt = deletedAt
    )
}

private class FakeAttachmentsApi : DeckAttachmentsApi {
    var attachments: List<AttachmentDTO> = emptyList()

    override suspend fun getAttachments(boardId: Int, stackId: Int, cardId: Int) = attachments

    override suspend fun getAttachmentFile(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int
    ): ByteArray = throw NotImplementedError()

    override suspend fun uploadAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String
    ): AttachmentDTO = throw NotImplementedError()

    override suspend fun updateAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String
    ): AttachmentDTO = throw NotImplementedError()

    override suspend fun deleteAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String
    ): Unit = throw NotImplementedError()

    override suspend fun restoreAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String
    ): Unit = throw NotImplementedError()
}
