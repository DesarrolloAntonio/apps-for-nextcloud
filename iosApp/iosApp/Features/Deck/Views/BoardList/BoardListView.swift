import SwiftUI
import ComposeApp

/// Board list view showing all Deck boards - iOS native version with Notes app style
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
        listContent
            .listStyle(.plain)
            .scrollContentBackground(.hidden)
            .background(backgroundGradient)
            .refreshable {
                await viewModel.refresh()
            }
            .navigationTitle("Boards")
            .navigationBarTitleDisplayMode(.large)
            .searchable(text: $searchText, prompt: "Search")
            .toolbar { toolbarContent }
            .navigationDestination(isPresented: $showUpcomingCards) {
                UpcomingCardsView()
            }
            .navigationDestination(item: $selectedBoard) { board in
                BoardWorkspaceView(board: board)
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
            .onChange(of: searchText) { _, newValue in
                viewModel.updateSearchQuery(newValue)
            }
            .errorAlert(error: $viewModel.error)
    }

    // MARK: - List Content

    @ViewBuilder
    private var listContent: some View {
        List {
            if viewModel.isLoading && viewModel.boards.isEmpty {
                loadingView
                    .frame(maxWidth: .infinity)
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
            } else if filteredBoards.isEmpty && !viewModel.isLoading {
                emptyStateView
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
            } else {
                upcomingCardsSection
                activeBoardsSection
                archivedBoardsSection
            }
        }
    }

    // MARK: - List Sections

    private var upcomingCardsSection: some View {
        Section {
            Button {
                showUpcomingCards = true
            } label: {
                upcomingCardsRow
            }
            .buttonStyle(.plain)
        }
        .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
    }

    private var activeBoardsSection: some View {
        Section {
            ForEach(activeBoards, id: \.id) { board in
                boardButton(for: board, isArchived: false)
            }
        }
        .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 4, trailing: 16))
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
    }

    @ViewBuilder
    private var archivedBoardsSection: some View {
        if !archivedBoards.isEmpty {
            Section {
                archivedSection
            }
            .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 4, trailing: 16))
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
        }
    }

    private func boardButton(for board: Board, isArchived: Bool) -> some View {
        Button {
            selectedBoard = board
        } label: {
            BoardRowView(
                board: board,
                isArchived: isArchived,
                hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
                onMenuAction: { action in
                    handleMenuAction(action, for: board)
                }
            )
        }
        .buttonStyle(.plain)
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

    // MARK: - Computed Properties

    private var filteredBoards: [Board] {
        let query = searchText.lowercased()
        guard !query.isEmpty else { return viewModel.boards }
        return viewModel.boards.filter { $0.title.lowercased().contains(query) }
    }

    private var activeBoards: [Board] {
        filteredBoards.filter { !$0.archived }
    }

    private var archivedBoards: [Board] {
        filteredBoards.filter { $0.archived }
    }

    // MARK: - Background

    private var backgroundGradient: some View {
        LinearGradient(
            colors: [
                Color(hex: "F3F6FF"),
                Color(hex: "E8EDFF").opacity(0.5),
                Color.white
            ],
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
    }

    // MARK: - Upcoming Cards Row

    private var upcomingCardsRow: some View {
        HStack(spacing: 12) {
            Image(systemName: "clock")
                .font(.title3)
                .foregroundStyle(.white)

            VStack(alignment: .leading, spacing: 2) {
                Text("Upcoming cards")
                    .font(.headline)
                    .foregroundStyle(.white)

                Text("View all upcoming cards")
                    .font(.caption)
                    .foregroundStyle(.white.opacity(0.8))
            }

            Spacer()
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(Color.nextcloudBlue)
        )
    }

    // MARK: - Archived Section

    private var archivedSection: some View {
        DisclosureGroup(
            isExpanded: $showArchived,
            content: {
                ForEach(archivedBoards, id: \.id) { board in
                    Button {
                        selectedBoard = board
                    } label: {
                        BoardRowView(
                            board: board,
                            isArchived: true,
                            hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
                            onMenuAction: { action in
                                handleMenuAction(action, for: board)
                            }
                        )
                    }
                    .buttonStyle(.plain)
                }
            },
            label: {
                HStack(spacing: 12) {
                    Image(systemName: "archivebox.fill")
                        .font(.title2)
                        .foregroundStyle(.gray)
                        .frame(width: 32)

                    Text("Archived")
                        .font(.body)

                    Spacer()

                    Text("\(archivedBoards.count)")
                        .font(.body)
                        .foregroundStyle(.secondary)
                }
                .padding(.vertical, 8)
                .padding(.horizontal, 12)
                .background(
                    RoundedRectangle(cornerRadius: 12)
                        .fill(Color(.systemBackground))
                )
            }
        )
        .tint(.primary)
    }

    // MARK: - Loading & Empty States

    private var loadingView: some View {
        VStack(spacing: 16) {
            ProgressView()
                .scaleEffect(1.2)
            Text("Loading boards...")
                .foregroundStyle(.secondary)
        }
    }

    private var emptyStateView: some View {
        ContentUnavailableView {
            Label("No Boards", systemImage: "rectangle.stack")
        } description: {
            Text("Create your first board to get started organizing your tasks.")
        } actions: {
            Button {
                showCreateSheet = true
            } label: {
                Text("Create Board")
            }
            .buttonStyle(.borderedProminent)
            .tint(Color.nextcloudBlue)
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        ToolbarItem(placement: .primaryAction) {
            HStack(spacing: 16) {
                // Sync button (if pending)
                if viewModel.pendingSyncCount > 0 {
                    Button {
                        viewModel.syncAll()
                    } label: {
                        ZStack(alignment: .topTrailing) {
                            Image(systemName: "arrow.triangle.2.circlepath.icloud")

                            Text("\(viewModel.pendingSyncCount)")
                                .font(.caption2.bold())
                                .foregroundStyle(.white)
                                .padding(4)
                                .background(Circle().fill(Color.red))
                                .offset(x: 8, y: -8)
                        }
                    }
                }

                // Create board button
                Button {
                    showCreateSheet = true
                } label: {
                    Image(systemName: "plus")
                }
            }
        }
    }

    // MARK: - Actions

    private func handleMenuAction(_ action: BoardMenuAction, for board: Board) {
        switch action {
        case .open:
            selectedBoard = board
        case .details:
            boardForDetails = board
        case .edit:
            boardToEdit = board
        case .clone:
            boardToClone = board
        case .archive:
            viewModel.archiveBoard(boardId: board.id)
        case .unarchive:
            viewModel.unarchiveBoard(boardId: board.id)
        case .delete:
            viewModel.deleteBoard(boardId: board.id)
        }
    }
}
