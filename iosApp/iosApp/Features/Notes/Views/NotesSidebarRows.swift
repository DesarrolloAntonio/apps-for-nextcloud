import SwiftUI
import ComposeApp

// MARK: - Sidebar Category Row

/// Single row in the iPad sidebar for a note category.
struct NotesSidebarCategoryRow: View {
    @Environment(\.appAccent) private var accent
    let category: String
    let isSelected: Bool
    let count: Int
    let onSelect: () -> Void

    var body: some View {
        Button(action: onSelect) {
            HStack {
                Image(systemName: "tag.fill")
                    .foregroundStyle(isSelected ? accent : .secondary)
                    .frame(width: 24)
                Text(category)
                    .foregroundStyle(isSelected ? accent : .primary)
                Spacer()
                if count > 0 {
                    Text("\(count)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .listRowBackground(
            isSelected ? accent.opacity(0.1) : Color.clear
        )
    }
}
