import SwiftUI
import ComposeApp

struct MoveCopyCardSheet: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var boardsListViewModel = BoardListViewModelWrapper()

    let card: Card
    let currentBoardId: Int32
    let currentStackId: Int32
    let viewModel: BoardWorkspaceViewModelWrapper
    let onDismiss: () -> Void

    @State private var selectedBoard: Board?
    @State private var availableStacks: [Stack] = []
    @State private var selectedStack: Stack?
    @State private var isLoadingStacks = false
    /// IOS-41: la carga de listas en vuelo, para poder cancelarla al cambiar de tablero.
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
                        ForEach(boardsListViewModel.boards, id: \.id) { board in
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

    /// IOS-41: cargar las listas de un tablero es asíncrono, y aquí se puede reentrar.
    ///
    /// Tocabas el tablero A, cambiabas de idea y tocabas el B: dos `Task` en vuelo. Si la respuesta
    /// de A llegaba la última, sobrescribía `availableStacks` con **las listas de A** mientras la
    /// pantalla decía B. Elegías una, dabas a "Move", y la tarjeta se iba a un tablero distinto del
    /// que estabas viendo. Además `availableStacks` no se vaciaba al cambiar, así que durante la
    /// carga seguían ofreciéndose las listas del tablero anterior.
    ///
    /// Patrón "Job + guarda de vigencia" (S5): se cancela la carga anterior, se limpia lo que ya no
    /// vale, y el resultado sólo se escribe si sigue siendo el del tablero seleccionado.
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

    /// Última comprobación antes de tocar nada: que la lista elegida sea de verdad de ese tablero.
    /// La guarda de arriba ya debería bastar, pero esto es una operación que mueve datos del
    /// usuario a otro sitio y no cuesta nada asegurarlo.
    private func resolvedTarget() -> (board: Board, stack: Stack)? {
        guard let board = selectedBoard, let stack = selectedStack else { return nil }
        guard stack.boardId == board.id else { return nil }
        return (board, stack)
    }

    private func moveCard() {
        guard let target = resolvedTarget() else { return }
        viewModel.moveCardToBoard(
            card: card,
            sourceBoardId: currentBoardId,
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
