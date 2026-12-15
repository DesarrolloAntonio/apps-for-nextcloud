package com.desarrollodroide.nextcloudapps.data.repository.deck.attachment

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

class AttachmentRepositoryImpl(
    private val attachmentsApi: DeckAttachmentsApi,
    private val database: DeckDatabase
) : AttachmentRepository {
    
    private val logger = Logger.withTag("AttachmentRepository")
    
    override suspend fun getAttachments(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<List<Attachment>> {
        return try {
            val attachments = attachmentsApi.getAttachments(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId
            )
            // The endpoint ALSO returns deleted attachments for a while, with `deletedAt` set.
            val domainAttachments = attachments
                .map { it.toDomain() }
                .filter { it.deletedAt == 0 }

            try {
                // What the server sends is the whole list: whatever else is cached is gone.
                database.attachmentDao()
                    .replaceAttachmentsForCard(cardId, domainAttachments.map { it.toEntity() })
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache the attachments of card $cardId" }
            }

            Result.success(domainAttachments)
        } catch (e: Exception) {
            logger.e(e) { "Failed to get attachments for card $cardId" }
            Result.failure(e)
        }
    }
    
    override suspend fun uploadAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray
    ): Result<Attachment> {
        return try {
            val attachment = attachmentsApi.uploadAttachment(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                fileName = fileName,
                fileData = fileData
            )
            Result.success(attachment.toDomain())
        } catch (e: Exception) {
            logger.e(e) { "Failed to upload attachment for card $cardId" }
            Result.failure(e)
        }
    }
    
    override suspend fun deleteAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String
    ): Result<Unit> {
        return try {
            attachmentsApi.deleteAttachment(
                type = type,
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                attachmentId = attachmentId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Failed to delete attachment $attachmentId" }
            Result.failure(e)
        }
    }
}
