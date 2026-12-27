import SwiftUI
import ComposeApp

@MainActor
class BoardWorkspaceViewModelWrapper: KotlinState<BoardUiState> {
    @Published private(set) var pendingSyncCount: Int = 0
    @Published private(set) var pendingSyncItems: [PendingSyncOperation] = []
    @Published private(set) var error: String?

    private let viewModel: BoardContentViewModel
    private let boardId: Int32
    private var isFirstState = true
    /// See `readAgain`.
    private static var isReadingAgain = false

    // Session info for authenticated image loading
    // These are computed properties to always get fresh values after login
    var authHeader: String {
        KoinIOSHelperKt.koinHelper.getSessionInfo().authHeader
    }
    var serverUrl: String {
        KoinIOSHelperKt.koinHelper.getSessionInfo().baseUrl
    }

    // Computed properties from uiState
    var stacks: [Stack] { Array(uiState.stacks) }
    /// The whole board, without what the search and the filters leave out.
    var allStacks: [Stack] { Array(uiState.allStacks) }
    var isLoading: Bool { uiState.isLoading }
    var showArchivedCards: Bool { uiState.showArchivedCards }
    var showCardCoverImages: Bool { uiState.showCardCoverImages }
    var isCompactMode: Bool { uiState.isCompactMode }
    var hasActiveFilters: Bool { uiState.hasActiveFilters }
    /// Search inside the board (filters columns and cards).
    var boardSearchQuery: String { uiState.boardSearchQuery }
    var filterByTags: Set<ComposeApp.Label> { uiState.filterByTags }
    var filterByStatus: CardFilterStatusOption {
        switch uiState.filterByStatus {
        case .all: return .all
        case .active: return .active
        case .completed: return .completed
        case .archived: return .archived
        default: return .all
        }
    }

    var availableLabels: [ComposeApp.Label] {
        uiState.board.map { Array($0.labels) } ?? []
    }

    init(boardId: Int32) {
        let helper = KoinIOSHelperKt.koinHelper
        viewModel = KoinHelper.shared.getBoardContentViewModel()
        self.boardId = boardId
        super.init(helper.observeBoardContentUiState(), opening: helper.openingBoardUiState())
        follow(helper.observeBoardContentPendingSyncCount()) { [weak self] in self?.pendingSyncCount = $0.intValue }
        follow(helper.observePendingSyncItems()) { [weak self] in
            self?.pendingSyncItems = ($0 as? [PendingSyncOperation]) ?? []
        }
        follow(FlowWrapper<KotlinBoolean>(flow: viewModel.isRefreshing)) { [weak self] in
            self?.isRefreshingNow = $0.boolValue
        }
        Self.isReadingAgain = false
        viewModel.loadBoard(boardId: boardId)
    }

    override func take(_ new: BoardUiState) {
        if isFirstState {
            isFirstState = false
            // The ViewModel is one for all the boards, and the first thing it says is what it had: the last board that
            // was open, maybe with its error. It is only of use if it is this one.
            guard new.board?.id == boardId else { return }
        }
        super.take(new)

        if Self.isReadingAgain, (new.error as? UiText.Of)?.message == .boardNotDownloaded {
            Self.isReadingAgain = false
            viewModel.clearError()
            return
        }
        // Don't show network/offline errors as alerts - handled via pending sync
        let shown = new.error.flatMap { NetworkErrorUtils.isNetworkError($0) ? nil : $0.localized }
        if error != shown { error = shown }
    }

    func dismissError() {
        error = nil
        viewModel.clearError()
    }

    // MARK: - Stack Actions

    func createStack(title: String) {
        viewModel.createStack(title: title)
    }

    func deleteStack(stackId: Int32) {
        viewModel.deleteStack(stackId: stackId)
    }

    func archiveAllCardsInStack(stackId: Int32) {
        viewModel.archiveAllCardsInStack(stackId: stackId)
    }

    func renameStack(stackId: Int32, newTitle: String) {
        viewModel.renameStack(stackId: stackId, newTitle: newTitle)
    }

    func reorderStacks(_ reorderedStacks: [Stack]) {
        viewModel.reorderStacks(reorderedStacks: reorderedStacks)
    }

    // MARK: - Card Actions

    func createCard(stackId: Int32, title: String, description: String) {
        viewModel.createCard(stackId: stackId, title: title, description: description)
    }

    func deleteCard(cardId: Int32, stackId: Int32) {
        viewModel.deleteCard(cardId: cardId, stackId: stackId)
    }

    func updateCardTitle(card: Card, newTitle: String) {
        viewModel.updateCardTitle(card: card, newTitle: newTitle)
    }

    func toggleCardDone(cardId: Int32, stackId: Int32, isDone: Bool) {
        viewModel.toggleCardDone(cardId: cardId, stackId: stackId, currentlyDone: isDone)
    }

    func archiveCard(cardId: Int32, stackId: Int32) {
        viewModel.archiveCard(cardId: cardId, stackId: stackId)
    }

    func unarchiveCard(cardId: Int32, stackId: Int32) {
        viewModel.unarchiveCard(cardId: cardId, stackId: stackId)
    }

