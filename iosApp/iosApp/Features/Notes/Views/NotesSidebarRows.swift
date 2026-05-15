import SwiftUI
import ComposeApp

// MARK: - Sidebar Category Row

/// Single row in the iPad sidebar for a note category.
struct NotesSidebarCategoryRow: View {
    let category: String
    let isSelected: Bool
    let count: Int
    let onSelect: () -> Void

    var body: some View {
        Button(action: onSelect) {
            HStack {
                Image(systemName: "tag.fill")
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .secondary)
                    .frame(width: 24)
                Text(category)
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .primary)
                Spacer()
                if count > 0 {
                    Text("\(count)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .listRowBackground(
            isSelected ? Color.nextcloudBlue.opacity(0.1) : Color.clear
        )
    }
}
