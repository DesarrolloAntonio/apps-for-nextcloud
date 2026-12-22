import SwiftUI
import ComposeApp

// MARK: - Rename

/// Rename sheet for a feed or a folder.
///
/// The title of a feed belongs to the client: the server stores whatever you set and does not overwrite it again with
/// the RSS one. Mirrors Android's `RenameFeedDialog`.
struct NewsRenameSheet: View {
    enum Kind {
        case feed, folder

        var title: String {
            switch self {
            case .feed: return String(localized: "Rename feed")
            case .folder: return String(localized: "Rename folder")
            }
        }

        var field: String {
            switch self {
            case .feed: return String(localized: "Feed name")
            case .folder: return String(localized: "Folder name")
            }
        }
    }

    let kind: Kind
    let currentName: String
    let onCancel: () -> Void
    let onConfirm: (String) -> Void

    @State private var name: String = ""
    @FocusState private var focusedField: Bool

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField(kind.field, text: $name)
                        .focused($focusedField)
                        .submitLabel(.done)
                        .onSubmit { if canSave { onConfirm(name.trimmed) } }
                }
            }
            .navigationTitle(kind.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { onCancel() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { onConfirm(name.trimmed) }
                        .disabled(!canSave)
                }
            }
        }
        .onAppear {
            name = currentName
            focusedField = true
        }
    }

    private var canSave: Bool {
        !name.trimmed.isEmpty && name.trimmed != currentName
    }
}

// MARK: - Move a feed to a folder

/// "Move to folder" sheet. Mirrors Android's `MoveFeedDialog`.
struct FeedMoveSheet: View {
    let feed: NewsFeed
    let folders: [NewsFolder]
    let onCancel: () -> Void
    /// `nil` = root.
    let onConfirm: (Int64?) -> Void

    @State private var selected: Int64?

    /// In the News API the root is `folderId == 0`, not `nil`; it is shown as "No folder".
    private var current: Int64? {
        guard let id = feed.folderId?.int64Value, id != 0 else { return nil }
        return id
    }

    var body: some View {
        NavigationStack {
            List {
                if folders.isEmpty {
                    Text("You don't have any folders yet. Create one first.")
                        .foregroundStyle(.secondary)
                } else {
                    row(title: String(localized: "No folder"), id: nil)
                    ForEach(folders, id: \.id) { folder in
                        row(title: folder.name, id: folder.id)
                    }
                }
            }
            .navigationTitle("Move feed")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { onCancel() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Move") { onConfirm(selected) }
                        .disabled(folders.isEmpty || selected == current)
                }
            }
        }
        .onAppear { selected = current }
    }

    @ViewBuilder
    private func row(title: String, id: Int64?) -> some View {
        Button {
            selected = id
        } label: {
            HStack {
                Text(title)
                    .foregroundStyle(.primary)
                Spacer()
                if selected == id {
                    Image(systemName: "checkmark")
                        .foregroundStyle(.tint)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}
