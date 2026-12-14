import SwiftUI
import ComposeApp

// MARK: - Sidebar Category Row

/// Single row in the iPad sidebar for a note category.
struct NotesSidebarCategoryRow: View {
    @Environment(\.appAccent) private var accent
    let category: String
    let isSelected: Bool
    let count: Int
    /// The "Uncategorized" row uses another icon so it doesn't look like one more category.
    var icon: String = "tag.fill"
    /// Separates it from the row above inside the glass group. It goes **before** `onSelect`
    /// because the memberwise init requires declaration order.
    var showsTopSeparator: Bool = true
    let onSelect: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        MistGlyphRow(title: category,
                     systemImage: icon,
                     isSelected: isSelected,
                     selectionColor: accent,
                     showsTopSeparator: showsTopSeparator,
                     action: onSelect) {
            if count > 0 {
                Text("\(count)")
                    .font(.system(size: 15))
                    .foregroundStyle(MistScheme.current(colorScheme).tertiary)
            }
            MistDisclosure()
        }
    }
}
