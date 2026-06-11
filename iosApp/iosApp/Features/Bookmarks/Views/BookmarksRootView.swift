import SwiftUI
import ComposeApp

/// Root view for the Bookmarks feature.
/// Uses a single adaptive BookmarksSplitView for both iPhone and iPad — the
/// NavigationSplitView collapses to a stack on iPhone (gives folder navigation).
struct BookmarksRootView: View {
    var onDismiss: (() -> Void)?

    var body: some View {
        // Single adaptive view for both iPhone and iPad: the NavigationSplitView
        // collapses to a stack on iPhone (sidebar → push), which also gives iPhone
        // the hierarchical folder navigation it lacked with the old chip layout.
        BookmarksSplitView(onDismiss: onDismiss)
    }
}
