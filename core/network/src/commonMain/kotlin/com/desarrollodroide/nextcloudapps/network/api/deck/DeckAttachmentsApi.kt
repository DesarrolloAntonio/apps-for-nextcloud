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
     * `deck_file` y no `file`: para Deck, `file` significa «apunta a un fichero que ya
     * existe en Nextcloud» y espera su id en `data`, así que subir bytes con ese tipo
     * devuelve **400 Bad request** (visto contra el servidor el 2026-08-06). Los bytes
     * en multipart van siempre como `deck_file`.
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
     * Update attachment. Mismo motivo que en [uploadAttachment] para `deck_file`.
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
