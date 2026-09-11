import SwiftUI
import ComposeApp

// MARK: - Tag Chip

/// Capsule-shaped tag chip used in horizontal tag scroll views and detail screens.
struct TagChip: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.colorScheme) private var colorScheme
    private var mist: MistScheme { MistScheme.current(colorScheme) }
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
            .foregroundStyle(isSelected ? .white : mist.label)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(Capsule().fill(isSelected ? AnyShapeStyle(accent) : AnyShapeStyle(mist.fieldBg)))
            .overlay { Capsule().strokeBorder(isSelected ? .clear : mist.cardRim, lineWidth: 0.5) }
        }
    }
}

// MARK: - Stats Card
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
