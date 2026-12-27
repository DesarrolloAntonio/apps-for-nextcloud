package com.desarrollodroide.nextcloudapps.data.repository.deck.attachment

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.inOneTransaction
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

class AttachmentRepositoryImpl(
    private val attachmentsApi: DeckAttachmentsApi,
    private val database: DeckDatabase,
    /** Only the tests set it: a transaction needs the connections of the real Room. */
    private val inTransaction: suspend (suspend () -> Unit) -> Unit = { database.inOneTransaction(it) }
) : AttachmentRepository {
    
    private val logger = Logger.withTag("AttachmentRepository")
    
    override suspend fun getAttachments(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<List<Attachment>> = suspendRunCatching {
        // The endpoint ALSO returns deleted attachments for a while, with `deletedAt` set.
        val attachments = attachmentsApi.getAttachments(boardId = boardId, stackId = stackId, cardId = cardId)
            .map { it.toDomain() }
            .filter { it.deletedAt == 0 }

        // What the server sends is the whole list: whatever else is cached is gone.
        suspendRunCatching {
            database.attachmentDao().replaceAttachmentsForCard(cardId, attachments.map { it.toEntity() })
        }.onFailure { logger.w(it) { "Failed to cache the attachments of card $cardId" } }
        attachments
    }.onFailure { logger.e(it) { "Failed to get attachments for card $cardId" } }

    override suspend fun uploadAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray
    ): Result<Attachment> = suspendRunCatching {
        val attachment = attachmentsApi.uploadAttachment(
            boardId = boardId,
            stackId = stackId,
            cardId = cardId,
            fileName = fileName,
            fileData = fileData
        ).toDomain()
        changeHere(cardId, added = 1) { database.attachmentDao().insertAttachments(listOf(attachment.toEntity())) }
        attachment
    }.onFailure { logger.e(it) { "Failed to upload attachment for card $cardId" } }

    override suspend fun deleteAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String
    ): Result<Unit> = suspendRunCatching {
        attachmentsApi.deleteAttachment(
            type = type,
            boardId = boardId,
            stackId = stackId,
            cardId = cardId,
            attachmentId = attachmentId
        )
        changeHere(cardId, added = -1) { database.attachmentDao().deleteAttachmentById(attachmentId) }
    }.onFailure { logger.e(it) { "Failed to delete attachment $attachmentId" } }

    /**
     * The board draws the cover and how many there are from the device. The server has done it already: if it cannot be
     * written here, it comes the next time that the board is downloaded.
     */
    private suspend fun changeHere(cardId: Int, added: Int, change: suspend () -> Unit) {
        suspendRunCatching {
            inTransaction {
                val card = database.cardDao().getCardById(cardId) ?: return@inTransaction
                // With the others still to be asked for, one alone would look like all of them.
                val isAllHere = database.attachmentDao().getAttachmentsForCard(cardId).size == card.attachmentCount
                if (isAllHere) change()
                val count = (card.attachmentCount + added).coerceAtLeast(0)
                database.cardDao().updateCard(card.copy(attachmentCount = count))
            }
        }.onFailure { logger.w(it) { "Failed to note down the attachments of card $cardId" } }
    }
}
