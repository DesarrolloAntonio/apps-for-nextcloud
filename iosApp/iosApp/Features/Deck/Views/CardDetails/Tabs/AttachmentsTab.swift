import SwiftUI
import ComposeApp

struct AttachmentsTab: View {
    let attachments: [Attachment]
    let isLoading: Bool
    /// Empty because loading failed, not because there are none.
    var loadFailed: Bool = false
    /// Without this the tab is **read-only**: you could upload a file and there was no way to remove
    /// it from iOS. Android did have it.
    var onDelete: ((Attachment) -> Void)?

    @State private var deleting: Attachment?

    var body: some View {
        Group {
            if isLoading {
                ProgressView("Loading attachments...")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if attachments.isEmpty && loadFailed {
                ContentUnavailableView(
                    "Couldn't load attachments",
                    systemImage: "wifi.slash",
                    description: Text("Check your connection and open this tab again")
                )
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
                            AttachmentRow(
                                attachment: attachment,
                                onDelete: onDelete.map { _ in { deleting = attachment } }
                            )
                            Divider()
                        }
                    }
                    .padding(.horizontal)
                }
            }
        }
        // Same as Android: the attachment leaves the server and there is no trash to recover it from,
        // so we ask first.
        .alert(
            "Delete attachment?",
            isPresented: Binding(
                get: { deleting != nil },
                set: { if !$0 { deleting = nil } }
            ),
            presenting: deleting
        ) { attachment in
            Button("Cancel", role: .cancel) { deleting = nil }
            Button("Delete", role: .destructive) {
                onDelete?(attachment)
                deleting = nil
            }
        } message: { attachment in
            let name = attachment.extendedData?.info?.basename ?? attachment.data
            Text("\"\(name)\" will be removed from the card. This can't be undone.")
        }
    }
}

struct AttachmentRow: View {
    @Environment(\.appAccent) private var accent
    let attachment: Attachment
    var onDelete: (() -> Void)?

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

            if let onDelete = onDelete {
                Button(role: .destructive, action: onDelete) {
                    Image(systemName: "trash")
                        .foregroundStyle(.red)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Delete attachment")
            }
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
