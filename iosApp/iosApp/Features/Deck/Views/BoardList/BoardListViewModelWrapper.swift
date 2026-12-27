import SwiftUI
import ComposeApp

// MARK: - ViewModel Wrapper

/// The state of the shared `BoardsListViewModel`, and what can be done with it.
@MainActor
class BoardListViewModelWrapper: KotlinState<DeckUiState> {
    @Published private(set) var pendingSyncCount: Int = 0
    @Published private(set) var pendingSyncItems: [PendingSyncOperation] = []
    private var pendingBoardIds: Set<KotlinInt> = []
    @Published private var failure = FailureNotice()

    private let viewModel: BoardsListViewModel
    /// The last thing asked for was a new board, and not a load. When the server refuses it with a text of its own,
    /// the text does not say which of the two it is about.
    private var hasAskedForBoard = false
    private var hasSearched = false

    /// All of them, whatever the search says.
    var boards: [Board] { Array(uiState.boards) }
    /// The ones that the search lets through. The archived ones are apart.
    var activeBoards: [Board] { Array(uiState.activeBoards) }
    var archivedBoards: [Board] { Array(uiState.archivedBoards) }
    /// The search that those two answer to. The text of the field is a moment ahead of it.
    var searchQuery: String { uiState.searchQuery }
    var isLoading: Bool { uiState.isLoading }
    var error: String? { failure.alert }

    /// Why there are no boards to show, when it is because they could not be loaded. Without network too, which is not
    /// told anywhere else.
    var loadFailure: UiText? {
        guard let error = uiState.error else { return nil }
        guard let own = error as? UiText.Of else { return hasAskedForBoard ? nil : error }
        let whatFailed = own.message == .withReason ? (own.args.first as? UiText.Of)?.message : own.message
        return whatFailed == .boardsNotSynced || whatFailed == .boardsNotRefreshed ? error : nil
    }

    var phase: ListPhase {
        listPhase(hasContent: !uiState.boards.isEmpty, isLoading: isLoading, hasFailed: loadFailure != nil)
    }

    func hasPendingSync(boardId: Int32) -> Bool {
        pendingBoardIds.contains(KotlinInt(int: boardId))
    }

    init() {
        let helper = KoinIOSHelperKt.koinHelper
        viewModel = KoinHelper.shared.getBoardsListViewModel()
        super.init(helper.observeBoardsListUiState())
        follow(helper.observePendingSyncCount()) { [weak self] in self?.pendingSyncCount = $0.intValue }
        follow(helper.observePendingSyncItems()) { [weak self] in
            let items = ($0 as? [PendingSyncOperation]) ?? []
            self?.pendingBoardIds = BoardListKt.boardIds(items)
            self?.pendingSyncItems = items
        }
    }

    deinit {
        // The ViewModel outlives the screen, which opens with an empty field.
        guard hasSearched else { return }
        let shared = viewModel
        Task { @MainActor in shared.updateSearchQuery(query: "") }
    }

    override func take(_ new: DeckUiState) {
        super.take(new)
        // Without network the changes are queued, so that is nothing to interrupt the user for.
        let error = new.error.flatMap { NetworkErrorUtils.isNetworkError($0) ? nil : $0 }
        failure.take(error, isLoad: loadFailure != nil, phase: phase)
    }

    // MARK: - Actions (delegate to Kotlin ViewModel)

    func dismissError() {
        failure = FailureNotice()
        viewModel.clearError()
    }

    func refresh(selectedBoardId: Int32? = nil) async {
        hasAskedForBoard = false
        // The ViewModel clears the failure before it starts loading, and in between there would be "no boards".
        expectLoad()
        viewModel.refreshBoards()
        // Wait for it to really finish.
        await awaitLoadingFinished { [weak self] in self?.isLoading ?? false }
        // Also the details of the selected board (labels, sharing), unless the refresh has just found out that it is gone
        if let boardId = selectedBoardId, boards.contains(where: { $0.id == boardId }) {
            viewModel.selectBoard(boardId: boardId)
        }
    }

    /// Looks for a board by its title. The field keeps its own text and never takes the one of the ViewModel, which
    /// comes back late: it would eat letters.
    func search(_ text: String) {
        hasSearched = true
        viewModel.updateSearchQuery(query: text)
    }

    func createBoard(title: String, color: String) {
        hasAskedForBoard = true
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
}
