import SwiftUI
import ComposeApp

struct MoveCopyCardSheet: View {
    @StateObject private var boardsListViewModel = BoardListViewModelWrapper()

    let card: Card
    let currentBoardId: Int32
    let currentStackId: Int32
    @ObservedObject var viewModel: BoardWorkspaceViewModelWrapper
    let onDismiss: () -> Void

    @State private var selectedBoard: Board?
    @State private var availableStacks: [Stack] = []
    @State private var selectedStack: Stack?
    @State private var isLoadingStacks = false
    /// The in-flight stack load, so it can be cancelled when the board changes.
    @State private var stacksTask: Task<Void, Never>?

    var body: some View {
        NavigationStack {
            Form {
                // Board selection
                Section("Select a board") {
                    if boardsListViewModel.isLoading {
                        HStack {
                            Spacer()
                            ProgressView()
                            Spacer()
                        }
                    } else {
                        // An archived board is put away: it is not a place to send cards to. Same as Android.
                        ForEach(boardsListViewModel.boards.filter { !$0.archived }, id: \.id) { board in
                            Button {
                                selectBoard(board)
                            } label: {
                                HStack {
                                    Circle()
                                        .fill(Color(hex: board.color))
                                        .frame(width: 12, height: 12)
                                    Text(board.title)
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    if selectedBoard?.id == board.id {
                                        Image(systemName: "checkmark")
                                            .foregroundStyle(.tint)
                                    }
                                }
                            }
                        }
                    }
                }

                // Stack selection
                Section("Select a list") {
                    if selectedBoard == nil {
                        Text("Select a board first")
                            .foregroundStyle(.secondary)
                    } else if isLoadingStacks {
                        HStack {
                            Spacer()
                            ProgressView()
                            Spacer()
                        }
                    } else if availableStacks.isEmpty {
                        Text("No lists available")
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(availableStacks, id: \.id) { stack in
                            Button {
                                selectedStack = stack
                            } label: {
                                HStack {
                                    VStack(alignment: .leading) {
                                        Text(stack.title)
                                            .foregroundStyle(.primary)
                                        if !stack.cards.isEmpty {
                                            Text(countOf(stack.cards.count, "card"))
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }
                                    }
                                    Spacer()
                                    if selectedStack?.id == stack.id {
                                        Image(systemName: "checkmark")
                                            .foregroundStyle(.tint)
                                    }
                                }
                            }
                            .accessibilityIdentifier("move_copy_stack_\(stack.title)")
                        }
                    }
                }

                // Action buttons
                Section {
                    HStack(spacing: 12) {
                        Button {
                            moveCard()
                        } label: {
                            Text("Move")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.bordered)
                        .disabled(selectedBoard == nil || selectedStack == nil)

                        Button {
                            copyCard()
                        } label: {
                            Text("Copy")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.bordered)
                        .disabled(selectedBoard == nil || selectedStack == nil)
                    }
                    .listRowBackground(Color.clear)
                }
            }
            .navigationTitle("Move/copy card")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        onDismiss()
                    }
                }
            }
        }
        .presentationDetents([.large])
        .errorAlert(viewModel.error) { viewModel.dismissError() }
        .onAppear {
            // Pre-select current board once boards are loaded
            if let currentBoard = boardsListViewModel.boards.first(where: { $0.id == currentBoardId }) {
                selectBoard(currentBoard)
            }
        }
        .onChange(of: boardsListViewModel.boards) { _, newBoards in
            // Pre-select current board when boards finish loading
            if selectedBoard == nil, let currentBoard = newBoards.first(where: { $0.id == currentBoardId }) {
                selectBoard(currentBoard)
            }
        }
    }

    /// Loading a board's stacks is asynchronous and can be re-entered here, by tapping another board while
    /// the first one is still loading.
    ///
    /// The previous load is cancelled, the stacks on screen are cleared, and the result is only written if
    /// it still belongs to the selected board. Otherwise a late response would offer the stacks of one
    /// board under the name of another, and the card would go to the wrong board.
    private func selectBoard(_ board: Board) {
        stacksTask?.cancel()
        selectedBoard = board
        selectedStack = nil
        availableStacks = []
        isLoadingStacks = true

        stacksTask = Task {
            let stacks = await viewModel.getStacksForBoard(boardId: board.id)
            guard !Task.isCancelled, selectedBoard?.id == board.id else { return }
            availableStacks = stacks
            isLoadingStacks = false
        }
    }

    /// Last check before touching anything: the chosen stack must really belong to that board.
    /// The guard above should already be enough, but this operation moves user data somewhere
    /// else and making sure costs nothing.
    private func resolvedTarget() -> (board: Board, stack: Stack)? {
        guard let board = selectedBoard, let stack = selectedStack else { return nil }
        guard stack.boardId == board.id else { return nil }
        return (board, stack)
    }

    private func moveCard() {
        guard let target = resolvedTarget() else { return }
        viewModel.moveCardToBoard(
            card: card,
            sourceStackId: currentStackId,
            targetBoardId: target.board.id,
            targetStackId: target.stack.id
        )
        onDismiss()
    }

    private func copyCard() {
        guard let target = resolvedTarget() else { return }
        viewModel.copyCardToBoard(
            card: card,
            targetBoardId: target.board.id,
            targetStackId: target.stack.id
        )
        onDismiss()
    }
}
