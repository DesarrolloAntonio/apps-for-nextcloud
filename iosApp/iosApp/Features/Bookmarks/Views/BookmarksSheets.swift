import SwiftUI
import ComposeApp

// MARK: - Create Bookmark Sheet

struct CreateBookmarkSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var url = ""
    @State private var title = ""
    @State private var description = ""
    @State private var tagsText = ""
    @State private var selectedFolderId: Int32?

    let folders: [Folder]
    /// When non-nil the sheet is opened from a folder's "+" — the folder picker is hidden
    /// and the bookmark is always created in this folder (item 3).
    let lockedFolder: Folder?
    /// When true the sheet is opened from the "No folder" list's "+" — picker hidden,
    /// the bookmark is always created in root.
    let lockToRoot: Bool
    /// url, title, description, tags, folderId (nil = root / "No folder")
    let onCreate: (String, String, String, [String], Int32?) -> Void

    init(
        folders: [Folder],
        initialFolderId: Int32?,
        lockedFolder: Folder? = nil,
        lockToRoot: Bool = false,
        onCreate: @escaping (String, String, String, [String], Int32?) -> Void
    ) {
        self.folders = folders
        self.lockedFolder = lockedFolder
        self.lockToRoot = lockToRoot
        self.onCreate = onCreate
        _selectedFolderId = State(initialValue: lockedFolder?.id ?? initialFolderId)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("URL") {
                    TextField("https://example.com", text: $url)
                        .accessibilityIdentifier("bm_dlg_create_bookmark_url")
                        .keyboardType(.URL)
                        .autocapitalization(.none)
                        .autocorrectionDisabled()
                }

                Section("Title") {
                    TextField("Bookmark title", text: $title)
                        .accessibilityIdentifier("bm_dlg_create_bookmark_title")
                }

                Section("Description (Optional)") {
                    TextEditor(text: $description)
                        .frame(minHeight: 60)
                }

                Section("Tags (Optional)") {
                    TextField("tag1, tag2, tag3", text: $tagsText)
                        .accessibilityIdentifier("bm_dlg_create_bookmark_tags")
                        .autocapitalization(.none)
                }

                // Item 3: hide the picker when the destination is implicit (opened from
                // a folder's "+"). Show it only for the general top-bar "+".
                if lockToRoot {
                    Section("Folder") {
                        HStack {
                            Image(systemName: "folder.badge.minus")
                                .foregroundStyle(.tint)
                            Text("No folder (root)")
                            Spacer()
                        }
                    }
                } else if let lockedFolder {
                    Section("Folder") {
                        HStack {
                            Image(systemName: "folder.fill")
                                .foregroundStyle(.tint)
                            Text(lockedFolder.title)
                            Spacer()
                        }
                    }
                } else {
                    Section("Folder") {
                        Picker("Save to", selection: $selectedFolderId) {
                            Text("No folder (root)").tag(Int32?.none)
                            ForEach(folders, id: \.id) { folder in
                                Text(folder.title).tag(Int32?.some(folder.id))
                            }
                        }
                    }
                }
            }
            .navigationTitle("New Bookmark")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                        .accessibilityIdentifier("bm_dlg_create_bookmark_cancel")
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let tags = tagsText
                            .split(separator: ",")
                            .map { $0.trimmingCharacters(in: .whitespaces) }
                            .filter { !$0.isEmpty }
                        onCreate(url, title, description, tags, lockToRoot ? nil : (lockedFolder?.id ?? selectedFolderId))
                        dismiss()
                    }
                    .disabled(url.isEmpty || title.isEmpty)
                    .accessibilityIdentifier("bm_dlg_create_bookmark_confirm")
                }
            }
        }
    }
}

// MARK: - Edit Bookmark Sheet

struct EditBookmarkSheet: View {
    @Environment(\.dismiss) private var dismiss
    let bookmark: Bookmark

    @State private var title: String
    @State private var description: String
    @State private var url: String
    @State private var tagsText: String

    let onSave: (String, String, [String], String) -> Void

