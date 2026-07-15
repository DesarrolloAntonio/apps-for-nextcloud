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
                        .keyboardType(.URL)
                        .autocapitalization(.none)
                        .autocorrectionDisabled()
                }

                Section("Title") {
                    TextField("Bookmark title", text: $title)
                }

                Section("Description (Optional)") {
                    TextEditor(text: $description)
                        .frame(minHeight: 60)
                }

                Section("Tags (Optional)") {
                    TextField("tag1, tag2, tag3", text: $tagsText)
                        .autocapitalization(.none)
                }

                // Item 3: hide the picker when the destination is implicit (opened from
                // a folder's "+"). Show it only for the general top-bar "+".
                if lockToRoot {
                    Section("Folder") {
                        HStack {
                            Image(systemName: "folder.badge.minus")
                                .foregroundStyle(Color.nextcloudBlue)
                            Text("No folder (root)")
                            Spacer()
                        }
                    }
                } else if let lockedFolder {
                    Section("Folder") {
                        HStack {
                            Image(systemName: "folder.fill")
                                .foregroundStyle(Color.nextcloudBlue)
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
        _description = State(initialValue: bookmark.description)
        _url = State(initialValue: bookmark.url)
        _tagsText = State(initialValue: bookmark.tags.joined(separator: ", "))
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("URL") {
                    TextField("https://example.com", text: $url)
                        .keyboardType(.URL)
                        .autocapitalization(.none)
                        .autocorrectionDisabled()
                }

                Section("Title") {
                    TextField("Bookmark title", text: $title)
                }

                Section("Description") {
                    TextEditor(text: $description)
                        .frame(minHeight: 60)
                }

                Section("Tags") {
                    TextField("tag1, tag2, tag3", text: $tagsText)
                        .autocapitalization(.none)
                }
            }
            .navigationTitle("Edit Bookmark")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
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
