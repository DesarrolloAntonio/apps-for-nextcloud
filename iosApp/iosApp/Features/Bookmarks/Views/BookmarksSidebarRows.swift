import SwiftUI
import ComposeApp

// MARK: - Sidebar Folder Row

/// Single row in the iPad sidebar for a folder. Includes context menu for rename/delete.
struct BookmarksSidebarFolderRow: View {
    let folder: Folder
    let isSelected: Bool
    /// Optional bookmark count for this folder. Hidden when nil or 0.
    var count: Int? = nil
    let onSelect: () -> Void
    let onRename: () -> Void
    let onDelete: () -> Void

    var body: some View {
        Button(action: onSelect) {
            HStack {
                Image(systemName: "folder.fill")
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .secondary)
                    .frame(width: 24)
                Text(folder.title)
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .primary)
                Spacer()
                if let count = count, count > 0 {
                    Text("\(count)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .listRowBackground(
            isSelected ? Color.nextcloudBlue.opacity(0.1) : Color.clear
        )
        .contextMenu {
            Button(action: onRename) {
                SwiftUI.Label("Rename", systemImage: "pencil")
            }
            Button(role: .destructive, action: onDelete) {
                SwiftUI.Label("Delete", systemImage: "trash")
            }
        }
    }
}

// MARK: - Sidebar Tag Row

/// Single row in the iPad sidebar for a tag. Includes context menu for rename/delete.
struct BookmarksSidebarTagRow: View {
    let tag: String
    let isSelected: Bool
    let count: Int?
    let onToggle: () -> Void
    let onRename: () -> Void
    let onDelete: () -> Void

    var body: some View {
        Button(action: onToggle) {
            HStack {
                Image(systemName: "tag.fill")
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .secondary)
                    .frame(width: 24)
                Text(tag)
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .primary)
                Spacer()
                if let count = count, count > 0 {
                    Text("\(count)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .listRowBackground(
            isSelected ? Color.nextcloudBlue.opacity(0.1) : Color.clear
        )
        .contextMenu {
            Button(action: onRename) {
                SwiftUI.Label("Rename", systemImage: "pencil")
            }
            Button(role: .destructive, action: onDelete) {
                SwiftUI.Label("Delete", systemImage: "trash")
            }
        }
    }
}
