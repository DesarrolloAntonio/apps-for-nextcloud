import ComposeApp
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

    /// Color for the action button. `nil` = the theme accent.
    var accentColor: Color? = nil

    @Environment(\.appAccent) private var accent

    /// Action to perform when button is tapped
    var onAction: (() -> Void)?

    var body: some View {
        ContentUnavailableView {
            SwiftUI.Label(title, systemImage: icon)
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
                .tint(accentColor ?? accent)
            }
        }
    }
}

// MARK: - Predefined Empty States

extension AppEmptyStateView {
    /// In the place of a list that could not be loaded, when there is nothing saved to show. Not an empty state: the
    /// user may have a lot on the server, so nothing is offered but trying again.
    static func loadFailed(_ reason: UiText?, onRetry: @escaping () -> Void) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "wifi.slash",
            title: AppStrings.couldNotLoad,
            description: reason?.localized ?? "",
            actionTitle: AppStrings.retry,
            onAction: onRetry
        )
    }

    /// Empty state for boards list
    static func noBoards(accentColor: Color? = nil, onCreate: @escaping () -> Void) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "rectangle.stack",
            title: AppStrings.noBoards,
            description: AppStrings.createFirstBoard,
            actionTitle: AppStrings.createBoard,
            accentColor: accentColor,
            onAction: onCreate
        )
    }

    /// Empty state for a board whose search finds nothing, the twin of `NoSearchResultsContent` on
    /// Android. The board itself is not empty, so there is no "Add List" button here.
    static func noSearchResults(query: String) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "magnifyingglass",
            title: String(localized: "No matches"),
            description: String(localized: "Nothing on this board matches \"\(query)\"")
        )
    }

    /// Empty state for a board without lists. `onCreate` is `nil` without permission to add one, and then the text
    /// does not ask for it either.
    static func noStacks(accentColor: Color, onCreate: (() -> Void)?) -> AppEmptyStateView {
        AppEmptyStateView(
            icon: "rectangle.split.3x3",
            title: AppStrings.noStacks,
            description: onCreate != nil ? AppStrings.createFirstStack : AppStrings.noPermissionToAddStack,
            actionTitle: onCreate != nil ? AppStrings.addStack : nil,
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
