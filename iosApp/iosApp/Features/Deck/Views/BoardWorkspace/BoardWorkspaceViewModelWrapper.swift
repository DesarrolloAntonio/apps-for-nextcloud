import SwiftUI
import ComposeApp

@MainActor
class BoardWorkspaceViewModelWrapper: ObservableObject {
    @Published private(set) var uiState: BoardUiState
    @Published private(set) var pendingSyncCount: Int = 0
    @Published private(set) var pendingSyncItems: [PendingSyncOperation] = []
    @Published var error: String?

    private let viewModel: BoardContentViewModel
    private let boardId: Int32
    private var uiStateCancellable: Cancellable?
    private var syncCountCancellable: Cancellable?
    private var syncItemsCancellable: Cancellable?
    private var refreshingCancellable: Cancellable?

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
    var board: Board? { uiState.board }
    var isLoading: Bool { uiState.isLoading }
    var showArchivedCards: Bool { uiState.showArchivedCards }
    var showCardCoverImages: Bool { uiState.showCardCoverImages }
    var isCompactMode: Bool { uiState.isCompactMode }
    var hasActiveFilters: Bool { uiState.hasActiveFilters }
    /// Buscador dentro del tablero (filtra columnas y tarjetas).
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
        board?.labels.compactMap { $0 } ?? []
    }

    var availableUsers: [Owner] {
        board?.users.compactMap { $0 } ?? []
    }

    init(boardId: Int32) {
        self.boardId = boardId
        self.uiState = BoardUiState(
            board: nil,
            stacks: [],
            allStacks: [],
            isLoading: true,
            error: nil,
            showArchivedCards: false,
            showCardCoverImages: true,
            isCompactMode: false,
            filterByTags: Set(),
            filterByUsers: Set(),
            filterByStatus: .all,
            filterByDueDate: .all,
            // Los valores por defecto de Kotlin no llegan a Obj-C: cada campo nuevo de
            // `BoardUiState` hay que añadirlo aquí a mano o iOS deja de compilar. Y en el MISMO
            // ORDEN que el `data class`: Swift no acepta reordenar los argumentos.
            hasActiveFilters: false,
            boardSearchQuery: "",
            activeFiltersCount: 0,
            initialLoadComplete: false,
            stacksReady: false
        )
        self.viewModel = KoinHelper.shared.getBoardContentViewModel()

        observeState()
        viewModel.loadBoard(boardId: boardId)
    }

    private func observeState() {
        let uiStateWrapper = KoinIOSHelperKt.koinHelper.observeBoardContentUiState()
        uiStateCancellable = uiStateWrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.uiState = state
                if let errorMessage = state.error {
                    // Don't show network/offline errors as alerts - handled via pending sync
                    if !NetworkErrorUtils.isNetworkError(errorMessage) {
                        self?.error = errorMessage
                    }
                }
            }
        }

        let syncCountWrapper = KoinIOSHelperKt.koinHelper.observeBoardContentPendingSyncCount()
        syncCountCancellable = syncCountWrapper.watch { [weak self] count in
            Task { @MainActor in
                self?.pendingSyncCount = count.intValue
            }
        }

        refreshingCancellable = FlowWrapper<KotlinBoolean>(flow: viewModel.isRefreshing).watch { [weak self] value in
            Task { @MainActor in
                self?.isRefreshingNow = value.boolValue
            }
        }

        let syncItemsWrapper = KoinIOSHelperKt.koinHelper.observePendingSyncItems()
        syncItemsCancellable = syncItemsWrapper.watch { [weak self] items in
            Task { @MainActor in
                self?.pendingSyncItems = (items as? [PendingSyncOperation]) ?? []
            }
        }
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

    func moveCardToBoard(card: Card, sourceBoardId: Int32, sourceStackId: Int32, targetBoardId: Int32, targetStackId: Int32) {
        viewModel.moveCardToBoard(
            card: card,
            sourceBoardId: sourceBoardId,
            sourceStackId: sourceStackId,
            targetBoardId: targetBoardId,
            targetStackId: targetStackId
        )
    }

    /// Reorder a card within its stack (same stack move)
    /// IOS-7: el reorden va en bloque y secuencial en el ViewModel compartido.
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
        return await withCheckedContinuation { continuation in
            Task {
                do {
                    let stacks = try await viewModel.getStacksForBoard(boardId: boardId)
                    continuation.resume(returning: Array(stacks))
                } catch {
                    continuation.resume(returning: [])
                }
            }
        }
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

    /// IOS-22: refrescar el tablero era un no-op durante cinco minutos.
    ///
    /// Llamaba a `loadBoard(boardId:)`, que tiene dos frenos: se salta la llamada si ya está
    /// cargando **ese mismo** tablero, y por debajo respeta un TTL de 300 s. O sea que tirar para
    /// refrescar en el tablero que ya tienes abierto —que es el único sitio desde donde se puede
    /// hacer— no pedía nada al servidor: veías los mismos datos y ninguna señal de por qué.
    /// `syncCurrentBoard()` es la ruta que sí fuerza la recarga, y ya existía en el ViewModel.
    /// Buscador dentro del tablero. Cerrar la lupa limpia el texto (ver `BoardWorkspaceView`).
    func updateBoardSearchQuery(_ query: String) {
        viewModel.updateBoardSearchQuery(query: query)
    }

    func clearBoardSearch() {
        viewModel.clearBoardSearch()
    }

    func refreshBoard() {
        viewModel.syncCurrentBoard()
    }

    /// Pull-to-refresh de las columnas: `refresh()` del ViewModel (fuerza la red, trae también las
    /// archivadas si se ven y el título del tablero) y espera a su `isRefreshing` real, así el
    /// indicador no se va hasta que llegan los datos (ver `AwaitLoading.swift`).
    func refresh() async {
        viewModel.refresh()
        await awaitLoadingFinished { [weak self] in self?.isRefreshingNow ?? false }
    }

    /// Espejo de `BoardContentViewModel.isRefreshing`. Sin SKIE el `.value` de un `StateFlow` no
    /// llega a Swift, así que se observa con el mismo `FlowWrapper` que usa `KoinIOSHelper`.
    private var isRefreshingNow = false

    deinit {
        uiStateCancellable?.cancel()
        syncCountCancellable?.cancel()
        syncItemsCancellable?.cancel()
        refreshingCancellable?.cancel()
    }
}
