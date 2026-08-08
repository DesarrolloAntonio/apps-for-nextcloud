package com.desarrollodroide.nextcloudapps.data.repository.deck.attachment

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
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
            val domainAttachments = attachments.map { it.toDomain() }
            
            domainAttachments.forEach { attachment ->
                try {
                    database.attachmentDao().insertAttachment(attachment.toEntity())
                } catch (e: Exception) {
                    logger.w(e) { "Failed to save attachment ${attachment.id} to DB" }
                }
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
