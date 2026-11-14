import SwiftUI
import ComposeApp

struct AttachmentsTab: View {
    let attachments: [Attachment]
    let isLoading: Bool
    /// F31: vacía porque no se pudo cargar, no porque no haya.
    var loadFailed: Bool = false
    /// Sin esto la pestaña es de **sólo lectura**, que es como estuvo hasta el 2026-09-03: se podía
    /// subir un fichero y no había forma de quitarlo desde iOS. Android sí lo tenía.
    var onDelete: ((Attachment) -> Void)?

    @State private var borrando: Attachment?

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
                                onDelete: onDelete.map { _ in { borrando = attachment } }
                            )
                            Divider()
                        }
                    }
                    .padding(.horizontal)
                }
            }
        }
        // Igual que en Android: el adjunto se va del servidor y no hay papelera de la que sacarlo,
        // así que se pregunta antes.
        .alert(
            "Delete attachment?",
            isPresented: Binding(
                get: { borrando != nil },
                set: { if !$0 { borrando = nil } }
            ),
            presenting: borrando
        ) { attachment in
            Button("Cancel", role: .cancel) { borrando = nil }
            Button("Delete", role: .destructive) {
                onDelete?(attachment)
                borrando = nil
            }
        } message: { attachment in
            let nombre = attachment.extendedData?.info?.basename ?? attachment.data
            Text("\"\(nombre)\" will be removed from the card. This can't be undone.")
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
