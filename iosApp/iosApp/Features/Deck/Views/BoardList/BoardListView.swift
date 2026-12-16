import SwiftUI
import ComposeApp

/// Board list view for iPhone - uses NavigationStack with push navigation
/// For iPad, use DeckSplitView with NavigationSplitView instead
struct BoardListView: View {
    @StateObject private var viewModel = BoardListViewModelWrapper()
    @State private var showCreateSheet = false
    @State private var searchText = ""
    @State private var showArchived = false
    @State private var selectedBoard: Board?
    @State private var showUpcomingCards = false
    @State private var boardToEdit: Board?
    @State private var boardToClone: Board?
    @State private var boardForDetails: Board?

    var body: some View {
        BoardListSidebarContent(
            viewModel: viewModel,
            searchText: $searchText,
            showArchived: $showArchived,
            selectedBoard: $selectedBoard,
            showUpcomingCards: $showUpcomingCards,
            showCreateSheet: $showCreateSheet,
            boardToEdit: $boardToEdit,
            boardToClone: $boardToClone,
            boardForDetails: $boardForDetails
        )
        .navigationDestination(isPresented: $showUpcomingCards) {
            CardOpener(paneId: nil) { UpcomingCardsView(selectedCard: $0) }
        }
        .navigationDestination(item: $selectedBoard) { board in
            // The one from the list, which is up to date: `selectedBoard` is the board as it was when it was tapped.
            CardOpener(paneId: board.id) { openCard in
                BoardWorkspaceView(board: viewModel.boards.first { $0.id == board.id } ?? board, selectedCard: openCard)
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
