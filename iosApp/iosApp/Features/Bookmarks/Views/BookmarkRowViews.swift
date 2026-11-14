import SwiftUI
import ComposeApp

// MARK: - Bookmark Grid Card

/// Grid-style card for a bookmark — used in grid view of List/Split.
struct BookmarkGridCard: View {
    @Environment(\.appAccent) private var accent
    let bookmark: Bookmark
    let onTap: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    /// Optional callback when user wants to view bookmark detail.
    /// If nil, tapping the card opens the URL directly (legacy behavior).
    var onShowDetail: (() -> Void)? = nil
    /// Abre la URL en el navegador. Paridad con Android, que sí tenía «Open in browser».
    var onOpenInBrowser: (() -> Void)? = nil
    /// Abre el selector de carpeta destino. Paridad con Android («Move to folder»).
    var onMoveToFolder: (() -> Void)? = nil
    /// When true, the menu replaces Edit/Share with Restore + permanent delete copy.
    var trashMode: Bool = false
    /// Required when `trashMode == true`. Restores the bookmark from trash.
    var onRestore: (() -> Void)? = nil

    var body: some View {
        // `bm_row_{id}` — el mismo identificador que el `testTag` de Compose, para que un
        // caso del plan de test se escriba una vez y valga en las dos plataformas.
        content
            .accessibilityIdentifier("bm_row_\(bookmark.id)")
    }

    private var content: some View {
        Button {
            if let onShowDetail = onShowDetail {
                onShowDetail()
            } else {
                onTap()
                URLUtils.open(bookmark.url)
            }
        } label: {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    MistSiteBadge(host: bookmark.url, size: 44)

                    Spacer()

                    bookmarkMenu
                }

                Text(bookmark.title)
                    .font(.subheadline)
                    .fontWeight(.medium)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                    .foregroundStyle(.primary)

                Text(URLUtils.formatForDisplay(bookmark.url))
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)

                if !bookmark.tags.isEmpty {
                    HStack(spacing: 4) {
                        ForEach(Array(bookmark.tags.prefix(2)), id: \.self) { tag in
                            Text(tag)
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(Color(.systemGray5))
                                .clipShape(Capsule())
                        }
                        if bookmark.tags.count > 2 {
                            Text("+\(bookmark.tags.count - 2)")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                    }
                }

                Spacer()

                HStack {
                    Image(systemName: "hand.tap")
                        .font(.caption2)
                    Text("\(bookmark.clickcount)")
                        .font(.caption2)

                    Spacer()

                    if !bookmark.available {
                        Image(systemName: "exclamationmark.triangle.fill")
                            .font(.caption)
                            .foregroundStyle(.orange)
                    }
                    if bookmark.archivedFile != nil {
                        Image(systemName: "archivebox")
                            .font(.caption)
                    }
                }
                .foregroundStyle(.secondary)
            }
            .padding(15)
            .frame(maxWidth: .infinity, alignment: .leading)
            // La rejilla SÍ necesita tarjeta —sin ella no se sabe dónde acaba cada una—, y en Mist
            // esa tarjeta es la de cristal, la misma que las baldosas de la Home.
            .mistCard(radius: 24)
        }
        .buttonStyle(.plain)
    }

    private var bookmarkMenu: some View {
        Menu {
            if let onShowDetail = onShowDetail {
                Button {
                    onShowDetail()
                } label: {
                    SwiftUI.Label("View Details", systemImage: "info.circle")
                }
                .accessibilityIdentifier("bm_action_details")
            }

            if trashMode, let onRestore = onRestore {
                Button {
                    onRestore()
                } label: {
                    SwiftUI.Label("Restore", systemImage: "arrow.uturn.backward")
                }
                .accessibilityIdentifier("bm_action_restore")

                Button {
                    URLUtils.copyToClipboard(bookmark.url)
                } label: {
                    SwiftUI.Label("Copy URL", systemImage: "doc.on.doc")
                }
                .accessibilityIdentifier("bm_action_copy")

                Divider()

                Button(role: .destructive) {
                    onDelete()
                } label: {
                    SwiftUI.Label("Delete permanently", systemImage: "trash.slash")
                }
                .accessibilityIdentifier("bm_action_delete_forever")
            } else {
                Button {
                    onEdit()
                } label: {
                    SwiftUI.Label("Edit", systemImage: "pencil")
                }
                .accessibilityIdentifier("bm_action_edit")

                if let onOpenInBrowser {
                    Button {
                        onOpenInBrowser()
                    } label: {
                        SwiftUI.Label("Open in browser", systemImage: "safari")
                    }
                    .accessibilityIdentifier("bm_action_open")
                }

                if let onMoveToFolder {
                    Button {
                        onMoveToFolder()
                    } label: {
                        SwiftUI.Label("Move to folder", systemImage: "folder")
                    }
                    .accessibilityIdentifier("bm_action_move")
                }

                Button {
                    URLUtils.copyToClipboard(bookmark.url)
                } label: {
                    SwiftUI.Label("Copy URL", systemImage: "doc.on.doc")
                }
                .accessibilityIdentifier("bm_action_copy")

                Button {
                    URLUtils.shareURL(bookmark.url, title: bookmark.title)
                } label: {
                    SwiftUI.Label("Share", systemImage: "square.and.arrow.up")
                }
                .accessibilityIdentifier("bm_action_share")

                Divider()

                Button(role: .destructive) {
                    onDelete()
                } label: {
                    SwiftUI.Label("Delete", systemImage: "trash")
                }
                .accessibilityIdentifier("bm_action_delete")
            }
        } label: {
            Image(systemName: "ellipsis")
                .foregroundStyle(.secondary)
                // 44pt touch target (24 was hard to hit by finger — reported 2026-07-16).
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
    }
}

