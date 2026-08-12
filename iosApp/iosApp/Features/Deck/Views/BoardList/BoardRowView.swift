import SwiftUI
import ComposeApp

// MARK: - Board Row View (iOS Notes style)

struct BoardRowView: View {
    let board: Board
    var isArchived: Bool = false
    var hasPendingSync: Bool = false
    var isSelected: Bool = false
    var onMenuAction: ((BoardMenuAction) -> Void)?

    var body: some View {
        HStack(spacing: 12) {
            // Board icon with color
            Image(systemName: isArchived ? "archivebox.fill" : "rectangle.split.3x3.fill")
                .font(.title2)
                .foregroundStyle(Color(hex: board.color).opacity(isArchived ? 0.5 : 1.0))
                .frame(width: 32)

            // Board info
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(board.title)
                        .font(.body)
                        .foregroundStyle(isArchived ? .secondary : .primary)
                        .lineLimit(1)

                    if hasPendingSync {
                        Image(systemName: "icloud.slash")
                            .font(.caption2)
                            .foregroundStyle(.red)
                    }

                    if isArchived {
                        Text("Archived")
                            .font(.caption2)
                            .foregroundStyle(.orange)
                    }
                }

                Text(countOf(board.users.count, "member"))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            Spacer()

            // Menu button (like Android)
            if let onMenuAction = onMenuAction {
                Menu {
                    Button {
                        onMenuAction(.open)
                    } label: {
                        SwiftUI.Label("Open board", systemImage: "arrow.up.forward.square")
                    }

                    Button {
                        onMenuAction(.details)
                    } label: {
                        SwiftUI.Label("Show details", systemImage: "info.circle")
                    }

                    Divider()

                    if isArchived {
                        Button {
                            onMenuAction(.unarchive)
                        } label: {
                            SwiftUI.Label("Unarchive board", systemImage: "tray.and.arrow.up")
                        }
                    } else {
                        Button {
                            onMenuAction(.edit)
                        } label: {
                            SwiftUI.Label("Edit board", systemImage: "pencil")
                        }

                        Button {
                            onMenuAction(.clone)
                        } label: {
                            SwiftUI.Label("Clone board", systemImage: "doc.on.doc")
                        }

                        Button {
                            onMenuAction(.archive)
                        } label: {
                            SwiftUI.Label("Archive board", systemImage: "archivebox")
                        }
                    }

                    Divider()

                    Button(role: .destructive) {
                        onMenuAction(.delete)
                    } label: {
                        SwiftUI.Label("Delete board", systemImage: "trash")
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.body)
                        .foregroundStyle(.secondary)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
            }
        }
        .padding(.vertical, 8)
        .padding(.horizontal, 12)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(isSelected ? Color(hex: board.color).opacity(0.15) : Color(.systemBackground))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(isSelected ? Color(hex: board.color) : Color.clear, lineWidth: 2)
        )
    }
}

// MARK: - Menu Actions

enum BoardMenuAction {
    case open
    case details
    case edit
    case clone
    case archive
    case unarchive
    case delete
}
