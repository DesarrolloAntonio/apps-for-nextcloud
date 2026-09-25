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

    /// Error exposed for alert binding
    @Published var error: String?

    private let viewModel: BoardsListViewModel
    private var uiStateCancellable: Cancellable?
    private var syncCountCancellable: Cancellable?
    private var syncItemsCancellable: Cancellable?

    // MARK: - Computed Properties (derived from uiState)

    var boards: [Board] { Array(uiState.boards) }
    var isLoading: Bool { uiState.isLoading }
    var showArchived: Bool { uiState.showArchived }
    var searchQuery: String { uiState.searchQuery }

    var filteredBoards: [Board] {
        let query = uiState.searchQuery.lowercased()
        guard !query.isEmpty else { return boards }
        return boards.filter { $0.title.lowercased().contains(query) }
    }

    func hasPendingSync(boardId: Int32) -> Bool {
        // TODO: Track per-board sync status if needed
        false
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
                if let errorMessage = state.error {
                    // Don't show network/offline errors as alerts - these are expected when offline
                    // and pending sync will handle them silently
                    if !NetworkErrorUtils.isNetworkError(errorMessage) {
                        self?.error = errorMessage
                    }
                }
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

    func refresh(selectedBoardId: Int32? = nil) async {
        viewModel.refreshBoards()
        // IOS-19: esperar a que termine de verdad, no medio segundo a ciegas.
        await awaitLoadingFinished { [weak self] in self?.isLoading ?? false }
        // Also refresh the selected board's stacks if one is selected
        if let boardId = selectedBoardId {
            viewModel.selectBoard(boardId: boardId)
        }
    }

    func updateSearchQuery(_ query: String) {
        viewModel.updateSearchQuery(query: query)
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

    func toggleShowArchived() {
        viewModel.toggleShowArchived()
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
