import SwiftUI
import ComposeApp

/// Deck view for iPad: NavigationSplitView with the SHARED board list in the
/// sidebar (BoardListSidebarContent — the same component iPhone uses) and the
/// board workspace in the detail pane. The ~200 lines of board-list code that
/// used to be duplicated here now come from the shared component.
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
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var workspaceRefreshId = UUID()

    var body: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            // Sidebar: shared board list. List(selection:) so it stays in sync
            // with the detail pane; BoardRowView draws the custom (colored)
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
                onRefreshSelectedBoard: {
                    if selectedBoard != nil {
                        workspaceRefreshId = UUID()
                    }
                }
            )
        } detail: {
            detailContent
        }
        .navigationSplitViewStyle(.balanced)
        // Un solo fondo para la barra lateral y el tablero, teñido con el color del tablero
        // abierto: con uno por panel se veía un corte seco en el separador.
        .mistSharedCanvas(tint: showUpcomingCards ? nil : selectedBoard.map { Color(hex: $0.color) })
        // Auto-select the first board so the detail pane isn't empty on iPad.
        .onChange(of: viewModel.isLoading) { _, isLoading in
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
        .sheet(item: $boardForDetails) { board in
            BoardDetailsSheet(board: board)
        }
    }

    // MARK: - Detail Content

    @ViewBuilder
    private var detailContent: some View {
        if showUpcomingCards {
            NavigationStack {
                UpcomingCardsView()
            }
        } else if let board = selectedBoard {
            NavigationStack {
                BoardWorkspaceView(board: board)
            }
            .id("\(board.id)-\(workspaceRefreshId)") // Force recreation when board changes or refresh requested
        } else {
            // Mismo fondo que el resto: sin él, el panel se quedaba en el blanco del sistema.
            Group {
                if viewModel.isLoading {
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
