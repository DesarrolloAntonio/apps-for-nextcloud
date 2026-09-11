import SwiftUI
import ComposeApp

// MARK: - Board Row View (iOS Notes style)

struct BoardRowView: View {
    let board: Board
    var isArchived: Bool = false
    var hasPendingSync: Bool = false
    var isSelected: Bool = false
    var onMenuAction: ((BoardMenuAction) -> Void)?

    /// La separa de la fila de arriba dentro del grupo de cristal.
    var showsTopSeparator: Bool = true
    /// ¿Chevron al final? En el iPhone la fila lleva a otra pantalla y lo pide; en el split del
    /// iPad no lleva a ningún sitio —la selección se ve en el panel de al lado— y ahí sólo roba
    /// ancho al nombre del tablero, que se truncaba.
    var showsDisclosure: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let boardColor = Color(hex: board.color)
        return HStack(spacing: 13) {
            // El color del tablero pasa de ser el tinte del glifo a ser la LÁMINA: en el lienzo
            // cada tablero se reconoce por su cuadrado de color, no por un icono teñido.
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
                    Text(countOf(board.users.count, "member"))
                        .font(.system(size: 13))
                        .foregroundStyle(s.secondary)

                    if hasPendingSync {
                        // El chip dorado del lienzo: «esto tiene cambios sin subir». Antes era un
                        // iconito rojo de nube tachada pegado al título, que se leía como error.
                        MistChip("Pending", accent: .gold)
                    }

                    if isArchived {
                        MistChip("Archived", accent: .coral)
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
        // Sin tarjeta propia: la fila vive dentro de un `MistGroup`. La selección se marca con una
        // lámina del color del tablero, no con un borde de 2 pt.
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
