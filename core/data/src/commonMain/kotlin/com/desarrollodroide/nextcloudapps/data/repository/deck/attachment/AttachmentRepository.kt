package com.desarrollodroide.nextcloudapps.data.repository.deck.attachment

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Attachment

interface AttachmentRepository {
    suspend fun getAttachments(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<List<Attachment>>

    suspend fun uploadAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray
    ): Result<Attachment>

    suspend fun deleteAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int
    ): Result<Unit>
}
