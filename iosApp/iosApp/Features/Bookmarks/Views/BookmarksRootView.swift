import SwiftUI
import ComposeApp

/// Root view for the Bookmarks feature.
/// Routes between iPhone (BookmarksListView) and iPad (BookmarksSplitView)
/// based on horizontal size class. Follows DeckRootView / NewsRootView pattern.
struct BookmarksRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    var onDismiss: (() -> Void)?

    var body: some View {
        if horizontalSizeClass == .regular {
            BookmarksSplitView(onDismiss: onDismiss)
        } else {
            BookmarksListView()
        }
    }
}
