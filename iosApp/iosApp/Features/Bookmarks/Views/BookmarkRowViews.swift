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
                    Image(systemName: "globe")
                        .font(.title2)
                        .foregroundStyle(.tint)
                        .frame(width: 40, height: 40)
                        .background(accent.opacity(0.1))
                        .clipShape(RoundedRectangle(cornerRadius: 8))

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
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            // La rejilla SÍ necesita tarjeta —sin ella no se sabe dónde acaba cada una—, pero con
            // material en vez de `systemBackground`: así levanta del degradado en claro y en oscuro.
            .background(
                RoundedRectangle(cornerRadius: 16)
                    .fill(.regularMaterial)
            )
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
            HStack(spacing: 12) {
                Image(systemName: "globe")
                    .font(.title2)
                    .foregroundStyle(tint)
                    .frame(width: 48, height: 48)
                    .background(tint.opacity(0.14))
                    .clipShape(RoundedRectangle(cornerRadius: 12))

                VStack(alignment: .leading, spacing: 4) {
                    Text(bookmark.title)
                        .font(.subheadline)
                        .fontWeight(.semibold)
                        .lineLimit(1)
                        .foregroundStyle(.primary)

                    Text(URLUtils.formatForDisplay(bookmark.url))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)

                    // QA 2026-08-12: la fila de la lista se dejaba **la descripción y las
                    // etiquetas**, que la tarjeta equivalente de Android (`BookmarkCard.kt`) sí
                    // pinta — y las etiquetas las pinta hasta la tarjeta de rejilla de aquí al
                    // lado, así que ni siquiera era coherente consigo misma. Sin esto, en la lista
                    // no hay forma de ver de qué va un marcador ni cómo está clasificado.
                    if !bookmark.descriptionText.isEmpty {
                        Text(bookmark.descriptionText)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(2)          // dos líneas, como Android
                            .multilineTextAlignment(.leading)
                    }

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
                }

                Spacer()

                // Row-level status icons (Android parity: LinkOff + Archive on the card).
                if !bookmark.available {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .font(.caption)
                        .foregroundStyle(.orange)
                }
                if bookmark.archivedFile != nil {
                    Image(systemName: "archivebox")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }

                HStack(spacing: 4) {
                    Image(systemName: "hand.tap")
                    Text("\(bookmark.clickcount)")
                }
                .font(.caption)
                .foregroundStyle(tint)
                .padding(.horizontal, 8)
                .padding(.vertical, 4)
                .background(Capsule().fill(tint.opacity(0.12)))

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
                        // 44pt touch target (small icon was hard to hit by finger).
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
            }
            .padding(.vertical, 12)
            .padding(.horizontal, 14)
            .frame(maxWidth: .infinity, alignment: .leading)
            // Tarjeta con material y una sombra suave: cada marcador es un objeto con bordes
            // propios. El material se adapta solo a claro y oscuro, que es justo lo que fallaba
            // con `systemBackground` —negro puro sobre casi negro—.
            .background(
                RoundedRectangle(cornerRadius: 18)
                    .fill(.regularMaterial)
                    .shadow(color: .black.opacity(0.10), radius: 8, x: 0, y: 3)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
