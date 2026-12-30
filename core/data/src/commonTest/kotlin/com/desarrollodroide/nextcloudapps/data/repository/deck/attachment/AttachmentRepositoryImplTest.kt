package com.desarrollodroide.nextcloudapps.data.repository.deck.attachment

import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentDTO
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The Deck attachments endpoint returns **deleted ones too**, with `deletedAt` set.
 *
 * Without filtering them, the card would show files that are gone from the server and give a 404 when opened.
 * It shows most when uploading again a file with the same name as a deleted one: Deck does not restore it, so
 * both rows arrive.
 */
class AttachmentRepositoryImplTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var api: FakeAttachmentsApi
    private lateinit var repository: AttachmentRepositoryImpl
    private val signOutGuard = SignOutGuard()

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
        repository = AttachmentRepositoryImpl(api, db, signOutGuard, inTransaction = db.store::transaction)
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
        assertTrue(db.store.attachments.containsKey(6 to "deck_file"), "it has to stay in the cache")
    }

    @Test
    fun `an attachment that was cached and the server considers deleted is purged`() = runTest {
        // Without this the ghost survives the filter: the row is drawn from the cache, not from the response.
        db.store.attachments[5 to "deck_file"] = AttachmentEntity(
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

        assertNull(db.store.attachments[5 to "deck_file"], "the cache cannot resurrect a deleted attachment")
    }

    @Test
    fun `a cached attachment the server does not mention at all is purged too`() = runTest {
        db.store.attachments[5 to "deck_file"] = AttachmentEntity(
            id = 5, cardId = 3, type = "deck_file", data = "gone.txt", lastModified = 0, createdAt = 0,
            createdBy = "testuser"
        )
        api.attachments = listOf(attachment(id = 6, name = "alive.txt"))

        repository.getAttachments(account, boardId = 1, stackId = 2, cardId = 3)

        assertEquals(setOf(6 to "deck_file"), db.store.attachments.keys)
    }

    // ── The board draws the cover and the count from the device ──

    private suspend fun cardWithAttachments(vararg names: String) {
        db.store.cards[3] = deckCard(3, stackId = 2).copy(attachmentCount = names.size)
        api.attachments = names.mapIndexed { index, name -> attachment(id = index + 1, name = name) }
        repository.getAttachments(account, boardId = 1, stackId = 2, cardId = 3).getOrThrow()
    }

    private fun onTheCard() = db.store.attachments.values.map { it.data } to db.store.cards.getValue(3).attachmentCount

    @Test
    fun `a file that is uploaded is on the card at once`() = runTest {
        cardWithAttachments("one.png")
        api.uploaded = attachment(id = 9, name = "two.png")

        repository.uploadAttachment(account, 1, 2, cardId = 3, fileName = "two.png", fileData = byteArrayOf())
            .getOrThrow()

        assertEquals(listOf("one.png", "two.png") to 2, onTheCard())
    }

    @Test
    fun `a file that is deleted is not on the card any more`() = runTest {
        cardWithAttachments("one.png", "two.png")

        repository.deleteAttachment(account, 1, 2, cardId = 3, attachmentId = 1, type = "deck_file").getOrThrow()

        assertEquals(listOf("two.png") to 1, onTheCard())
    }

    @Test
    fun `a file that cannot be deleted stays on the card`() = runTest {
        cardWithAttachments("one.png")
        api.deleteFailure = RuntimeException("offline")

        val result = repository.deleteAttachment(account, 1, 2, cardId = 3, attachmentId = 1, type = "deck_file")
        assertTrue(result.isFailure)

        assertEquals(listOf("one.png") to 1, onTheCard())
    }

    @Test
    fun `a file uploaded to a card whose files are not here yet is asked for with them`() = runTest {
        // One alone would look like all that there is.
        db.store.cards[3] = deckCard(3, stackId = 2).copy(attachmentCount = 1)
        api.uploaded = attachment(id = 9, name = "two.png")

        repository.uploadAttachment(account, 1, 2, cardId = 3, fileName = "two.png", fileData = byteArrayOf())
            .getOrThrow()

        assertEquals(emptyList<String>() to 2, onTheCard())
    }

    @Test
    fun `the files that arrive after signing out are not kept`() = runTest {
        api.attachments = listOf(attachment(id = 5, name = "theirs.png"))
        api.whileWaiting = { signOutGuard.clear { db.boardDao().deleteAllBoards() } }

        assertFailsWith<CancellationException> { repository.getAttachments(account, 1, 2, cardId = 3) }

        assertEquals(emptyMap(), db.store.attachments)
    }

    // ── The files of Deck and the ones of Files are numbered apart ──

    @Test
    fun `two files with the same number are both on the card`() = runTest {
        db.store.cards[3] = deckCard(3, stackId = 2).copy(attachmentCount = 2)
        api.attachments = listOf(attachment(id = 5, name = "of-deck.png"), attachment(5, "of-files.png", type = "file"))

        repository.getAttachments(account, boardId = 1, stackId = 2, cardId = 3).getOrThrow()
        assertEquals(listOf("of-deck.png", "of-files.png") to 2, onTheCard())

        repository.deleteAttachment(account, 1, 2, cardId = 3, attachmentId = 5, type = "file").getOrThrow()
        assertEquals(listOf("of-deck.png") to 1, onTheCard())
    }

    // ── Cards created offline ──

    @Test
    fun `a card that has not gone up yet has no files and nobody is asked for them`() = runTest {
        val files = repository.getAttachments(account, boardId = 1, stackId = 2, cardId = TempIds.next())

        assertEquals(emptyList(), files.getOrThrow())
        assertEquals(emptyList(), api.askedFor)
    }

    @Test
    fun `what is done with the temporary ids goes to the real ones as soon as there are`() = runTest {
        val (board, stack, card) = List(3) { TempIds.next() }
        for ((temporary, real) in listOf(board to 11, stack to 12, card to 13)) {
            UploadedIds.record(UploadedIds.DECK, temporary, real)
        }
        api.uploaded = attachment(id = 9, name = "two.png")

        repository.getAttachments(account, board, stack, card).getOrThrow()
        repository.uploadAttachment(account, board, stack, card, "two.png", byteArrayOf()).getOrThrow()
        repository.deleteAttachment(account, board, stack, card, attachmentId = 9, type = "file").getOrThrow()

        assertEquals(List(3) { Triple(11, 12, 13) }, api.askedFor)
    }

    private fun attachment(id: Int, name: String, deletedAt: Int = 0, type: String = "deck_file") = AttachmentDTO(
        id = id,
        cardId = 3,
        type = type,
        data = name,
        lastModified = 0,
        createdAt = 0,
        createdBy = "testuser",
        deletedAt = deletedAt
    )
}

private class FakeAttachmentsApi : DeckAttachmentsApi {
    var attachments: List<AttachmentDTO> = emptyList()
    var uploaded: AttachmentDTO? = null
    var deleteFailure: Exception? = null

    /** The board, the list and the card of each request. */
    val askedFor = mutableListOf<Triple<Int, Int, Int>>()

    var whileWaiting: suspend () -> Unit = {}

    override suspend fun getAttachments(boardId: Int, stackId: Int, cardId: Int): List<AttachmentDTO> {
        whileWaiting()
        askedFor += Triple(boardId, stackId, cardId)
        return attachments
    }

    override suspend fun uploadAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String
    ): AttachmentDTO {
        askedFor += Triple(boardId, stackId, cardId)
        return uploaded ?: throw NotImplementedError()
    }

    override suspend fun deleteAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String
    ) {
        askedFor += Triple(boardId, stackId, cardId)
        deleteFailure?.let { throw it }
    }
}
