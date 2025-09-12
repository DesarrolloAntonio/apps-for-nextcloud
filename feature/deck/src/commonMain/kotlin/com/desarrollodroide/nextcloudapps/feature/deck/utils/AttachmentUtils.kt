package com.desarrollodroide.nextcloudapps.feature.deck.utils

import com.desarrollodroide.nextcloudapps.model.deck.Attachment

object AttachmentUtils {
    
    /**
     * Build the URL for an attachment image
     * Uses Nextcloud's preview API with the fileId from extendedData
     * /index.php/core/preview?fileId={fileid}&x={width}&y={height}
     */
    fun buildAttachmentPreviewUrl(
        serverUrl: String,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        attachment: Attachment? = null,
        width: Int = 400,
        height: Int = 400
    ): String {
        val baseUrl = serverUrl.trimEnd('/')
        
        // If we have the attachment object with extendedData and fileid, use the preview API
        attachment?.extendedData?.fileid?.let { fileId ->
            // Try simplified preview URL first
            val url = "$baseUrl/index.php/core/preview?fileId=$fileId&x=$width&y=$height"
            println("DEBUG AttachmentUtils: Building simplified Nextcloud preview URL for fileId $fileId: $url")
            println("DEBUG AttachmentUtils: Attachment data: ${attachment.data}")
            println("DEBUG AttachmentUtils: Attachment mimetype: ${attachment.extendedData?.mimetype}")
            println("DEBUG AttachmentUtils: Attachment filesize: ${attachment.extendedData?.filesize}")
            return url
        }
        
        // Fallback to the legacy deck attachment endpoint
        val url = "$baseUrl/index.php/apps/deck/cards/$cardId/attachment/$attachmentId"
        println("DEBUG AttachmentUtils: Building legacy attachment URL for attachment $attachmentId: $url")
        return url
    }
    
    /**
     * Build simplified attachment URL (overload for backward compatibility)
     */
    fun buildAttachmentPreviewUrl(
        serverUrl: String,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int
    ): String {
        return buildAttachmentPreviewUrl(
            serverUrl = serverUrl,
            boardId = boardId,
            stackId = stackId,
            cardId = cardId,
            attachmentId = attachmentId,
            attachment = null,
            width = 400,
            height = 400
        )
    }
    
    /**
     * Filter attachments to only get image types
     */
    fun filterImageAttachments(attachments: List<Attachment>?): List<Attachment> {
        if (attachments.isNullOrEmpty()) return emptyList()
        
        return attachments.filter { attachment ->
            val mimeType = attachment.extendedData?.mimetype ?: ""
            isImageMimeType(mimeType)
        }
    }
    
    /**
     * Check if a MIME type represents an image
     */
    private fun isImageMimeType(mimeType: String): Boolean {
        if (mimeType.isEmpty()) return false
        val cleanMimeType = mimeType.lowercase()
        return cleanMimeType.startsWith("image/") && 
               cleanMimeType !in listOf("image/svg+xml", "image/x-icon") // Exclude SVG and icons for preview
    }
    
    /**
     * Get the first N image attachments for preview
     * Sorts by newest first (higher lastModified timestamp) to avoid obsolete files
     */
    fun getPreviewImages(attachments: List<Attachment>?, maxCount: Int = 3): List<Attachment> {
        return filterImageAttachments(attachments)
            .sortedByDescending { it.lastModified ?: 0 } // Newest first
            .take(maxCount)
    }
}