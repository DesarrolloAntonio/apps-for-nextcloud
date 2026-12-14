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
 * The Deck attachments endpoint returns **deleted ones too**, with `deletedAt` set.
 *
 * Nobody filtered them: the card kept showing the file with its size and its delete button, but
 * on the server it was gone and opening it gave a 404. It shows most when uploading again a file
 * with the same name as one already deleted — Deck does not restore it, and the ghost row made it
 * look as if it did.
 */
class AttachmentRepositoryImplTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var api: FakeAttachmentsApi
    private lateinit var repository: AttachmentRepositoryImpl

    private val account = NextcloudAccount(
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
    fun `deleted attachments are not returned`() = runTest {
        api.attachments = listOf(
            attachment(id = 5, name = "deleted.txt", deletedAt = 1_788_417_253),
            attachment(id = 6, name = "alive.txt")
        )

        val result = repository.getAttachments(account, boardId = 1, stackId = 2, cardId = 3)

        val names = result.getOrThrow().map { it.data }
        assertEquals(listOf("alive.txt"), names, "the deleted one cannot stay on the card")
    }

    @Test
    fun `a live attachment IS returned and saved in the cache`() = runTest {
        // The negative pair: without this, "filters the deleted ones" would pass just the same with code
        // that dropped all of them.
        api.attachments = listOf(attachment(id = 6, name = "alive.txt"))

        val result = repository.getAttachments(account, boardId = 1, stackId = 2, cardId = 3)

        assertEquals(1, result.getOrThrow().size)
        assertTrue(db.store.attachments.containsKey(6), "it has to stay in the cache")
    }

    @Test
    fun `an attachment that was cached and the server considers deleted is purged`() = runTest {
        // Without this the ghost survives the filter: the row is drawn from the cache, not from the response.
        db.store.attachments[5] = AttachmentEntity(
            id = 5,
            cardId = 3,
            type = "deck_file",
            data = "deleted.txt",
            lastModified = 0,
            createdAt = 0,
            createdBy = "testuser",
            deletedAt = 0
        )
        api.attachments = listOf(attachment(id = 5, name = "deleted.txt", deletedAt = 1_788_417_253))

        repository.getAttachments(account, boardId = 1, stackId = 2, cardId = 3)

        assertNull(db.store.attachments[5], "the cache cannot resurrect a deleted attachment")
    }

    private fun attachment(id: Int, name: String, deletedAt: Int = 0) = AttachmentDTO(
        id = id,
        cardId = 3,
        type = "deck_file",
        data = name,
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
