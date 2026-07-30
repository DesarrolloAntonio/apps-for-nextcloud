import SwiftUI

/// Root view for Deck feature that automatically switches between iPhone and iPad layouts
/// - iPhone (compact width): Uses BoardListView directly (parent provides NavigationStack)
/// - iPad (regular width): Uses NavigationSplitView with sidebar and detail pane
struct DeckRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    var onDismiss: (() -> Void)?

    var body: some View {
        if isPadLayout(horizontalSizeClass) {
            // iPad: Use split view with sidebar
            DeckSplitView(onDismiss: onDismiss)
        } else {
            // iPhone: BoardListView directly (NavigationStack comes from HomeView)
            BoardListView()
        }
    }
}

// MARK: - Previews

#Preview("iPhone") {
    DeckRootView()
        .previewDevice("iPhone 15")
}

#Preview("iPad") {
    DeckRootView()
        .previewDevice("iPad Pro (12.9-inch) (6th generation)")
}

#Preview("iPad Landscape") {
    DeckRootView()
        .previewDevice("iPad Pro (12.9-inch) (6th generation)")
        .previewInterfaceOrientation(.landscapeLeft)
}
