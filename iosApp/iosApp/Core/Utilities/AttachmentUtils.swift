import Foundation
import ComposeApp

/// Utility functions for handling card attachments (mirrors Kotlin AttachmentUtils)
enum AttachmentUtils {

    /// Build the URL for an attachment image preview
    /// Uses Nextcloud's preview API with the fileId from extendedData
    static func buildAttachmentPreviewUrl(
        serverUrl: String,
        boardId: Int32,
        stackId: Int32,
        cardId: Int32,
        attachmentId: Int32,
        attachment: Attachment? = nil,
        width: Int = 400,
        height: Int = 400
    ) -> String {
        let baseUrl = serverUrl.trimmingCharacters(in: CharacterSet(charactersIn: "/"))

        // If we have the attachment object with extendedData and fileid, use the preview API
        if let fileId = attachment?.extendedData?.fileid?.int32Value {
            // If height is not provided (or <= 0), request a square bounding box with aspect ratio preserved
            let useHeight = height > 0 ? height : width
            let aspectRatioParam = height <= 0 ? "&a=1" : ""

            return "\(baseUrl)/index.php/core/preview?fileId=\(fileId)&x=\(width)&y=\(useHeight)\(aspectRatioParam)"
        }

        // Fallback to the legacy deck attachment endpoint
        return "\(baseUrl)/index.php/apps/deck/cards/\(cardId)/attachment/\(attachmentId)"
    }

    /// Filter attachments to only get image types
    static func filterImageAttachments(_ attachments: [Attachment]?) -> [Attachment] {
        guard let attachments = attachments, !attachments.isEmpty else { return [] }

        return attachments.filter { attachment in
            guard let mimeType = attachment.extendedData?.mimetype else { return false }
            return isImageMimeType(mimeType)
        }
    }

    /// Check if a MIME type represents an image
    private static func isImageMimeType(_ mimeType: String) -> Bool {
        guard !mimeType.isEmpty else { return false }
        let cleanMimeType = mimeType.lowercased()
        return cleanMimeType.hasPrefix("image/") &&
               !["image/svg+xml", "image/x-icon"].contains(cleanMimeType)
    }

    /// Get the first N image attachments for preview
    /// Sorts by newest first (higher lastModified timestamp)
    static func getPreviewImages(_ attachments: [Attachment]?, maxCount: Int = 3) -> [Attachment] {
        let imageAttachments = filterImageAttachments(attachments)
        return Array(imageAttachments
            .sorted { ($0.lastModified) > ($1.lastModified) }
            .prefix(maxCount))
    }
}
