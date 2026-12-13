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
            // El endpoint devuelve TAMBIÉN los adjuntos borrados, con `deletedAt` puesto, y nadie
            // los filtraba: la tarjeta seguía enseñando el fichero con su tamaño y su botón de
            // borrar, pero en el servidor ya no estaba —abrirlo daba un 404— (medido el
            // 2026-09-03). Se nota sobre todo al volver a subir un fichero con el mismo nombre que
            // uno ya borrado: Deck no lo repone, y la fila fantasma hacía creer que sí.
            val domainAttachments = attachments
                .map { it.toDomain() }
                .filter { it.deletedAt == 0 }

            domainAttachments.forEach { attachment ->
                try {
                    database.attachmentDao().insertAttachment(attachment.toEntity())
                } catch (e: Exception) {
                    logger.w(e) { "Failed to save attachment ${attachment.id} to DB" }
                }
            }

            // Y los que ya estuvieran guardados de antes hay que sacarlos de la caché, o el
            // fantasma sobrevive al filtro.
            attachments.filter { it.deletedAt != 0 }.forEach { borrado ->
                try {
                    database.attachmentDao().deleteAttachmentById(borrado.id)
                } catch (e: Exception) {
                    logger.w(e) { "Failed to purge deleted attachment ${borrado.id} from DB" }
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
