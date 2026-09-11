import SwiftUI
import ComposeApp

// MARK: - Sidebar Folder Row

/// Single row in the sidebar for a folder. Includes context menu for rename/delete.
///
/// Supports tree rendering (Android parity): `level` indents the row, and when
/// `isExpanded` is non-nil a chevron to the LEFT of the folder icon toggles the
/// children (nil = leaf folder, no chevron).
struct BookmarksSidebarFolderRow: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.colorScheme) private var colorScheme
    let folder: Folder
    let isSelected: Bool
    /// Optional bookmark count for this folder. Hidden when nil or 0.
    var count: Int? = nil
    /// Tree depth (0 = top level). Indents the row.
    var level: Int = 0
    /// nil = no subfolders (no chevron). true/false = expanded state of the chevron.
    var isExpanded: Bool? = nil
    var onToggleExpand: () -> Void = {}
    let onSelect: () -> Void
    let onRename: () -> Void
    let onDelete: () -> Void
    var onDetails: () -> Void = {}
    var onMove: () -> Void = {}
    var onShare: () -> Void = {}
    /// Bulk-selection mode: row shows a checkmark and taps toggle instead of navigating.
    var isSelectionMode: Bool = false
    var isChecked: Bool = false
    var onToggleSelection: () -> Void = {}
    /// ¿Se puede gestionar? Ser el dueño no basta: una carpeta compartida CON escritura también
    /// se toca (lo dice `canWrite` del servidor). Si es `false`, sólo *Details* — y se explica.
    var canManage: Bool = true
    /// Quién la comparte, para poder decirlo en el menú en vez de quitar las opciones sin más.
    var sharedByDisplayName: String? = nil
    /// La separa de la fila de arriba. Ver el `overlay` de abajo.
    var showsTopSeparator: Bool = true

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Button(action: isSelectionMode ? onToggleSelection : onSelect) {
            HStack(spacing: 13) {
                if isSelectionMode {
                    Image(systemName: isChecked ? "checkmark.circle.fill" : "circle")
                        .foregroundStyle(isChecked ? accent : s.secondary)
                }
                // En Mist la carpeta va en el color de la sección, no en gris: es lo que
                // distingue una carpeta de verdad del «No folder» punteado que la precede.
                Image(systemName: "folder.fill")
                    .font(.system(size: 22))
                    .foregroundStyle(isSelected ? accent : accent.opacity(0.85))
                    .frame(width: 24)
                Text(folder.title)
                    .font(.system(size: 17))
                    .foregroundStyle(isSelected ? accent : s.label)
                    .lineLimit(1)
                    .truncationMode(.tail)
                Spacer(minLength: 8)
                if let count = count, count > 0 {
                    Text("\(count)")
                        .font(.system(size: 15))
                        .foregroundStyle(s.tertiary)
                }
                // Trailing expand/collapse — a leading chevron shifts the row's content and
                // makes top-level folders LOOK nested (decisión final 2026-07-16).
                if let isExpanded {
                    Button(action: onToggleExpand) {
                            Image(systemName: isExpanded ? "chevron.down" : "chevron.right")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(s.tertiary)
                            // 36pt touch target (20 was nearly impossible to hit by finger).
                            .frame(width: 36, height: 36)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.borderless)
                    .accessibilityIdentifier("bm_folder_chevron_\(folder.id)")
                }
                // Visible actions menu (long-press is not discoverable — Android kebab parity).
                Menu {
                    folderActions
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(s.tertiary)
                        // 36pt touch target (20 was nearly impossible to hit by finger).
                        .frame(width: 36, height: 36)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.borderless)
                .accessibilityIdentifier("bm_folder_menu_\(folder.id)")
            }
            .padding(.leading, 18 + CGFloat(level) * 16)
            .padding(.trailing, 4)
            .padding(.vertical, 6)
            .frame(minHeight: 52)
            .background(isSelected ? accent.opacity(0.10) : .clear)
            .contentShape(Rectangle())
            .overlay(alignment: .top) {
                // Hairline ARRIBA: dentro del grupo la primera fila es siempre «No folder», así
                // que todas las carpetas la llevan y ninguna línea toca el borde redondeado.
                if showsTopSeparator {
                    Rectangle()
                        .fill(s.separator)
                        .frame(height: 0.5)
                        .padding(.leading, 55 + CGFloat(level) * 16)
                }
            }
        }
        .buttonStyle(.plain)
        .contextMenu {
            folderActions
        }
        .accessibilityIdentifier("bm_folder_row_\(folder.id)")
    }

    /// Shared action list — shown both in the visible ⋮ menu and on long-press.
    @ViewBuilder
    private var folderActions: some View {
        // Cuando faltan acciones hay que DECIR por qué: antes desaparecían cinco entradas sin
        // explicación y parecía que la app estuviera rota.
        if !canManage {
            SwiftUI.Label(
                sharedByDisplayName.map { "Shared by \($0) · read-only" } ?? "Shared with you · read-only",
                systemImage: "lock"
            )
            Divider()
        }
        Button(action: onDetails) {
            SwiftUI.Label("Details", systemImage: "info.circle")
        }
        if canManage {
            Button(action: onToggleSelection) {
                SwiftUI.Label("Select", systemImage: "checkmark.circle")
            }
            Button(action: onShare) {
                SwiftUI.Label("Share", systemImage: "square.and.arrow.up")
            }
            Button(action: onRename) {
                SwiftUI.Label("Rename", systemImage: "pencil")
            }
            Button(action: onMove) {
                SwiftUI.Label("Move", systemImage: "folder")
            }
            Divider()
            Button(role: .destructive, action: onDelete) {
                SwiftUI.Label("Delete", systemImage: "trash")
            }
        }
    }
}

