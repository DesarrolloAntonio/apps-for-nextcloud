package com.desarrollodroide.nextcloudapps.data.repository.deck.attachment

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.inOneTransaction
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

/** What is open while it goes up is still asked for here with its temporary id: the server only knows the real one. */
class AttachmentRepositoryImpl(
    private val attachmentsApi: DeckAttachmentsApi,
    private val database: DeckDatabase,
    private val signOutGuard: SignOutGuard,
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
        val session = signOutGuard.begin()
        val card = UploadedIds.deck(cardId)
        // The server does not know the card yet: it would answer the same 403 as to someone without permission.
        if (card < 0) return Result.success(emptyList())
        // The endpoint ALSO returns deleted attachments for a while, with `deletedAt` set.
        val attachments = attachmentsApi
            .getAttachments(boardId = UploadedIds.deck(boardId), stackId = UploadedIds.deck(stackId), cardId = card)
            .map { it.toDomain() }
            .filter { it.deletedAt == 0 }

        // What the server sends is the whole list: whatever else is cached is gone.
        suspendRunCatching {
            session.save {
                database.attachmentDao().replaceAttachmentsForCard(card, attachments.map { it.toEntity() })
            }
        }.onFailure { logger.w(it) { "Failed to cache the attachments of card $card" } }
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
        val card = UploadedIds.deck(cardId)
        val attachment = attachmentsApi.uploadAttachment(
            boardId = UploadedIds.deck(boardId),
            stackId = UploadedIds.deck(stackId),
            cardId = card,
            fileName = fileName,
            fileData = fileData
        ).toDomain()
        changeHere(card, added = 1) { database.attachmentDao().insertAttachments(listOf(attachment.toEntity())) }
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
        val card = UploadedIds.deck(cardId)
        attachmentsApi.deleteAttachment(
            type = type,
            boardId = UploadedIds.deck(boardId),
            stackId = UploadedIds.deck(stackId),
            cardId = card,
            attachmentId = attachmentId
        )
        changeHere(card, added = -1) { database.attachmentDao().deleteAttachment(attachmentId, type) }
    }.onFailure { logger.e(it) { "Failed to delete attachment $attachmentId" } }

    /**
     * The board draws the cover and how many there are from the device. The server has done it already: if it cannot be
     * written here, it comes the next time that the board is downloaded.
     */
    private suspend fun changeHere(cardId: Int, added: Int, change: suspend () -> Unit) {
        suspendRunCatching {
            inTransaction {
                // Nor if the session has been closed: then there is no card.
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
