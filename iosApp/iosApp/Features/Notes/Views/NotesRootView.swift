import ComposeApp
import SwiftUI

/// Root view for Notes feature.
/// Routes between iPhone (NotesPhoneRootView) and iPad (NotesSplitView) based on
/// horizontal size class. Mirrors DeckRootView / NewsRootView / BookmarksRootView.
struct NotesRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @StateObject private var state = KotlinState(KoinIOSHelperKt.koinHelper.observeNotesUiState())
    var onDismiss: (() -> Void)?

    var body: some View {
        AppOnServer(
            app: .notes,
            isMissing: state.uiState.isAppMissing,
            isChecking: state.uiState.isLoading || state.uiState.isRefreshing,
            onCheckAgain: { KoinHelper.shared.getNotesViewModel().refresh() },
            onDismiss: isPadLayout(horizontalSizeClass) ? onDismiss : nil
        ) {
            if isPadLayout(horizontalSizeClass) {
                NotesSplitView(onDismiss: onDismiss)
            } else {
                NotesPhoneRootView()
            }
        }
    }
}

/// iPhone container that owns the shared Notes VM and switches between the Compact
/// (chips) and Sidebar (categories) styles based on the persisted `listStyle` setting.
/// One VM instance is shared by whichever style is active and by its drill-in list.
private struct NotesPhoneRootView: View {
    @StateObject private var viewModel = NotesViewModelWrapper()

    var body: some View {
        Group {
            if viewModel.listStyle == .sidebar {
                NotesSidebarListView(
                    viewModel: viewModel,
                    onToggleStyle: { viewModel.toggleListStyle() }
                )
            } else {
                NotesListView(
                    viewModel: viewModel,
                    showChips: true,
                    onToggleStyle: { viewModel.toggleListStyle() }
                )
            }
        }
        // See `AppSnackbar`.
        .appSnackbar(message: viewModel.snackbarMessage) { viewModel.clearSnackbar() }
        // Once for the whole section: the list is pushed on top of the categories, and both would show it.
        .errorAlert(viewModel.error) { viewModel.dismissError() }
    }
}