// MARK: - Bookmark List Row

/// Compact horizontal row for a bookmark — used in list view of List/Split.
struct BookmarkListRow: View {
    let bookmark: Bookmark
    let onTap: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    /// Optional callback when user wants to view bookmark detail.
    /// If nil, tapping the row opens the URL directly (legacy behavior).
    var onShowDetail: (() -> Void)? = nil
    /// Abre la URL en el navegador. Paridad con Android, que sí tenía «Open in browser».
    var onOpenInBrowser: (() -> Void)? = nil
    /// Abre el selector de carpeta destino. Paridad con Android («Move to folder»).
    var onMoveToFolder: (() -> Void)? = nil
    /// When true, the menu replaces Edit/Share with Restore + permanent delete copy.
    var trashMode: Bool = false
    /// Required when `trashMode == true`. Restores the bookmark from trash.
    var onRestore: (() -> Void)? = nil

    /// El color de acento que el usuario elige en Ajustes.
    ///
    /// Se probó un color derivado del dominio —el mismo sitio, siempre el mismo tono— y se descartó:
    /// es un color que NADIE ha elegido, y el día que un marcador tenga color propio, como ya lo
    /// tienen los tableros de Deck, los dos pelearían. Cuando exista ese campo se añade aquí
    /// delante; hasta entonces, un solo acento para todos.
    @EnvironmentObject private var themeManager: ThemeManager
    private var tint: Color { themeManager.accentColor }

