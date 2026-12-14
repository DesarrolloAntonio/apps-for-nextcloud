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
     * Upload attachment.
     *
     * `deck_file` and not `file`: for Deck, `file` means "points to a file that already exists
     * in Nextcloud" and expects its id in `data`, so uploading bytes with that type returns
     * **400 Bad request**. Multipart bytes always go as `deck_file`.
     */
    suspend fun uploadAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String = "deck_file"
    ): AttachmentDTO
    
    /**
     * Update attachment. Same reason as in [uploadAttachment] for `deck_file`.
     */
    suspend fun updateAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String = "deck_file"
    ): AttachmentDTO
    
    /**
     * Delete attachment
     */
    suspend fun deleteAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String = "deck_file"
    )
    
    /**
     * Restore deleted attachment
     */
    suspend fun restoreAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String = "deck_file"
    )
}
