import SwiftUI

/// Standard sidebar row for a Quick Access filter (e.g. "All bookmarks", "Favorites",
/// "Recent"). Used across iPad split-view sidebars in Bookmarks and Notes.
///
/// Highlights when selected, optionally shows a numeric badge.
///
/// Usage:
/// ```swift
/// AppSidebarFilterRow(
///     icon: "bookmark.fill",
///     title: "All bookmarks",
///     isSelected: viewModel.activeFilter == .all,
///     count: viewModel.totalBookmarkCount
/// ) {
///     viewModel.selectFilter(.all)
/// }
/// ```
struct AppSidebarFilterRow: View {
    @Environment(\.appAccent) private var accent
    let icon: String
    let title: String
    let isSelected: Bool
    var count: Int? = nil
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack {
                Image(systemName: icon)
                    .foregroundStyle(isSelected ? accent : .secondary)
                    .frame(width: 24)
                Text(title)
                    .foregroundStyle(isSelected ? accent : .primary)
                Spacer()
                if let count = count, count > 0 {
                    Text("\(count)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 2)
                        .background(Capsule().fill(Color(.systemGray5)))
                }
            }
        }
        .listRowBackground(
            isSelected ? accent.opacity(0.1) : Color.clear
        )
    }
}

// MARK: - Previews

#Preview {
    List {
        AppSidebarFilterRow(icon: "bookmark.fill", title: "All bookmarks", isSelected: true, count: 24) { }
        AppSidebarFilterRow(icon: "clock.fill", title: "Recent", isSelected: false) { }
        AppSidebarFilterRow(icon: "star.fill", title: "Favorites", isSelected: false, count: 3) { }
    }
}
