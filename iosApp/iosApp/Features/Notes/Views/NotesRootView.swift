import SwiftUI

/// Root view for Notes feature.
/// Routes between iPhone (NotesListView) and iPad (NotesSplitView)
/// based on horizontal size class. Mirrors DeckRootView / NewsRootView / BookmarksRootView.
struct NotesRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    var onDismiss: (() -> Void)?

    var body: some View {
        if horizontalSizeClass == .regular {
            NotesSplitView(onDismiss: onDismiss)
        } else {
            NotesListView()
        }
    }
}
