import SwiftUI
import ComposeApp

// MARK: - Board Row View (iOS Notes style)

struct BoardRowView: View {
    let board: Board
    var isArchived: Bool = false
    var hasPendingSync: Bool = false
    var isSelected: Bool = false
    var onMenuAction: ((BoardMenuAction) -> Void)?

    /// Separates it from the row above inside the glass group.
    var showsTopSeparator: Bool = true
    /// Chevron at the end? On iPhone the row leads to another screen and asks for it; in the iPad split it
    /// leads nowhere (the selection is shown in the adjacent pane) and would only steal width from the board
    /// name.
    var showsDisclosure: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let boardColor = Color(hex: board.color)
        return HStack(spacing: 13) {
            // The board color fills the square instead of tinting the glyph: each board is recognised by it.
            Image(systemName: isArchived ? "archivebox.fill" : "rectangle.split.3x3.fill")
                .font(.system(size: 18, weight: .medium))
                .foregroundStyle(boardColor.mistOnColor)
                .frame(width: 34, height: 34)
                .background {
                    RoundedRectangle(cornerRadius: 11, style: .continuous)
                        .fill(boardColor.opacity(isArchived ? 0.45 : 1.0))
                }

            // Board info
            VStack(alignment: .leading, spacing: 2) {
                Text(board.title)
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(isArchived ? s.secondary : s.label)
                    .lineLimit(1)
                    .truncationMode(.tail)

                HStack(spacing: 8) {
                    Text("\(board.users.count) members")
                        .font(.system(size: 13))
                        .foregroundStyle(s.secondary)

                    if hasPendingSync {
                        // Gold and not red: changes that are not uploaded yet are not an error.
                        MistChip(String(localized: "Pending"), accent: .gold)
                    }

                    if isArchived {
                        MistChip(String(localized: "board.archived", defaultValue: "Archived"), accent: .coral)
                    }
                }
            }

            Spacer(minLength: 8)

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
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(s.tertiary)
                        .frame(width: 36, height: 36)
                        .contentShape(Rectangle())
                }
            }

            if showsDisclosure {
                MistDisclosure()
            }
        }
        .padding(.leading, 18)
        .padding(.trailing, 14)
        .padding(.vertical, 11)
        .frame(minHeight: 58)
        // No card of its own: the row lives inside a `MistGroup`. The selection is marked with a sheet of the
        // board color, not with a 2 pt border.
        .background(isSelected ? boardColor.opacity(0.14) : .clear)
        .contentShape(Rectangle())
        .overlay(alignment: .top) {
            if showsTopSeparator {
                Rectangle()
                    .fill(s.separator)
                    .frame(height: 0.5)
                    .padding(.leading, 65)
            }
        }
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
