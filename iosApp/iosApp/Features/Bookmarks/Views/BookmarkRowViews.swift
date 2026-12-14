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
    /// Opens the URL in the browser. Parity with Android, which has "Open in browser".
    var onOpenInBrowser: (() -> Void)? = nil
    /// Opens the destination folder picker. Parity with Android ("Move to folder").
    var onMoveToFolder: (() -> Void)? = nil
    /// When true, the menu replaces Edit/Share with Restore + permanent delete copy.
    var trashMode: Bool = false
    /// Required when `trashMode == true`. Restores the bookmark from trash.
    var onRestore: (() -> Void)? = nil

    var body: some View {
        // `bm_row_{id}` is the same identifier as Compose's `testTag`, so a test case
        // is written once and works on both platforms.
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
            // The grid DOES need a card (without it you cannot tell where each one ends), and in Mist
            // that card is the glass one, the same as the Home tiles.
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
                // 44pt touch target (24 was hard to hit by finger).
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
    /// Opens the URL in the browser. Parity with Android, which has "Open in browser".
    var onOpenInBrowser: (() -> Void)? = nil
    /// Opens the destination folder picker. Parity with Android ("Move to folder").
    var onMoveToFolder: (() -> Void)? = nil
    /// When true, the menu replaces Edit/Share with Restore + permanent delete copy.
    var trashMode: Bool = false
    /// Required when `trashMode == true`. Restores the bookmark from trash.
    var onRestore: (() -> Void)? = nil

    /// The accent colour the user picks in Settings.
    ///
    /// A colour derived from the domain (the same site always getting the same tone) was tried and
    /// dropped: it is a colour NOBODY chose, and the day a bookmark has its own colour, as Deck
    /// boards already do, the two would fight. When that field exists it goes here first;
    /// until then, a single accent for all.
    @EnvironmentObject private var themeManager: ThemeManager
    private var tint: Color { themeManager.accentColor }

    /// Separates it from the row above. The hairline goes on TOP so that the first row of the group
    /// does not leave a line stuck to the card's rounded edge.
    var showsTopSeparator: Bool = true
    /// Not uploaded yet; like notes, it says so with a label.
    var isPending: Bool = false

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        // `bm_row_{id}` is the same identifier as Compose's `testTag`, so a test case
        // is written once and works on both platforms.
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

                    // The list row dropped **the description and the tags**, which the equivalent Android
                    // card (`BookmarkCard.kt`) does draw, and even the grid card next to it draws the tags,
                    // so it was not even consistent with itself. Without this, the list gives no way
                    // to see what a bookmark is about or how it is classified.
                    if !bookmark.descriptionText.isEmpty {
                        Text(bookmark.descriptionText)
                            .font(.system(size: 13))
                            .foregroundStyle(s.secondary)
                            .lineLimit(2)          // two lines, like Android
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
            // No longer has a card of its own: in Mist the rows go inside ONE glass group
            // (`MistGroup`) separated by hairlines, not as loose cards with space between them.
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
