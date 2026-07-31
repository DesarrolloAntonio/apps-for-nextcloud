import SwiftUI
import ComposeApp

// MARK: - Tag Chip

/// Capsule-shaped tag chip used in horizontal tag scroll views and detail screens.
struct TagChip: View {
    @Environment(\.appAccent) private var accent
    let tag: String
    let isSelected: Bool
    /// Show a leading tag icon (used in the list filter row, not in detail screens).
    var showsIcon: Bool = false
    let onTap: () -> Void

    var body: some View {
        Button {
            onTap()
        } label: {
            HStack(spacing: 4) {
                if showsIcon {
                    Image(systemName: "tag")
                        .font(.caption2)
                }
                Text(tag)
                    .font(.caption)
                    .fontWeight(.medium)
            }
            .foregroundStyle(isSelected ? .white : .primary)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(
                Capsule()
                    .fill(isSelected ? accent : Color(.systemGray5))
            )
        }
    }
}

// MARK: - Stats Card

/// Three-column stats: bookmarks, folders, tags. Used in iPhone list view header.
struct BookmarksStatsCard: View {
    let bookmarksCount: Int
    let foldersCount: Int
    let tagsCount: Int

    var body: some View {
        HStack(spacing: 24) {
            statItem(value: "\(bookmarksCount)", label: "Bookmarks", icon: "bookmark.fill")
            Divider().frame(height: 30)
            statItem(value: "\(foldersCount)", label: "Folders", icon: "folder.fill")
            Divider().frame(height: 30)
            statItem(value: "\(tagsCount)", label: "Tags", icon: "tag.fill")
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(Color(.systemBackground))
        )
    }

    private func statItem(value: String, label: String, icon: String) -> some View {
        VStack(spacing: 4) {
            HStack(spacing: 4) {
                Image(systemName: icon)
                    .font(.caption)
                    .foregroundStyle(.tint)
                Text(value)
                    .font(.headline)
                    .fontWeight(.bold)
            }
            Text(label)
                .font(.caption)
                .foregroundStyle(.secondary)
        }
    }
}

// MARK: - Tags Horizontal Scroll

/// Horizontal scroll of tag chips. Tap to toggle.
struct BookmarksTagsScrollView: View {
    let tags: [String]
    let selectedTags: Set<String>
    let onToggle: (String) -> Void

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(tags, id: \.self) { tag in
                    TagChip(
                        tag: tag,
                        isSelected: selectedTags.contains(tag),
                        showsIcon: true
                    ) {
                        onToggle(tag)
                    }
                }
            }
            .padding(.horizontal, 16)
        }
    }
}

// MARK: - Array helper

/// De-duplicates an array of hashable elements while preserving order.
extension Array where Element: Hashable {
    func uniqued() -> [Element] {
        var seen = Set<Element>()
        return filter { seen.insert($0).inserted }
    }
}
