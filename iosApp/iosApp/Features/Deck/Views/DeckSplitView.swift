import SwiftUI
import ComposeApp

/// Deck view for iPad: NavigationSplitView with the shared board list in the
/// sidebar (BoardListSidebarContent — the same component iPhone uses) and the
/// board workspace in the detail pane.
struct DeckSplitView: View {
    /// Optional callback to dismiss and return to Home
    var onDismiss: (() -> Void)?

    @StateObject private var viewModel = BoardListViewModelWrapper()
    @State private var showCreateSheet = false
    @State private var searchText = ""
    @State private var showArchived = false
    @State private var selectedBoard: Board?
    @State private var showUpcomingCards = false
    @State private var boardToEdit: Board?
    @State private var boardToClone: Board?
    @State private var boardForDetails: Board?
    /// The board of the last details sheet, which is no longer in `boardForDetails` once it has closed.
    @State private var detailsBoardId: Int32?
    @State private var columnVisibility: NavigationSplitViewVisibility = .all

    /// The open board as it is now. `selectedBoard` is the board as it was when it was tapped, and since then it may
    /// have been renamed or deleted, here or on another device.
    private var openBoard: Board? {
        guard let selectedBoard else { return nil }
        // No boards while they load means "not known yet", not "it is gone".
        if viewModel.boards.isEmpty && viewModel.isLoading { return selectedBoard }
        return viewModel.boards.first { $0.id == selectedBoard.id }
    }

    var body: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            // Sidebar: shared board list; BoardRowView draws the custom (colored)
            // selection highlight.
            BoardListSidebarContent(
                viewModel: viewModel,
                searchText: $searchText,
                showArchived: $showArchived,
                selectedBoard: $selectedBoard,
                showUpcomingCards: $showUpcomingCards,
                showCreateSheet: $showCreateSheet,
                boardToEdit: $boardToEdit,
                boardToClone: $boardToClone,
                boardForDetails: $boardForDetails,
                onDismiss: onDismiss,
                // In place: mounting the pane again would close the open card, with whatever is half written in it.
                onRefreshSelectedBoard: {
                    if openBoard != nil { KoinHelper.shared.getBoardContentViewModel().refresh() }
                }
            )
        } detail: {
            detailContent
        }
        .navigationSplitViewStyle(.balanced)
        // A single background for the sidebar and the board, tinted with the colour of the open
        // board: with one per pane there is a hard cut at the divider.
        .mistSharedCanvas(tint: showUpcomingCards ? nil : openBoard.map { Color(hex: $0.color) })
        // The open board is gone: without this, each refresh would keep asking the server for it.
        .onChange(of: viewModel.boards) { _, _ in
            if openBoard == nil { selectedBoard = nil }
        }
        // Auto-select the first board so the detail pane isn't empty on iPad.
        // `initial`: the boards may already be loaded from the last time Deck was open.
        .onChange(of: viewModel.isLoading, initial: true) { _, isLoading in
            if !isLoading && selectedBoard == nil && !showUpcomingCards {
                if let firstActive = viewModel.boards.first(where: { !$0.archived }) {
                    selectedBoard = firstActive
                }
            }
        }
        .sheet(isPresented: $showCreateSheet) {
            createBoardSheetContent
        }
        .sheet(item: $boardToEdit) { board in
            editBoardSheetContent(for: board)
        }
        .sheet(item: $boardToClone) { board in
            cloneBoardSheetContent(for: board)
        }
        // The open board reads its labels and its people when it is loaded. What is changed in the sheet would not be
        // there to choose until it is opened again.
        .sheet(item: $boardForDetails, onDismiss: {
            // Not under "Upcoming cards": a card open there works on its own board, and this would change it for another.
            if !showUpcomingCards, let board = openBoard, board.id == detailsBoardId {
                BoardWorkspaceViewModelWrapper.readAgain(boardId: board.id)
            }
        }) { board in
            BoardDetailsSheet(board: board)
                .onAppear { detailsBoardId = board.id }
        }
    }

    // MARK: - Detail Content

    /// A single `NavigationStack` for everything the pane shows, with the open card on top: see `CardOpener`.
    private var detailContent: some View {
        NavigationStack {
            CardOpener(paneId: showUpcomingCards ? nil : openBoard?.id) { openCard in
                pane(openCard: openCard)
            }
        }
    }

    @ViewBuilder
    private func pane(openCard: Binding<Card?>) -> some View {
        if showUpcomingCards {
            UpcomingCardsView(selectedCard: openCard)
        } else if let board = openBoard {
            BoardWorkspaceView(board: board, selectedCard: openCard)
                .id(board.id) // Force recreation when board changes
        } else {
            // Same background as the rest: without it, the panel stays system white.
            Group {
                if viewModel.isLoading || viewModel.phase == .loading {
                    AppLoadingView(message: AppStrings.loadingBoards)
                } else {
                    ContentUnavailableView(
                        "Select a Board",
                        systemImage: "rectangle.stack",
                        description: Text("Choose a board from the sidebar to view its cards")
                    )
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background { MistBackground(spansSplitView: true) }
        }
    }

    // MARK: - Sheet Contents

    private var createBoardSheetContent: some View {
        CreateBoardSheet(onCreate: { title, color in
            viewModel.createBoard(title: title, color: color)
        })
    }

    private func editBoardSheetContent(for board: Board) -> some View {
        EditBoardSheet(board: board) { newTitle in
            viewModel.updateBoardTitle(boardId: board.id, newTitle: newTitle)
        }
    }

    private func cloneBoardSheetContent(for board: Board) -> some View {
        CloneBoardSheet(board: board) { options in
            viewModel.cloneBoard(boardId: board.id, options: options)
        }
    }
}

// MARK: - Previews

#Preview("iPad") {
    DeckSplitView()
}
