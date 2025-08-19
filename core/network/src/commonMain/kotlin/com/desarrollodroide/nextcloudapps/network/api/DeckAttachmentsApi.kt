package com.desarrollodroide.nextcloudapps.network.api

import com.desarrollodroide.nextcloudapps.network.model.response.AttachmentDTO

interface DeckAttachmentsApi {
    /**
     * Get attachments for a card
     */
    suspend fun getAttachments(
        boardId: Long,
        stackId: Long,
        cardId: Long
    ): List<AttachmentDTO>
    
    /**
     * Download attachment file
     */
    suspend fun getAttachmentFile(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long
    ): ByteArray
    
    /**
     * Upload attachment
     */
    suspend fun uploadAttachment(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        fileName: String,
        fileData: ByteArray,
        type: String = "file"
    ): AttachmentDTO
    
    /**
     * Update attachment
     */
    suspend fun updateAttachment(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long,
        fileName: String,
        fileData: ByteArray,
        type: String = "file"
    ): AttachmentDTO
    
    /**
     * Delete attachment
     */
    suspend fun deleteAttachment(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long
    )
    
    /**
     * Restore deleted attachment
     */
    suspend fun restoreAttachment(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long
    )
}