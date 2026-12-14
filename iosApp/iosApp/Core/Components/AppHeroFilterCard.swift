import SwiftUI

/// Prominent "hero" filter card used at the top of sidebars (iPad) and feeds list (iPhone).
///
/// White text on a coloured background. Optional count badge, optional trailing chevron
/// (when used as a list-row-style card on iPhone). Used for the most-used filters of each
/// module:
/// - News: Unread (accent), Starred (orange)
/// - Notes: All notes (accent), Favorites (orange)
/// - Bookmarks: All bookmarks (accent)
/// - Deck: Upcoming cards (accent)
///
/// Mirrors the visual of the existing News `NewsFilterRow`, generalised so every module
/// shares the same hero treatment.
///
/// Usage:
/// ```swift
/// AppHeroFilterCard(
///     title: "Unread",
///     subtitle: "Articles not yet read",
///     icon: "circle.fill",
///     tint: AppColors.nextcloudBlue,
///     count: viewModel.totalUnreadCount,
///     isSelected: currentFilter == .unread,
///     showChevron: true
/// ) { onUnread() }
/// ```
struct AppHeroFilterCard: View {
    let title: String
    let subtitle: String
    let icon: String
    let tint: Color
    var count: Int? = nil
    var isSelected: Bool = false
    var showChevron: Bool = false
    let action: () -> Void

    /// Radius of the Mist family: the large one for the standalone iPhone card, a smaller one when it
    /// is stacked in the sidebar and competes with its neighbours.
    private var radius: CGFloat { showChevron ? MistScheme.cardRadius : MistScheme.smallRadius }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon)
                    .font(.title3)
                    .foregroundStyle(.white)

                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.headline)
                        .foregroundStyle(.white)

                    Text(subtitle)
                        .font(.caption)
                        .foregroundStyle(.white.opacity(0.8))
                }

                Spacer()

                if let count = count, count > 0 {
                    Text(count > 999 ? "999+" : "\(count)")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Color.white.opacity(0.3))
                        .clipShape(Capsule())
                }

                if showChevron {
                    Image(systemName: "chevron.right")
                        .font(.caption)
                        .foregroundStyle(.white.opacity(0.6))
                }
            }
            .padding(showChevron ? 18 : 14)
            .background { MistHeroSurface(tint: tint, radius: radius) }
            .overlay {
                // The "this is the active filter" mark. In Mist the edge is already half-opacity white, so the
                // selection goes up to full white instead of thickening the stroke.
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .strokeBorder(isSelected ? Color.white.opacity(0.9) : .clear, lineWidth: 2)
            }
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Previews

#Preview("Two heroes (sidebar style)") {
    List {
        AppHeroFilterCard(
            title: "All notes",
            subtitle: "Everything you've written",
            icon: "note.text",
            tint: AppColors.nextcloudBlue,
            count: 42,
            isSelected: true,
            showChevron: false
        ) { }

        AppHeroFilterCard(
            title: "Favorites",
            subtitle: "Your starred notes",
            icon: "star.fill",
            tint: .orange,
            count: 5,
            isSelected: false,
            showChevron: false
        ) { }
    }
    .listRowSpacing(8)
}

#Preview("Single hero (chevron iPhone style)") {
    AppHeroFilterCard(
        title: "Upcoming cards",
        subtitle: "View all upcoming cards",
        icon: "clock",
        tint: AppColors.nextcloudBlue,
        count: nil,
        isSelected: false,
        showChevron: true
    ) { }
    .padding()
}