    init(bookmark: Bookmark, onSave: @escaping (String, String, [String], String) -> Void) {
        self.bookmark = bookmark
        self.onSave = onSave
        _title = State(initialValue: bookmark.title)
        // `descriptionText`, NOT `.description` (which returns the Kotlin object's toString dump —
        // pre-filling with that would let a save overwrite the real description). See Bookmark.kt.
        _description = State(initialValue: bookmark.descriptionText)
        _url = State(initialValue: bookmark.url)
        _tagsText = State(initialValue: bookmark.tags.joined(separator: ", "))
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("URL") {
                    TextField("https://example.com", text: $url)
                        .accessibilityIdentifier("bm_dlg_edit_bookmark_url")
                        .keyboardType(.URL)
                        .autocapitalization(.none)
                        .autocorrectionDisabled()
                }

                Section("Title") {
                    TextField("Bookmark title", text: $title)
                        .accessibilityIdentifier("bm_dlg_edit_bookmark_title")
                }

                Section("Description") {
                    TextEditor(text: $description)
                        .frame(minHeight: 60)
                }

                Section("Tags") {
                    TextField("tag1, tag2, tag3", text: $tagsText)
                        .accessibilityIdentifier("bm_dlg_edit_bookmark_tags")
                        .autocapitalization(.none)
                }
            }
            .navigationTitle("Edit Bookmark")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                        .accessibilityIdentifier("bm_dlg_edit_bookmark_cancel")
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let tags = tagsText
                            .split(separator: ",")
                            .map { $0.trimmingCharacters(in: .whitespaces) }
                            .filter { !$0.isEmpty }
                        onSave(title, description, tags, url)
                        dismiss()
                    }
                    .disabled(title.isEmpty || url.isEmpty)
                }
            }
        }
    }
}

// MARK: - Folder Name Sheet

/// Reusable sheet for creating or renaming folders.
struct FolderNameSheet: View {
    @Environment(\.dismiss) private var dismiss
    let title: String
    @State private var name: String
    let onSave: (String) -> Void

    init(title: String, initialName: String, onSave: @escaping (String) -> Void) {
        self.title = title
        self._name = State(initialValue: initialName)
        self.onSave = onSave
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField("Folder name", text: $name)
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(name)
                        dismiss()
                    }
                    .disabled(name.isEmpty)
                }
            }
        }
    }
}

// MARK: - Folder details

/// Read-only info sheet for a folder (Android-parity "Details" action).
struct FolderDetailsSheet: View {
    @Environment(\.dismiss) private var dismiss
    let folder: Folder
    /// Direct bookmark count — same map that feeds the sidebar badges.
    let count: Int?