    func assignCurrentUserToCard(cardId: Int32, stackId: Int32) {
        viewModel.assignCurrentUserToCard(cardId: cardId, stackId: stackId)
    }

    func unassignCurrentUserFromCard(cardId: Int32, stackId: Int32) {
        viewModel.unassignCurrentUserFromCard(cardId: cardId, stackId: stackId)
    }

    func moveCardToBoard(card: Card, sourceStackId: Int32, targetBoardId: Int32, targetStackId: Int32) {
        viewModel.moveCardToBoard(
            card: card,
            sourceStackId: sourceStackId,
            targetBoardId: targetBoardId,
            targetStackId: targetStackId
        )
    }

    /// Reorder a card within its stack (same stack move)
    /// The reorder goes as one sequential block in the shared ViewModel.
    func reorderCardsInStack(stackId: Int32, orderedCardIds: [Int32]) {
        KoinIOSHelperKt.koinHelper.deckReorderCardsInStack(
            stackId: stackId,
            orderedCardIds: orderedCardIds.map { KotlinInt(value: $0) }
        )
    }

    /// Move a card from one stack to another or reorder within same stack (drag & drop)
    func moveCardToStack(cardId: Int32, fromStackId: Int32, toStackId: Int32, atIndex: Int32) {
        // Find the card in the source stack
        guard let sourceStack = stacks.first(where: { $0.id == fromStackId }),
              let card = sourceStack.cards.first(where: { $0.id == cardId }) else {
            return
        }

        viewModel.moveCard(
            card: card,
            fromStackId: fromStackId,
            toStackId: toStackId,
            newIndex: atIndex
        )
    }

    func copyCardToBoard(card: Card, targetBoardId: Int32, targetStackId: Int32) {
        // Note: Kotlin/Native exports this as "doCopyCardToBoard" because "copy" is a reserved prefix
        viewModel.doCopyCardToBoard(
            card: card,
            targetBoardId: targetBoardId,
            targetStackId: targetStackId
        )
    }

    func getStacksForBoard(boardId: Int32) async -> [Stack] {
        (try? await viewModel.getStacksForBoard(boardId: boardId)) ?? []
    }

    // MARK: - Display Options

    func toggleShowArchivedCards() {
        viewModel.toggleShowArchivedCards()
    }

    func toggleShowCardCoverImages() {
        viewModel.toggleShowCardCoverImages()
    }

    func toggleCompactMode() {
        viewModel.toggleCompactMode()
    }

    // MARK: - Filters

    func toggleTagFilter(_ label: ComposeApp.Label) {
        viewModel.toggleTagFilter(label: label)
    }

    func setStatusFilter(_ status: CardFilterStatusOption) {
        switch status {
        case .all:
            viewModel.setStatusFilter(status: .all)
        case .active:
            viewModel.setStatusFilter(status: .active)
        case .completed:
            viewModel.setStatusFilter(status: .completed)
        case .archived:
            viewModel.setStatusFilter(status: .archived)
        }
    }

    func clearAllFilters() {
        viewModel.clearAllFilters()
    }

    // MARK: - Image Loading

    /// Load images for cards in a stack (lazy loading)
    func loadImagesForStack(stackId: Int32) {
        viewModel.loadImagesForStack(stackId: stackId)
    }

    // MARK: - Sync

    func syncAll() {
        viewModel.syncAll()
    }

    func discardPendingOperation(_ operation: PendingSyncOperation) {
        KoinIOSHelperKt.koinHelper.discardPendingOperation(operation: operation)
    }

    // MARK: - Refresh

    /// Search inside the board (filters columns and cards).
    func updateBoardSearchQuery(_ query: String) {
        viewModel.updateBoardSearchQuery(query: query)
    }

    func clearBoardSearch() {
        viewModel.clearBoardSearch()
    }

    func refreshBoard() {
        viewModel.syncCurrentBoard()
    }

    /// Pull-to-refresh of the columns: the ViewModel's `refresh()` (forces the network and also fetches
    /// archived cards if they are shown) and waits for its real `isRefreshing`, so
    /// the indicator does not go away until the data arrives (see `AwaitLoading.swift`).
    func refresh() async {
        Self.isReadingAgain = false
        viewModel.refresh()
        await awaitLoadingFinished { [weak self] in self?.isRefreshingNow ?? false }
    }

    /// The open board has been changed from another screen, such as its labels. What is saved is read first, and then
    /// the server is asked. Nobody has asked for that, so without network its failure is not told: what is on screen is
    /// as good as it was.
    ///
    /// It is not of one instance because the ViewModel is one for all of them, and whoever changes the board from
    /// outside does not have the one on screen.
    static func readAgain(boardId: Int32) {
        isReadingAgain = true
        KoinHelper.shared.getBoardContentViewModel().loadBoard(boardId: boardId)
    }

    /// Mirror of `BoardContentViewModel.isRefreshing`. Without SKIE a `StateFlow`'s `.value` does not
    /// reach Swift, so it is observed with the same `FlowWrapper` that `KoinIOSHelper` uses.
    private var isRefreshingNow = false
}
