import SwiftUI
import ComposeApp

// Pieces shared by the iPhone and iPad layouts of News.

// MARK: - Loading View

/// Loading indicator for feeds
struct NewsLoadingView: View {
    var initialSyncProgress: Int? = nil

    var body: some View {
        VStack(spacing: 16) {
            ProgressView()
                .controlSize(.large)
            if let progress = initialSyncProgress {
                Text("Syncing articles…")
                    .font(.headline)
                Text("\(progress) articles downloaded")
                    .font(.subheadline)
                    .monospacedDigit()
                    .foregroundStyle(.secondary)
            } else {
                Text("Loading feeds…")
                    .font(.headline)
                    .foregroundStyle(.secondary)
            }
        }
    }
}

// MARK: - Saved articles

/// The articles may be old. A line and not the alert of the errors: opening News without a connection is not one.
struct NewsSavedArticlesNotice: View {
    let text: String

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Label(text, systemImage: "wifi.slash")
            .font(.subheadline)
            .foregroundStyle(MistScheme.current(colorScheme).secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, MistScheme.pad)
    }
}

// MARK: - Sync Banner

/// Large "downloading articles" notice above the feed list. Feeds arrive in a second and articles
/// take much longer, so without it the list looks loaded and empty. It is only shown during the
/// full sync (`initialSyncProgress != nil`) or the initial load; a normal refresh keeps the small
/// indicator.
struct NewsSyncBanner: View {
    let progress: Int?

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 14) {
            ProgressView()
                .controlSize(.large)
                .tint(accent)
            VStack(alignment: .leading, spacing: 3) {
                Text("Syncing articles…")
                    .font(.headline)
                    .foregroundStyle(s.label)
                Text(progress.map { "\($0) articles downloaded" } ?? "Downloading feeds and articles")
                    .font(.subheadline)
                    .monospacedDigit()
                    .foregroundStyle(s.secondary)
                    .contentTransition(.numericText())
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 18)
        .padding(.horizontal, 20)
        .mistCard()
        .padding(.horizontal, MistScheme.pad)
        .accessibilityElement(children: .combine)
        .animation(.default, value: progress)
    }
}

// MARK: - Quick Filters Section

/// Section containing Unread and Starred filters
struct NewsQuickFiltersSection: View {
    let accentColor: Color
    let totalUnreadCount: Int
    let totalStarredCount: Int
    let currentFilter: NewsFilter
    let showAllArticles: Bool
    let onUnread: () -> Void
    let onStarred: () -> Void

    /// "Quick access": two compact rows in a glass group. Two full-width hero cards would take half the
    /// sidebar to show two numbers.
    var body: some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Quick access"))
            MistGroup {
                quickRow(title: String(localized: "Unread"), systemImage: "envelope.open.fill",
                         count: totalUnreadCount,
                         isSelected: showAllArticles && currentFilter == .unread,
                         showsTopSeparator: false, action: onUnread)
                quickRow(title: String(localized: "Starred"), systemImage: "star.fill",
                         count: totalStarredCount,
                         isSelected: showAllArticles && currentFilter == .starred,
                         showsTopSeparator: true, action: onStarred)
            }
        }
    }

    private func quickRow(title: String, systemImage: String, count: Int, isSelected: Bool,
                          showsTopSeparator: Bool, action: @escaping () -> Void) -> some View {
        MistGlyphRow(title: title,
                     systemImage: systemImage,
                     glyphColor: accentColor,
                     isSelected: isSelected,
                     selectionColor: accentColor,
                     showsTopSeparator: showsTopSeparator,
                     action: action) {
            if count > 0 {
                MistCount(value: count, tint: accentColor)
            }
            MistDisclosure()
        }
    }
}

// MARK: - Add Menu

/// Toolbar menu for adding feeds and folders
struct NewsAddMenu: View {
    let onAddFeed: () -> Void
    let onAddFolder: () -> Void

    var body: some View {
        Menu {
            Button {
                onAddFeed()
            } label: {
                SwiftUI.Label("Add Feed", systemImage: "plus.circle")
            }

            Button {
                onAddFolder()
            } label: {
                SwiftUI.Label("New Folder", systemImage: "folder.badge.plus")
            }
        } label: {
            Image(systemName: "plus")
        }
    }
}
