import SwiftUI
import ComposeApp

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
                    FilterChip(
                        text: tag,
                        isSelected: selectedTags.contains(tag),
                        systemImage: "tag"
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
