package com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment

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
        attachmentId: Int,
        /** `deck_file` for uploaded files; in v1.1 it goes in the path itself. */
        type: String = "deck_file"
    ): Result<Unit>
}
