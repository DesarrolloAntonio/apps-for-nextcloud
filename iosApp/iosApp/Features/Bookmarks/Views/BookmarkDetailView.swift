import SwiftUI
import ComposeApp

/// Detail view for a single bookmark.
///
/// Shows title, URL, description, tags, folders, click count, dates, availability state,
/// and exposes actions (open, edit, copy, share, delete). Designed for iPad split-view
/// detail pane, but also pushable on iPhone via NavigationStack.
struct BookmarkDetailView: View {
    @Environment(\.appAccent) private var accent
    let bookmark: Bookmark
    @ObservedObject var viewModel: BookmarksViewModelWrapper
    @Environment(\.dismiss) private var dismiss

    @State private var showEditSheet = false
    @State private var showDeleteConfirm = false

    /// Live bookmark state from the ViewModel — picks up edits without dismissing the view.
    private var currentBookmark: Bookmark {
        viewModel.bookmarks.first { $0.id == bookmark.id } ?? bookmark
    }

    /// Names of folders this bookmark belongs to (resolves IDs against the current folder list).
    /// `Bookmark.folders` is exposed to Swift as `[KotlinInt]`, hence the `.int32Value` bridge.
    private var folderNames: [String] {
        let allFolders = viewModel.folders
        return currentBookmark.folders.compactMap { folderId -> String? in
            let id = folderId.int32Value
            return allFolders.first { $0.id == id }?.title
        }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                headerSection
                actionButtons

                // Use `descriptionText`, NOT `.description`: the Kotlin data class exports its
                // toString() under the Obj-C `description` selector, so `.description` returns the
                // whole object dump instead of this field.
                if !currentBookmark.descriptionText.isEmpty {
                    sectionCard(title: "Description", icon: "text.alignleft") {
                        Text(currentBookmark.descriptionText)
                            .font(.body)
                            .foregroundStyle(.primary)
                    }
                }

                if !currentBookmark.tags.isEmpty {
                    sectionCard(title: "Tags", icon: "tag.fill") {
                        FlowLayoutTags(tags: Array(currentBookmark.tags))
                    }
                }

                if !folderNames.isEmpty {
                    sectionCard(title: "Folders", icon: "folder.fill") {
                        VStack(alignment: .leading, spacing: 6) {
                            ForEach(folderNames, id: \.self) { name in
                                HStack(spacing: 6) {
                                    Image(systemName: "folder")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                    Text(name)
                                        .font(.callout)
                                }
                            }
                        }
                    }
                }

                metadataSection
            }
            .padding(20)
        }
        .background { MistBackground(spansSplitView: true) }
        .navigationTitle("Bookmark")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .primaryAction) {
                Button {
                    URLUtils.shareURL(currentBookmark.url, title: currentBookmark.title)
                } label: {
                    Image(systemName: "square.and.arrow.up")
                }

                Menu {
                    Button {
                        showEditSheet = true
                    } label: {
                        SwiftUI.Label("Edit", systemImage: "pencil")
                    }

                    Button {
                        URLUtils.copyToClipboard(currentBookmark.url)
                    } label: {
                        SwiftUI.Label("Copy URL", systemImage: "doc.on.doc")
                    }

                    Divider()

                    Button(role: .destructive) {
                        showDeleteConfirm = true
                    } label: {
                        SwiftUI.Label("Delete", systemImage: "trash")
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                }
            }
        }
        .sheet(isPresented: $showEditSheet) {
            EditBookmarkSheet(bookmark: currentBookmark) { title, description, tags, url in
                viewModel.updateBookmark(
                    bookmark: currentBookmark,
                    title: title,
                    description: description,
                    tags: tags,
                    url: url
                )
            }
        }
        // F12 (QA 2026-11-13): decía «permanently… cannot be undone» y el marcador va a la papelera
        // del servidor (medido: aparece en /bookmark/deleted y se restaura). Mismo texto que Android.
        .alert("Move to trash?", isPresented: $showDeleteConfirm) {
            Button("Cancel", role: .cancel) { }
            Button("Move to trash", role: .destructive) {
                viewModel.deleteBookmark(bookmarkId: currentBookmark.id)
                dismiss()
            }
        } message: {
            Text("\"\(currentBookmark.title)\" goes to the trash. You can restore it from there.")
        }
    }

    // MARK: - Header

    private var headerSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                Image(systemName: "globe")
                    .font(.title)
                    .foregroundStyle(.tint)
                    .frame(width: 56, height: 56)
                    .background(accent.opacity(0.1))
                    .clipShape(RoundedRectangle(cornerRadius: 12))

                VStack(alignment: .leading, spacing: 4) {
                    Text(currentBookmark.title)
                        .font(.title2)
                        .fontWeight(.semibold)
                        .foregroundStyle(.primary)

                    if !currentBookmark.available {
                        HStack(spacing: 4) {
                            Image(systemName: "exclamationmark.triangle.fill")
                                .font(.caption)
                            Text("Link unavailable")
                                .font(.caption)
                        }
                        .foregroundStyle(.orange)
                    }
                }
            }

            // URL row with copy button
            HStack(spacing: 8) {
                Text(currentBookmark.url)
                    .font(.callout)
                    .foregroundStyle(.tint)
                    .lineLimit(2)
                    .textSelection(.enabled)

                Spacer()

                Button {
                    URLUtils.copyToClipboard(currentBookmark.url)
                } label: {
                    Image(systemName: "doc.on.doc")
                        .font(.callout)
                        .foregroundStyle(.secondary)
                }
                .buttonStyle(.plain)
            }
            .padding(12)
            .background(
                RoundedRectangle(cornerRadius: 10)
                    .fill(Color(.systemGray6))
            )
        }
    }

    // MARK: - Action Buttons

    private var actionButtons: some View {
        HStack(spacing: 12) {
            Button {
                viewModel.clickBookmark(currentBookmark)
                URLUtils.open(currentBookmark.url)
            } label: {
                HStack {
                    Image(systemName: "safari")
                    Text("Open")
                        .fontWeight(.semibold)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 12)
                .background(accent)
                .foregroundStyle(.white)
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }

            Button {
                showEditSheet = true
            } label: {
                HStack {
                    Image(systemName: "pencil")
                    Text("Edit")
                        .fontWeight(.semibold)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 12)
                .background(Color(.systemBackground))
                .foregroundStyle(.tint)
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(accent, lineWidth: 1)
                )
            }
        }
    }

    // MARK: - Metadata

    private var metadataSection: some View {
        sectionCard(title: "Information", icon: "info.circle") {
            VStack(spacing: 8) {
                metadataRow(label: "Clicks", value: "\(currentBookmark.clickcount)", icon: "hand.tap")
                metadataRow(label: "Added", value: formatTimestamp(currentBookmark.added), icon: "calendar.badge.plus")
                if let modified = currentBookmark.lastmodified {
                    metadataRow(label: "Last modified", value: formatTimestamp(modified.int64Value), icon: "clock.arrow.circlepath")
                }
                metadataRow(
                    label: "Status",
                    value: currentBookmark.available ? "Available" : "Unavailable",
                    icon: currentBookmark.available ? "checkmark.circle" : "exclamationmark.triangle",
                    valueColor: currentBookmark.available ? .green : .orange
                )
            }
        }
    }

    private func metadataRow(
        label: String,
        value: String,
        icon: String,
        valueColor: Color = .primary
    ) -> some View {
        HStack {
            Image(systemName: icon)
                .font(.caption)
                .foregroundStyle(.secondary)
                .frame(width: 20)
            Text(label)
                .foregroundStyle(.secondary)
            Spacer()
            Text(value)
                .foregroundStyle(valueColor)
        }
        .font(.callout)
    }

    // MARK: - Helpers

    @ViewBuilder
    private func sectionCard<Content: View>(
        title: String,
        icon: String,
        @ViewBuilder content: () -> Content
    ) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 6) {
                Image(systemName: icon)
                    .font(.caption)
                    .foregroundStyle(.tint)
                Text(title)
                    .font(.caption)
                    .fontWeight(.semibold)
                    .foregroundStyle(.secondary)
                    .textCase(.uppercase)
            }

            content()
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(Color(.systemBackground))
        )
    }

    private func formatTimestamp(_ epochSeconds: Int64) -> String {
        let date = Date(timeIntervalSince1970: TimeInterval(epochSeconds))
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }
}

// MARK: - Flow Layout for Tags

/// Simple flow layout that wraps tag chips onto multiple lines.
/// Reuses the project-level `FlowLayout` (defined in Deck/Components) — same module, same struct.
private struct FlowLayoutTags: View {
    let tags: [String]

    var body: some View {
        FlowLayout(spacing: 6) {
            ForEach(tags, id: \.self) { tag in
                Text(tag)
                    .font(.caption)
                    .fontWeight(.medium)
                    .foregroundStyle(.primary)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(
                        Capsule()
                            .fill(Color(.systemGray5))
                    )
            }
        }
    }
}
