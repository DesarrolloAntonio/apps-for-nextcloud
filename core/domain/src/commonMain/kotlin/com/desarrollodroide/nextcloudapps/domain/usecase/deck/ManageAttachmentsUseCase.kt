package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Attachment

class ManageAttachmentsUseCase(
    private val attachmentRepository: AttachmentRepository
) {
    suspend fun getAttachments(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<List<Attachment>> {
        return attachmentRepository.getAttachments(account, boardId, stackId, cardId)
    }

    suspend fun uploadAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray
    ): Result<Attachment> {
        if (fileName.isBlank()) {
            return Result.failure(IllegalArgumentException("File name cannot be empty"))
        }
        if (fileData.isEmpty()) {
            return Result.failure(IllegalArgumentException("File data cannot be empty"))
        }
        return attachmentRepository.uploadAttachment(account, boardId, stackId, cardId, fileName, fileData)
    }

    suspend fun deleteAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String = "deck_file"
    ): Result<Unit> {
        return attachmentRepository.deleteAttachment(account, boardId, stackId, cardId, attachmentId, type)
    }
}
