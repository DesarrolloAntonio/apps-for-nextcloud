import SwiftUI
import ComposeApp

struct AttachmentsTab: View {
    let attachments: [Attachment]
    let isLoading: Bool

    var body: some View {
        Group {
            if isLoading {
                ProgressView("Loading attachments...")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if attachments.isEmpty {
                ContentUnavailableView(
                    "No Attachments",
                    systemImage: "paperclip",
                    description: Text("This card has no attachments")
                )
            } else {
                ScrollView {
                    LazyVStack(spacing: 0) {
                        ForEach(attachments, id: \.id) { attachment in
                            AttachmentRow(attachment: attachment)
                            Divider()
                        }
                    }
                    .padding(.horizontal)
                }
            }
        }
    }
}

struct AttachmentRow: View {
    @Environment(\.appAccent) private var accent
    let attachment: Attachment

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: iconForMimeType(attachment.extendedData?.mimetype ?? ""))
                .font(.title2)
                .foregroundStyle(.tint)
                .frame(width: 40, height: 40)
                .background(accent.opacity(0.1))
                .clipShape(RoundedRectangle(cornerRadius: 8))

            VStack(alignment: .leading, spacing: 2) {
                Text(attachment.extendedData?.info?.basename ?? attachment.data)
                    .font(.subheadline)
                    .lineLimit(1)

                if let filesize = attachment.extendedData?.filesize {
                    Text(formatFileSize(filesize))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            Spacer()
        }
        .padding(.vertical, 4)
    }

    private func iconForMimeType(_ mimeType: String) -> String {
        if mimeType.contains("image") { return "photo" }
        if mimeType.contains("pdf") { return "doc.text" }
        if mimeType.contains("video") { return "play.rectangle" }
        if mimeType.contains("audio") { return "music.note" }
        return "doc"
    }

    private func formatFileSize(_ size: Int64) -> String {
        let formatter = ByteCountFormatter()
        formatter.countStyle = .file
        return formatter.string(fromByteCount: size)
    }
}