    var body: some View {
        NavigationStack {
            Form {
                Section("Folder") {
                    LabeledContent("Name", value: folder.title)
                    if let owner = folder.userDisplayName ?? folder.userId, !owner.isEmpty {
                        LabeledContent("Owner", value: owner)
                    }
                }
                Section("Contents") {
                    LabeledContent("Bookmarks", value: "\(count ?? 0)")
                    LabeledContent("Subfolders", value: "\(folder.children?.count ?? 0)")
                }
            }
            .navigationTitle("Folder details")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

// MARK: - Move folder

/// Destination picker to move a folder (Android-parity "Move" action).
/// Excludes the folder itself and its whole subtree (a folder can't move into itself).
struct MoveFolderSheet: View {
    @Environment(\.dismiss) private var dismiss
    let folder: Folder
    let allFolders: [Folder]
    /// Logged-in username — foreign folders (owner != me) are not valid destinations.
    var currentUserId: String? = nil
    /// Called with the destination folder id (`-1` = root).
    let onMove: (Int32) -> Void

    private func isForeign(_ f: Folder) -> Bool {
        guard let owner = f.userId, let me = currentUserId, !me.isEmpty else { return false }
        return owner != me
    }

    private struct Destination: Identifiable {
        let id: Int32
        let title: String
        let level: Int
    }

    private var destinations: [Destination] {
        var forbidden: Set<Int32> = [folder.id]
        func markSubtree(_ f: Folder) {
            for child in f.children ?? [] {
                forbidden.insert(child.id)
                markSubtree(child)
            }
        }
        markSubtree(folder)

        var out: [Destination] = []
        func visit(_ list: [Folder], _ level: Int) {
            for f in list where !forbidden.contains(f.id) && !isForeign(f) {
                out.append(Destination(id: f.id, title: f.title, level: level))
                visit(f.children ?? [], level + 1)
            }
        }
        visit(allFolders, 0)
        return out
    }

    var body: some View {
        NavigationStack {
            List {
                Button {
                    onMove(-1)
                    dismiss()
                } label: {
                    SwiftUI.Label("No folder (root)", systemImage: "folder.badge.minus")
                }
                ForEach(destinations) { dest in
                    Button {
                        onMove(dest.id)
                        dismiss()
                    } label: {
                        HStack {
                            Image(systemName: "folder")
                            Text(dest.title)
                        }
                        .padding(.leading, CGFloat(dest.level) * 16)
                    }
                }
            }
            .navigationTitle("Move \"\(folder.title)\"")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
            }
        }
    }
}

// MARK: - Share folder

/// Folder sharing sheet (Android's ShareFolderDialog parity): public link toggle + copy,
/// participant list with edit/reshare permissions and delete, and add-user field.
/// State lives in the shared ViewModel (`showShareFolder` loads it; this view reads it live).
struct ShareFolderSheet: View {
    @ObservedObject var viewModel: BookmarksViewModelWrapper
    let folder: Folder
    let onDismiss: () -> Void

    @State private var newUsername = ""

    var body: some View {
        NavigationStack {
            Form {
                Section("Public link") {
                    Toggle("Anyone with the link", isOn: Binding(
                        get: { viewModel.folderPublicLink != nil },
                        set: { _ in viewModel.togglePublicLink() }
                    ))
                    if let link = viewModel.folderPublicLink {
                        HStack {
                            Text(link)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                                .truncationMode(.middle)
                            Spacer()
                            Button {
                                URLUtils.copyToClipboard(link)
                            } label: {
                                Image(systemName: "doc.on.doc")
                            }
                            .buttonStyle(.borderless)
                        }
                    }
                }

                Section("Shared with") {
                    if viewModel.isLoadingShares {
                        HStack {
                            ProgressView()
                            Text("Loading…").foregroundStyle(.secondary)
                        }
                    } else if viewModel.folderShares.isEmpty {
                        Text("Not shared with anyone yet")
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(viewModel.folderShares, id: \.id) { share in
                            VStack(alignment: .leading, spacing: 6) {
                                Text(share.participant)
                                    .fontWeight(.medium)
                                Toggle("Can edit", isOn: Binding(
                                    get: { share.canWrite },
                                    set: { viewModel.updateSharePermissions(
                                        shareId: share.id, canWrite: $0, canShare: share.canShare) }
                                ))
                                Toggle("Can reshare", isOn: Binding(
                                    get: { share.canShare },
                                    set: { viewModel.updateSharePermissions(
                                        shareId: share.id, canWrite: share.canWrite, canShare: $0) }
                                ))
                            }
                            .swipeActions {
                                Button(role: .destructive) {
                                    viewModel.deleteShare(shareId: share.id)
                                } label: {
                                    SwiftUI.Label("Remove", systemImage: "trash")
                                }
                            }
                        }
                    }
                }

                Section("Add person") {
                    HStack {
                        TextField("Username", text: $newUsername)
                            .autocapitalization(.none)
                            .autocorrectionDisabled()
                        Button("Add") {
                            viewModel.shareWithUser(
                                newUsername.trimmingCharacters(in: .whitespaces),
                                canWrite: false, canShare: false)
                            newUsername = ""
                        }
                        .disabled(newUsername.trimmingCharacters(in: .whitespaces).isEmpty)
                    }
                }
            }
            .navigationTitle("Share \"\(folder.title)\"")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { onDismiss() }
                }
            }
        }
    }
}

// MARK: - Bulk move folders

/// Destination picker for moving the bulk-selected folders (excludes the selected
/// folders and their subtrees). Same shape as MoveFolderSheet.
struct BulkMoveFolderSheet: View {
    @Environment(\.dismiss) private var dismiss
    let allFolders: [Folder]
    let excludedIds: Set<Int32>
    var currentUserId: String? = nil
    /// Titulo de la hoja. Parametrizado porque la misma hoja sirve para mover carpetas
    /// seleccionadas y para mover UN marcador («Move to folder», paridad con Android).
    var title: String = "Move selected folders"
    let onMove: (Int32) -> Void

    private func isForeign(_ f: Folder) -> Bool {
        guard let owner = f.userId, let me = currentUserId, !me.isEmpty else { return false }
        return owner != me
    }

    private struct Destination: Identifiable {
        let id: Int32
        let title: String
        let level: Int
    }

    private var destinations: [Destination] {
        var out: [Destination] = []
        func visit(_ list: [Folder], _ level: Int) {
            for f in list where !excludedIds.contains(f.id) && !isForeign(f) {
                out.append(Destination(id: f.id, title: f.title, level: level))
                visit(f.children ?? [], level + 1)
            }
        }
        visit(allFolders, 0)
        return out
    }

    var body: some View {
        NavigationStack {
            List {
                Button {
                    onMove(-1)
                    dismiss()
                } label: {
                    SwiftUI.Label("No folder (root)", systemImage: "folder.badge.minus")
                }
                ForEach(destinations) { dest in
                    Button {
                        onMove(dest.id)
                        dismiss()
                    } label: {
                        HStack {
                            Image(systemName: "folder")
                            Text(dest.title)
                        }
                        .padding(.leading, CGFloat(dest.level) * 16)
                    }
                }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
            }
        }
    }
}