/// Recursive tree renderer: the folder's row plus, when expanded, its children —
/// mirrors Android's `SidebarFolderTreeItem`. Expansion state lives in the parent
/// (`expandedIds`) so it survives navigation pushes.
struct BookmarksSidebarFolderTree: View {
    let folder: Folder
    let level: Int
    @Binding var expandedIds: Set<Int32>
    @ObservedObject var viewModel: BookmarksViewModelWrapper
    let onNavigate: () -> Void
    let onRenameFolder: (Folder) -> Void
    /// IOS-14: el borrado lo confirma quien monta la barra lateral; aquí sólo se pide.
    let onDeleteFolder: (Folder) -> Void
    let onFolderDetails: (Folder) -> Void
    let onMoveFolder: (Folder) -> Void
    let onShareFolder: (Folder) -> Void

    /// El padre ya era gestionable: el permiso de una carpeta compartida baja a sus hijas.
    var inheritedWrite: Bool = false

    var body: some View {
        let children = folder.children ?? []
        let canManage = viewModel.canManageFolder(folder, inherited: inheritedWrite)
        BookmarksSidebarFolderRow(
            folder: folder,
            isSelected: viewModel.selectedFolder?.id == folder.id,
            count: viewModel.folderCounts[folder.id],
            level: level,
            isExpanded: children.isEmpty ? nil : expandedIds.contains(folder.id),
            onToggleExpand: {
                if expandedIds.contains(folder.id) {
                    expandedIds.remove(folder.id)
                } else {
                    expandedIds.insert(folder.id)
                }
            },
            onSelect: {
                viewModel.navigateToFolder(folder)
                onNavigate()
            },
            onRename: { onRenameFolder(folder) },
            onDelete: { onDeleteFolder(folder) },
            onDetails: { onFolderDetails(folder) },
            onMove: { onMoveFolder(folder) },
            onShare: { onShareFolder(folder) },
            isSelectionMode: viewModel.isFolderSelectionMode,
            isChecked: viewModel.selectedFolderIds.contains(folder.id),
            onToggleSelection: { viewModel.toggleFolderSelection(folder.id) },
            canManage: canManage,
            sharedByDisplayName: folder.userDisplayName
        )

        if !children.isEmpty && expandedIds.contains(folder.id) {
            ForEach(children, id: \.id) { child in
                BookmarksSidebarFolderTree(
                    folder: child,
                    level: level + 1,
                    expandedIds: $expandedIds,
                    viewModel: viewModel,
                    onNavigate: onNavigate,
                    onRenameFolder: onRenameFolder,
                    onDeleteFolder: onDeleteFolder,
                    onFolderDetails: onFolderDetails,
                    onMoveFolder: onMoveFolder,
                    onShareFolder: onShareFolder,
                    inheritedWrite: canManage
                )
            }
        }
    }
}

// MARK: - Sidebar Tag Row

/// Single row in the iPad sidebar for a tag. Includes context menu for rename/delete.
struct BookmarksSidebarTagRow: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.colorScheme) private var colorScheme
    let tag: String
    let isSelected: Bool
    let count: Int?
    /// La separa de la fila de arriba. Ver `MistGlyphRow`.
    var showsTopSeparator: Bool = true
    let onToggle: () -> Void
    let onRename: () -> Void
    let onDelete: () -> Void

    var body: some View {
        MistGlyphRow(title: tag,
                     systemImage: "tag.fill",
                     isSelected: isSelected,
                     selectionColor: accent,
                     showsTopSeparator: showsTopSeparator,
                     action: onToggle) {
            if let count = count, count > 0 {
                Text("\(count)")
                    .font(.system(size: 15))
                    .foregroundStyle(MistScheme.current(colorScheme).tertiary)
            }
        }
        .contextMenu {
            Button(action: onRename) {
                SwiftUI.Label("Rename", systemImage: "pencil")
            }
            .accessibilityIdentifier("bm_tag_rename")
            Button(role: .destructive, action: onDelete) {
                SwiftUI.Label("Delete", systemImage: "trash")
            }
            .accessibilityIdentifier("bm_tag_delete")
        }
        // El identificador lleva el NOMBRE de la etiqueta porque es lo que la distingue —
        // no hay id numérico— y además no se traduce.
        .accessibilityIdentifier("bm_tag_row_\(tag)")
    }
}
