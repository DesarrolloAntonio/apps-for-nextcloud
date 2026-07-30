import SwiftUI
import ComposeApp

// MARK: - Bookmark Grid Card

/// Grid-style card for a bookmark — used in grid view of List/Split.
struct BookmarkGridCard: View {
    let bookmark: Bookmark
    let onTap: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    /// Optional callback when user wants to view bookmark detail.
    /// If nil, tapping the card opens the URL directly (legacy behavior).
    var onShowDetail: (() -> Void)? = nil
    /// When true, the menu replaces Edit/Share with Restore + permanent delete copy.
    var trashMode: Bool = false
    /// Required when `trashMode == true`. Restores the bookmark from trash.
    var onRestore: (() -> Void)? = nil

    var body: some View {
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
                        .foregroundStyle(Color.nextcloudBlue)
                        .frame(width: 40, height: 40)
                        .background(Color.nextcloudBlue.opacity(0.1))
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
            }

            if trashMode, let onRestore = onRestore {
                Button {
                    onRestore()
                } label: {
                    SwiftUI.Label("Restore", systemImage: "arrow.uturn.backward")
                }

                Button {
                    URLUtils.copyToClipboard(bookmark.url)
                } label: {
                    SwiftUI.Label("Copy URL", systemImage: "doc.on.doc")
                }

                Divider()

                Button(role: .destructive) {
                    onDelete()
                } label: {
                    SwiftUI.Label("Delete permanently", systemImage: "trash.slash")
                }
            } else {
                Button {
                    onEdit()
                } label: {
                    SwiftUI.Label("Edit", systemImage: "pencil")
                }

                Button {
                    URLUtils.copyToClipboard(bookmark.url)
                } label: {
                    SwiftUI.Label("Copy URL", systemImage: "doc.on.doc")
                }

                Button {
                    URLUtils.shareURL(bookmark.url, title: bookmark.title)
                } label: {
                    SwiftUI.Label("Share", systemImage: "square.and.arrow.up")
                }

                Divider()

                Button(role: .destructive) {
                    onDelete()
                } label: {
                    SwiftUI.Label("Delete", systemImage: "trash")
                }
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
    /// When true, the menu replaces Edit/Share with Restore + permanent delete copy.
    var trashMode: Bool = false
    /// Required when `trashMode == true`. Restores the bookmark from trash.
    var onRestore: (() -> Void)? = nil

    /// Experimento de diseño — ver `BookmarkRowStyle`.
    @AppStorage("bookmarkRowStyle") private var rowStyleRaw: String = BookmarkRowStyle.news.rawValue
    private var rowStyle: BookmarkRowStyle { BookmarkRowStyle(rawValue: rowStyleRaw) ?? .news }

    private var tint: Color { bookmarkDomainTint(for: bookmark.url) }

    var body: some View {
        Button {
            if let onShowDetail = onShowDetail {
                onShowDetail()
            } else {
                onTap()
                URLUtils.open(bookmark.url)
            }
        } label: {
            HStack(spacing: rowStyle == .editorial ? 14 : 12) {
                if rowStyle == .editorial {
                    // Barra de color por dominio: el ancla visual que hace reconocible la lista sin
                    // tener que leer el host.
                    RoundedRectangle(cornerRadius: 2)
                        .fill(tint)
                        .frame(width: 4)
                        .frame(maxHeight: .infinity)
                }

                Image(systemName: "globe")
                    .font(rowStyle == .news ? .title3 : .title2)
                    .foregroundStyle(rowStyle == .news ? Color.nextcloudBlue : tint)
                    .frame(width: rowStyle == .news ? 40 : 48, height: rowStyle == .news ? 40 : 48)
                    .background((rowStyle == .news ? Color.nextcloudBlue : tint).opacity(0.14))
                    .clipShape(RoundedRectangle(cornerRadius: rowStyle == .news ? 8 : 12))

                VStack(alignment: .leading, spacing: rowStyle == .editorial ? 5 : 4) {
                    Text(bookmark.title)
                        .font(rowStyle == .editorial ? .title3 : .subheadline)
                        .fontWeight(rowStyle == .news ? .medium : .semibold)
                        .lineLimit(rowStyle == .editorial ? 2 : 1)
                        .multilineTextAlignment(.leading)
                        .foregroundStyle(.primary)

                    Text(URLUtils.formatForDisplay(bookmark.url))
                        .font(rowStyle == .editorial ? .caption.monospaced() : .caption)
                        .textCase(rowStyle == .editorial ? .uppercase : nil)
                        .tracking(rowStyle == .editorial ? 0.6 : 0)
                        .foregroundStyle(rowStyle == .editorial ? tint : Color.secondary)
                        .lineLimit(1)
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
                .foregroundStyle(rowStyle == .news ? Color.secondary : tint)
                .padding(.horizontal, rowStyle == .news ? 0 : 8)
                .padding(.vertical, rowStyle == .news ? 0 : 4)
                .background(
                    Capsule().fill(rowStyle == .news ? Color.clear : tint.opacity(0.12))
                )

                Menu {
                    if let onShowDetail = onShowDetail {
                        Button {
                            onShowDetail()
                        } label: {
                            SwiftUI.Label("View Details", systemImage: "info.circle")
                        }
                    }

                    if trashMode, let onRestore = onRestore {
                        Button {
                            onRestore()
                        } label: {
                            SwiftUI.Label("Restore", systemImage: "arrow.uturn.backward")
                        }

                        Button {
                            URLUtils.copyToClipboard(bookmark.url)
                        } label: {
                            SwiftUI.Label("Copy URL", systemImage: "doc.on.doc")
                        }

                        Divider()

                        Button(role: .destructive) {
                            onDelete()
                        } label: {
                            SwiftUI.Label("Delete permanently", systemImage: "trash.slash")
                        }
                    } else {
                        Button {
                            onEdit()
                        } label: {
                            SwiftUI.Label("Edit", systemImage: "pencil")
                        }

                        Button {
                            URLUtils.copyToClipboard(bookmark.url)
                        } label: {
                            SwiftUI.Label("Copy URL", systemImage: "doc.on.doc")
                        }

                        Button {
                            URLUtils.shareURL(bookmark.url, title: bookmark.title)
                        } label: {
                            SwiftUI.Label("Share", systemImage: "square.and.arrow.up")
                        }

                        Divider()

                        Button(role: .destructive) {
                            onDelete()
                        } label: {
                            SwiftUI.Label("Delete", systemImage: "trash")
                        }
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .foregroundStyle(.secondary)
                        // 44pt touch target (small icon was hard to hit by finger).
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
            }
            .padding(.vertical, rowStyle == .editorial ? 14 : (rowStyle == .elevated ? 12 : 10))
            .padding(.horizontal, rowStyle == .news ? 4 : 14)
            .frame(maxWidth: .infinity, alignment: .leading)
            // `news` va plana sobre el degradado; `elevated` es una tarjeta con relieve; `editorial`
            // pone un velo tenue del color del dominio para dar ritmo sin encerrar la fila.
            .background {
                switch rowStyle {
                case .news:
                    Color.clear
                case .elevated:
                    RoundedRectangle(cornerRadius: 18)
                        .fill(.regularMaterial)
                        .shadow(color: .black.opacity(0.10), radius: 8, x: 0, y: 3)
                case .editorial:
                    RoundedRectangle(cornerRadius: 14)
                        .fill(tint.opacity(0.06))
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