    /// La separa de la fila de arriba. La hairline va ARRIBA para que la primera fila del grupo
    /// no deje una línea pegada al borde redondeado de la tarjeta.
    var showsTopSeparator: Bool = true
    /// F22 (QA 2026-11-13): aún no ha subido; como las notas, lo dice con una etiqueta.
    var isPending: Bool = false

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        // `bm_row_{id}` — el mismo identificador que el `testTag` de Compose, para que un
        // caso del plan de test se escriba una vez y valga en las dos plataformas.
        content
            .accessibilityIdentifier("bm_row_\(bookmark.id)")
    }

    private var content: some View {
        let s = MistScheme.current(colorScheme)
        return Button {
            if let onShowDetail = onShowDetail {
                onShowDetail()
            } else {
                onTap()
                URLUtils.open(bookmark.url)
            }
        } label: {
            HStack(alignment: .top, spacing: 16) {
                MistSiteBadge(host: bookmark.url)

                VStack(alignment: .leading, spacing: 0) {
                    Text(bookmark.title)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(s.label)
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)

                    HStack(spacing: 8) {
                        if isPending {
                            MistChip("Pending", accent: .gold)
                        }
                        MistMetaLine(parts: [
                            MistSiteBadge.cleanHost(bookmark.url),
                            bookmark.clickcount > 0
                                ? "\(bookmark.clickcount) click\(bookmark.clickcount == 1 ? "" : "s")"
                                : ""
                        ])
                    }
                    .padding(.top, 3)

                    // QA 2026-08-12: la fila de la lista se dejaba **la descripción y las
                    // etiquetas**, que la tarjeta equivalente de Android (`BookmarkCard.kt`) sí
                    // pinta — y las etiquetas las pinta hasta la tarjeta de rejilla de aquí al
                    // lado, así que ni siquiera era coherente consigo misma. Sin esto, en la lista
                    // no hay forma de ver de qué va un marcador ni cómo está clasificado.
                    if !bookmark.descriptionText.isEmpty {
                        Text(bookmark.descriptionText)
                            .font(.system(size: 13))
                            .foregroundStyle(s.secondary)
                            .lineLimit(2)          // dos líneas, como Android
                            .multilineTextAlignment(.leading)
                            .fixedSize(horizontal: false, vertical: true)
                            .padding(.top, 6)
                    }

                    if !bookmark.tags.isEmpty {
                        HStack(spacing: 6) {
                            ForEach(Array(bookmark.tags.prefix(2)), id: \.self) { tag in
                                MistChip(tag, accent: .lilac)
                            }
                            if bookmark.tags.count > 2 {
                                Text("+\(bookmark.tags.count - 2)")
                                    .font(.system(size: 13))
                                    .foregroundStyle(s.secondary)
                            }
                        }
                        .padding(.top, 8)
                    }
                }

                Spacer(minLength: 4)

                // Row-level status icons (Android parity: LinkOff + Archive on the card).
                if !bookmark.available {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .font(.system(size: 13))
                        .foregroundStyle(s.warn)
                }
                if bookmark.archivedFile != nil {
                    Image(systemName: "archivebox")
                        .font(.system(size: 13))
                        .foregroundStyle(s.secondary)
                }

                Menu {
                    if let onShowDetail = onShowDetail {
                        Button {
                            onShowDetail()
                        } label: {
                            SwiftUI.Label("View Details", systemImage: "info.circle")
                        }
                        .accessibilityIdentifier("bm_action_details")
                    }

                    if trashMode, let onRestore = onRestore {
                        Button {
                            onRestore()
                        } label: {
                            SwiftUI.Label("Restore", systemImage: "arrow.uturn.backward")
                        }
                        .accessibilityIdentifier("bm_action_restore")

                        Button {
                            URLUtils.copyToClipboard(bookmark.url)
                        } label: {
                            SwiftUI.Label("Copy URL", systemImage: "doc.on.doc")
                        }
                        .accessibilityIdentifier("bm_action_copy")

                        Divider()

                        Button(role: .destructive) {
                            onDelete()
                        } label: {
                            SwiftUI.Label("Delete permanently", systemImage: "trash.slash")
                        }
                        .accessibilityIdentifier("bm_action_delete_forever")
                    } else {
                        Button {
                            onEdit()
                        } label: {
                            SwiftUI.Label("Edit", systemImage: "pencil")
                        }
                        .accessibilityIdentifier("bm_action_edit")

                        if let onOpenInBrowser {
                            Button {
                                onOpenInBrowser()
                            } label: {
                                SwiftUI.Label("Open in browser", systemImage: "safari")
                            }
                            .accessibilityIdentifier("bm_action_open")
                        }

                        if let onMoveToFolder {
                            Button {
                                onMoveToFolder()
                            } label: {
                                SwiftUI.Label("Move to folder", systemImage: "folder")
                            }
                            .accessibilityIdentifier("bm_action_move")
                        }

                        Button {
                            URLUtils.copyToClipboard(bookmark.url)
                        } label: {
                            SwiftUI.Label("Copy URL", systemImage: "doc.on.doc")
                        }
                        .accessibilityIdentifier("bm_action_copy")

                        Button {
                            URLUtils.shareURL(bookmark.url, title: bookmark.title)
                        } label: {
                            SwiftUI.Label("Share", systemImage: "square.and.arrow.up")
                        }
                        .accessibilityIdentifier("bm_action_share")

                        Divider()

                        Button(role: .destructive) {
                            onDelete()
                        } label: {
                            SwiftUI.Label("Delete", systemImage: "trash")
                        }
                        .accessibilityIdentifier("bm_action_delete")
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .foregroundStyle(s.tertiary)
                        // 44pt touch target (small icon was hard to hit by finger).
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
            }
            .padding(.vertical, 13)
            .padding(.leading, 18)
            .padding(.trailing, 4)
            .frame(maxWidth: .infinity, alignment: .leading)
            // Ya no lleva tarjeta propia: en Mist las filas van dentro de UN grupo de cristal
            // (`MistGroup`) separadas por hairlines, no como tarjetas sueltas con aire entre ellas.
            .contentShape(Rectangle())
            .overlay(alignment: .top) {
                if showsTopSeparator {
                    Rectangle()
                        .fill(s.separator)
                        .frame(height: 0.5)
                        .padding(.leading, 74)
                }
            }
        }
        .buttonStyle(.plain)
    }
}
