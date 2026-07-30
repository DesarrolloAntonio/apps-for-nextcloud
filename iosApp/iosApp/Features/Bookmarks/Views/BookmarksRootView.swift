import SwiftUI
import ComposeApp

/// Root view for the Bookmarks feature that switches between iPhone and iPad layouts.
/// Mirrors DeckRootView / NewsRootView / NotesRootView:
/// - iPhone (compact width): `BookmarksListView` — a plain view pushed into HomeView's
///   NavigationStack (slides in from the right like the other apps).
/// - iPad (regular width): `BookmarksSplitView` — a NavigationSplitView with sidebar + detail.
struct BookmarksRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    var onDismiss: (() -> Void)?

    var body: some View {
        if isPadLayout(horizontalSizeClass) {
            // iPad: split view with sidebar
            BookmarksSplitView(onDismiss: onDismiss)
        } else {
            // iPhone: pushable list (NavigationStack comes from HomeView)
            BookmarksListView()
        }
    }
}
