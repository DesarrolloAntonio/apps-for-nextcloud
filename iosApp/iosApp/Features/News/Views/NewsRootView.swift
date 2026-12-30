import ComposeApp
import SwiftUI

/// Root view for News feature that automatically switches between iPhone and iPad layouts
/// - iPhone (compact width): Uses NewsFeedsView directly (parent provides NavigationStack)
/// - iPad (regular width): Uses NavigationSplitView with sidebar and detail pane
struct NewsRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @StateObject private var state = KotlinState(KoinIOSHelperKt.koinHelper.observeNewsUiState())
    var onDismiss: (() -> Void)?

    var body: some View {
        AppOnServer(
            app: .news,
            isMissing: state.uiState.isAppMissing,
            isChecking: state.uiState.isLoading || state.uiState.isRefreshing,
            onCheckAgain: { KoinIOSHelperKt.koinHelper.newsRefresh() },
            onDismiss: isPadLayout(horizontalSizeClass) ? onDismiss : nil
        ) {
            if isPadLayout(horizontalSizeClass) {
                // iPad: Use split view with sidebar
                NewsSplitView(onDismiss: onDismiss)
            } else {
                // iPhone: NewsFeedsView directly (NavigationStack comes from HomeView)
                NewsFeedsView()
            }
        }
    }
}

// MARK: - Previews

#Preview("iPhone") {
    NavigationStack {
        NewsRootView()
    }
}

#Preview("iPad") {
    NewsRootView()
}
