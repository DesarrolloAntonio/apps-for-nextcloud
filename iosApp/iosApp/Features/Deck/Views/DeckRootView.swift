import ComposeApp
import SwiftUI

/// Root view for Deck feature that automatically switches between iPhone and iPad layouts
/// - iPhone (compact width): Uses BoardListView directly (parent provides NavigationStack)
/// - iPad (regular width): Uses NavigationSplitView with sidebar and detail pane
struct DeckRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @StateObject private var state = KotlinState(KoinIOSHelperKt.koinHelper.observeBoardsListUiState())
    var onDismiss: (() -> Void)?

    var body: some View {
        AppOnServer(
            app: .deck,
            isMissing: state.uiState.isAppMissing,
            isChecking: state.uiState.isLoading || state.uiState.isRefreshing,
            onCheckAgain: { KoinHelper.shared.getBoardsListViewModel().refresh() },
            onDismiss: isPadLayout(horizontalSizeClass) ? onDismiss : nil
        ) {
            if isPadLayout(horizontalSizeClass) {
                // iPad: Use split view with sidebar
                DeckSplitView(onDismiss: onDismiss)
            } else {
                // iPhone: BoardListView directly (NavigationStack comes from HomeView)
                BoardListView()
            }
        }
    }
}

// MARK: - Previews

#Preview("iPhone") {
    DeckRootView()
}

#Preview("iPad") {
    DeckRootView()
}

#Preview("iPad Landscape", traits: .landscapeLeft) {
    DeckRootView()
}
