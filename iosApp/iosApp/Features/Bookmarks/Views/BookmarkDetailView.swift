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

    /// Live bookmark state from the ViewModel — picks up edits without dismissing the view. An edit can take it off the
    /// list it was opened from (a tag added in "Untagged"): then it is the one the ViewModel keeps for the detail.
    private var currentBookmark: Bookmark {
        if let listed = viewModel.bookmarks.first(where: { $0.id == bookmark.id }) { return listed }
        if let selected = viewModel.uiState.selectedBookmark, selected.id == bookmark.id { return selected }
        return bookmark
    }

    /// Folders this bookmark belongs to, at any depth of the tree.
    /// `Bookmark.folders` is exposed to Swift as `[KotlinInt]`, hence the `.int32Value` bridge.
    private var parentFolders: [Folder] {
        currentBookmark.folders.compactMap { viewModel.folder(withId: $0.int32Value) }
    }

    /// In the trash it can only be restored or deleted for good.
    private var inTrash: Bool { viewModel.isTrashFilter }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                headerSection
                actionButtons

                // Use `descriptionText`, NOT `.description`: the Kotlin data class exports its
                // toString() under the Obj-C `description` selector, so `.description` returns the
                // whole object dump instead of this field.
                if !currentBookmark.descriptionText.isEmpty {
                    sectionCard(title: String(localized: "Description"), icon: "text.alignleft") {
                        Text(currentBookmark.descriptionText)
                            .font(.body)
                            .foregroundStyle(.primary)
                    }
                }

                if !currentBookmark.tags.isEmpty {
                    sectionCard(title: String(localized: "Tags"), icon: "tag.fill") {
                        FlowLayoutTags(tags: Array(currentBookmark.tags))
                    }
                }

                if !parentFolders.isEmpty {
                    sectionCard(title: String(localized: "Folders"), icon: "folder.fill") {
                        VStack(alignment: .leading, spacing: 6) {
                            ForEach(parentFolders, id: \.id) { folder in
                                HStack(spacing: 6) {
                                    Image(systemName: "folder")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                    Text(folder.title)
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
                    if !inTrash {
                        Button {
                            showEditSheet = true
                        } label: {
                            SwiftUI.Label("Edit", systemImage: "pencil")
                        }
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
                        SwiftUI.Label(inTrash ? "Delete permanently" : "Delete",
                                      systemImage: inTrash ? "trash.slash" : "trash")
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
        // Outside the trash, not "permanently": the bookmark goes to the server's trash (it shows up in
        // /bookmark/deleted and can be restored). Same text as Android.
        .alert(inTrash ? "Delete permanently?" : "Move to trash?", isPresented: $showDeleteConfirm) {
            Button("Cancel", role: .cancel) { }
            Button(inTrash ? "Delete" : "Move to trash", role: .destructive) {
                if inTrash {
                    viewModel.permanentlyDeleteBookmark(currentBookmark)
                } else {
                    viewModel.deleteBookmark(bookmarkId: currentBookmark.id)
                }
                dismiss()
            }
        } message: {
            Text(inTrash
                 ? "\"\(currentBookmark.title)\" will be permanently deleted. This action cannot be undone."
                 : "\"\(currentBookmark.title)\" goes to the trash. You can restore it from there.")
        }
        .onAppear { viewModel.selectBookmark(bookmark) }
        .onDisappear { viewModel.selectBookmark(nil) }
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
                if inTrash {
                    viewModel.restoreBookmark(currentBookmark)
                    dismiss()
                } else {
                    showEditSheet = true
                }
            } label: {
                HStack {
                    Image(systemName: inTrash ? "arrow.uturn.backward" : "pencil")
                    Text(inTrash ? "Restore" : "Edit")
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
        sectionCard(title: String(localized: "Information"), icon: "info.circle") {
            VStack(spacing: 8) {
                metadataRow(label: String(localized: "Clicks"), value: "\(currentBookmark.clickcount)", icon: "hand.tap")
                metadataRow(label: String(localized: "Added"), value: formatTimestamp(currentBookmark.added), icon: "calendar.badge.plus")
                if let modified = currentBookmark.lastmodified {
                    metadataRow(label: String(localized: "Last modified"), value: formatTimestamp(modified.int64Value), icon: "clock.arrow.circlepath")
                }
                metadataRow(
                    label: String(localized: "Status"),
                    value: currentBookmark.available ? String(localized: "Available") : String(localized: "Unavailable"),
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

/// Tag chips that wrap onto multiple lines.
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
