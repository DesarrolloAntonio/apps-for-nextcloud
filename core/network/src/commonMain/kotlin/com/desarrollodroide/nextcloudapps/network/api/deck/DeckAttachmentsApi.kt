package com.desarrollodroide.nextcloudapps.network.api.deck

import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentDTO

interface DeckAttachmentsApi {
    /**
     * Get attachments for a card
     */
    suspend fun getAttachments(
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): List<AttachmentDTO>
    
    /**
     * Download attachment file
     */
    suspend fun getAttachmentFile(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int
    ): ByteArray
    
    /**
     * Upload attachment
     */
    suspend fun uploadAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String = "file"
    ): AttachmentDTO
    
    /**
     * Update attachment
     */
    suspend fun updateAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String = "file"
    ): AttachmentDTO
    
    /**
     * Delete attachment
     */
    suspend fun deleteAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int
    )
    
    /**
     * Restore deleted attachment
     */
    suspend fun restoreAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int
    )
}
