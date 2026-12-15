package com.desarrollodroide.nextcloudapps.feature.deck.utils

import com.desarrollodroide.nextcloudapps.model.deck.Attachment

object AttachmentUtils {

    /**
     * URL of the thumbnail of an attachment: Nextcloud's preview API when the file id is known, and the attachment
     * itself otherwise. With a [height] of 0 the server scales to the width and keeps the aspect ratio.
     */
    fun buildAttachmentPreviewUrl(
        serverUrl: String,
        cardId: Int,
        attachment: Attachment,
        width: Int,
        height: Int
    ): String {
        val baseUrl = serverUrl.trimEnd('/')
        val fileId = attachment.extendedData?.fileid
            ?: return "$baseUrl/index.php/apps/deck/cards/$cardId/attachment/${attachment.id}"
        val size = if (height > 0) "x=$width&y=$height" else "x=$width&y=$width&a=1"
        return "$baseUrl/index.php/core/preview?fileId=$fileId&$size"
    }

    /** The newest [maxCount] images, for the preview on the board. */
    fun getPreviewImages(attachments: List<Attachment>?, maxCount: Int = 3): List<Attachment> =
        attachments.orEmpty()
            .filter { isPreviewable(it.extendedData?.mimetype) }
            .sortedByDescending { it.lastModified ?: 0 }
            .take(maxCount)

    /** The server does not make previews of SVG files or icons. */
    fun isPreviewable(mimeType: String?): Boolean {
        val type = mimeType.orEmpty().lowercase()
        return type.startsWith("image/") && type != "image/svg+xml" && type != "image/x-icon"
    }
}
