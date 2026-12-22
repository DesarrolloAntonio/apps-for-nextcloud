import SwiftUI
import ComposeApp

// MARK: - ViewModel Wrapper

/// Thin wrapper that observes Kotlin ViewModel state and exposes it to SwiftUI.
/// Avoids duplicating state - just forwards the DeckUiState directly.
@MainActor
class BoardListViewModelWrapper: ObservableObject {
    /// The UI state from Kotlin ViewModel - single source of truth
    @Published private(set) var uiState: DeckUiState

    /// Pending sync count (separate flow)
    @Published private(set) var pendingSyncCount: Int = 0

    /// Pending sync items for the sheet
    @Published private(set) var pendingSyncItems: [PendingSyncOperation] = []

    @Published private(set) var error: String?

    private let viewModel: BoardsListViewModel
    private var uiStateCancellable: Cancellable?
    private var syncCountCancellable: Cancellable?
    private var syncItemsCancellable: Cancellable?

    // MARK: - Computed Properties (derived from uiState)

    var boards: [Board] { Array(uiState.boards) }
    var isLoading: Bool { uiState.isLoading }

    func hasPendingSync(boardId: Int32) -> Bool {
        pendingSyncItems.contains { $0.entityId == boardId && $0.type.name.hasPrefix("BOARD_") }
    }

    init() {
        // Initialize with empty state
        self.uiState = DeckUiState(
            boards: [],
            selectedBoard: nil,
            isLoading: true,
            isRefreshing: false,
            error: nil,
            searchQuery: "",
            showArchived: false,
            searchedUsers: [],
            isSearchingUsers: false
        )
        self.viewModel = KoinHelper.shared.getBoardsListViewModel()
        observeState()
    }

    private func observeState() {
        // Observe UI State
        // Note: Need MainActor.run to ensure SwiftUI @Published updates work correctly
        let uiStateWrapper = KoinIOSHelperKt.koinHelper.observeBoardsListUiState()
        uiStateCancellable = uiStateWrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.uiState = state
                // Don't show network/offline errors as alerts - these are expected when offline
                // and pending sync will handle them silently
                let shown = state.error.flatMap { NetworkErrorUtils.isNetworkError($0) ? nil : $0.localized }
                if self?.error != shown { self?.error = shown }
            }
        }

        // Observe pending sync count
        let syncCountWrapper = KoinIOSHelperKt.koinHelper.observePendingSyncCount()
        syncCountCancellable = syncCountWrapper.watch { [weak self] count in
            Task { @MainActor in
                self?.pendingSyncCount = count.intValue
            }
        }

        // Observe pending sync items
        let syncItemsWrapper = KoinIOSHelperKt.koinHelper.observePendingSyncItems()
        syncItemsCancellable = syncItemsWrapper.watch { [weak self] items in
            Task { @MainActor in
                self?.pendingSyncItems = (items as? [PendingSyncOperation]) ?? []
            }
        }
    }

    // MARK: - Actions (delegate to Kotlin ViewModel)

    func dismissError() {
        error = nil
        viewModel.clearError()
    }

    func refresh(selectedBoardId: Int32? = nil) async {
        viewModel.refreshBoards()
        // Wait for it to really finish.
        await awaitLoadingFinished { [weak self] in self?.isLoading ?? false }
        // Also the details of the selected board (labels, sharing), unless the refresh has just found out that it is gone
        if let boardId = selectedBoardId, boards.contains(where: { $0.id == boardId }) {
            viewModel.selectBoard(boardId: boardId)
        }
    }

    func createBoard(title: String, color: String) {
        viewModel.createNewBoard(title: title, color: color)
    }

    func deleteBoard(boardId: Int32) {
        viewModel.deleteBoard(boardId: boardId)
    }

    func archiveBoard(boardId: Int32) {
        viewModel.archiveBoard(boardId: boardId)
    }

    func unarchiveBoard(boardId: Int32) {
        viewModel.unarchiveBoard(boardId: boardId)
    }

    func syncAll() {
        viewModel.syncAll()
    }

    func discardPendingOperation(_ operation: PendingSyncOperation) {
        KoinIOSHelperKt.koinHelper.discardPendingOperation(operation: operation)
    }

    func updateBoardTitle(boardId: Int32, newTitle: String) {
        viewModel.updateBoardTitle(boardId: boardId, newTitle: newTitle)
    }

    func cloneBoard(boardId: Int32, options: SwiftCloneBoardOptions) {
        viewModel.cloneBoard(boardId: Int32(boardId), options: options.toKotlin())
    }

    deinit {
        uiStateCancellable?.cancel()
        syncCountCancellable?.cancel()
        syncItemsCancellable?.cancel()
    }
}
