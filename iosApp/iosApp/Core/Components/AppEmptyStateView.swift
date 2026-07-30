import SwiftUI

// MARK: - App Empty State View

/// Standard empty state view used across the app.
/// Displays an icon, title, description, and optional action button.
///
/// Usage:
/// ```swift
/// AppEmptyStateView(
///     icon: "rectangle.stack",
///     title: "No Boards",
///     description: "Create your first board to get started.",
///     actionTitle: "Create Board",
///     accentColor: .blue
/// ) {
///     showCreateSheet = true
/// }
/// ```
struct AppEmptyStateView: View {
    /// SF Symbol name for the icon
    let icon: String

    /// Main title text
    let title: String

    /// Description text explaining the empty state
    let description: String

    /// Optional button title (no button if nil)
    var actionTitle: String?

    /// Color for the action button
    var accentColor: Color = AppColors.nextcloudBlue

    /// Action to perform when button is tapped
    var onAction: (() -> Void)?

    var body: some View {
        ContentUnavailableView {
            Label(title, systemImage: icon)
        } description: {
            Text(description)
        } actions: {
            if let actionTitle = actionTitle, let onAction = onAction {
                Button {
                    onAction()
                } label: {
                    Text(actionTitle)
                }
                .buttonStyle(.borderedProminent)
                .tint(accentColor)
            }
        }
    }
}

// MARK: - Predefined Empty States

extension AppEmptyStateView {
    /// Empty state for boards list
    static func noBoards(accentColor: Color = AppColors.nextcloudBlue, onCreate: @escaping () -> Void) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "rectangle.stack",
            title: AppStrings.noBoards,
            description: AppStrings.createFirstBoard,
            actionTitle: AppStrings.createBoard,
            accentColor: accentColor,
            onAction: onCreate
        )
    }

    /// Empty state for stacks in a board
    /// Gemelo de `NoSearchResultsContent` en Android: un tablero que se queda sin columnas **porque
    /// el buscador no encuentra nada** no es un tablero vacío. Ofrecer «Add Stack» ahí es mentira.
    static func noSearchResults(query: String) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "magnifyingglass",
            title: "No matches",
            description: "Nothing on this board matches \"\(query)\""
        )
    }

    static func noStacks(accentColor: Color, onCreate: @escaping () -> Void) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "rectangle.split.3x3",
            title: AppStrings.noStacks,
            description: AppStrings.createFirstStack,
            actionTitle: AppStrings.addStack,
            accentColor: accentColor,
            onAction: onCreate
        )
    }

    /// Empty state for bookmarks
    static func noBookmarks(onCreate: @escaping () -> Void) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "bookmark",
            title: AppStrings.noBookmarks,
            description: AppStrings.createFirstBookmark,
            actionTitle: AppStrings.addBookmark,
            accentColor: AppColors.nextcloudBlue,
            onAction: onCreate
        )
    }

    /// Empty state for news feeds
    static func noFeeds(accentColor: Color, onAddFeed: @escaping () -> Void) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "newspaper",
            title: AppStrings.noFeeds,
            description: AppStrings.addFirstFeed,
            actionTitle: AppStrings.addFeed,
            accentColor: accentColor,
            onAction: onAddFeed
        )
    }

    /// Empty state for articles
    static func noArticles() -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "doc.text",
            title: AppStrings.noArticles,
            description: AppStrings.noArticlesInFeed
        )
    }

    /// Empty state for upcoming cards
    static func noUpcomingCards() -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "calendar",
            title: AppStrings.noUpcomingCards,
            description: AppStrings.noCardsWithDueDates
        )
    }

    /// Empty state for notes (with optional create action)
    static func noNotes(onCreate: (() -> Void)? = nil) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "note.text",
            title: AppStrings.noNotes,
            description: AppStrings.createFirstNote,
            actionTitle: onCreate != nil ? AppStrings.createNote : nil,
            accentColor: AppColors.nextcloudBlue,
            onAction: onCreate
        )
    }
}

// MARK: - Previews

#Preview("With Action") {
    AppEmptyStateView(
        icon: "rectangle.stack",
        title: "No Boards",
        description: "Create your first board to get started.",
        actionTitle: "Create Board"
    ) {
        debugLog("Create tapped")
    }
}

#Preview("Without Action") {
    AppEmptyStateView(
        icon: "doc.text",
        title: "No Articles",
        description: "No articles found in this feed"
    )
}

#Preview("No Boards") {
    AppEmptyStateView.noBoards { }
}

#Preview("No Feeds") {
    AppEmptyStateView.noFeeds(accentColor: .orange) { }
}
