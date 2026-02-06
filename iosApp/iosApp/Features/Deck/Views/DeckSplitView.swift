import SwiftUI
import ComposeApp

/// Deck view for iPad using NavigationSplitView for list-detail layout
/// Shows board list in sidebar and board workspace in detail pane
struct DeckSplitView: View {
    /// Optional callback to dismiss and return to Home (for iPad)
    var onDismiss: (() -> Void)?

    @EnvironmentObject private var themeManager: ThemeManager
    @StateObject private var viewModel = BoardListViewModelWrapper()
    @State private var showCreateSheet = false
    @State private var searchText = ""
    @State private var showArchived = false
    @State private var selectedBoard: Board?
    @State private var showUpcomingCards = false
    @State private var boardToEdit: Board?
    @State private var boardToClone: Board?
    @State private var boardForDetails: Board?
    @State private var showPendingSyncSheet = false
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var workspaceRefreshId = UUID()

    /// First active (non-archived) board for auto-selection
    private var firstActiveBoard: Board? {
        let query = searchText.lowercased()
        let filtered = query.isEmpty ? viewModel.boards : viewModel.boards.filter { $0.title.lowercased().contains(query) }
        return filtered.first { !$0.archived }
    }

    var body: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            // Sidebar: Board list (without selection binding to avoid ugly border)
            sidebarContent
        } detail: {
            // Detail pane: Show Upcoming Cards, Board workspace, or placeholder
            detailContent
        }
        .navigationSplitViewStyle(.balanced)
        // Auto-select first active board when boards finish loading and nothing is selected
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
        .sheet(isPresented: $showPendingSyncSheet) {
            PendingSyncSheet(
                pendingItems: viewModel.pendingSyncItems,
                onSyncAll: {
                    viewModel.syncAll()
                },
                onDiscardItem: { operation in
                    viewModel.discardPendingOperation(operation)
                }
            )
        }
    }

    // MARK: - Sidebar Content

    private var sidebarContent: some View {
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
        .listStyle(.sidebar)
        .scrollContentBackground(.hidden)
        .background(backgroundGradient)
        .refreshable {
            await viewModel.refresh(selectedBoardId: selectedBoard?.id)
            // Force recreation of BoardWorkspaceView to reload stacks
            if selectedBoard != nil {
                workspaceRefreshId = UUID()
            }
        }
        .navigationTitle("Boards")
        .navigationBarTitleDisplayMode(.large)
        .searchable(text: $searchText, prompt: "Search")
        .toolbar { toolbarContent }
        .onChange(of: searchText) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
        .errorAlert(error: $viewModel.error)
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
            .id("\(board.id)-\(workspaceRefreshId)") // Force view recreation when board changes or refresh requested
        } else {
            ContentUnavailableView(
                "Select a Board",
                systemImage: "rectangle.stack",
                description: Text("Choose a board from the sidebar to view its cards")
            )
        }
    }

    // MARK: - List Sections

    private var upcomingCardsSection: some View {
        Section {
            Button {
                selectedBoard = nil
                showUpcomingCards = true
            } label: {
                upcomingCardsRow(isSelected: showUpcomingCards)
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
                boardRow(for: board, isArchived: false)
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
                archivedDisclosure
            }
            .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 4, trailing: 16))
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
        }
    }

    // MARK: - Board Row

    private func boardRow(for board: Board, isArchived: Bool) -> some View {
        Button {
            showUpcomingCards = false
            selectedBoard = board
        } label: {
            BoardRowView(
                board: board,
                isArchived: isArchived,
                hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
                isSelected: selectedBoard?.id == board.id && !showUpcomingCards,
                onMenuAction: { action in
                    handleMenuAction(action, for: board)
                }
            )
        }
        .buttonStyle(.plain)
    }

    // MARK: - Upcoming Cards Row

    private func upcomingCardsRow(isSelected: Bool) -> some View {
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
                .fill(themeManager.accentColor)
                .overlay(
                    RoundedRectangle(cornerRadius: 16)
                        .stroke(isSelected ? Color.white : Color.clear, lineWidth: 3)
                )
        )
    }

    // MARK: - Archived Disclosure

    private var archivedDisclosure: some View {
        DisclosureGroup(
            isExpanded: $showArchived,
            content: {
                ForEach(archivedBoards, id: \.id) { board in
                    boardRow(for: board, isArchived: true)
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
            colors: themeManager.gradientColors,
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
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
            .tint(themeManager.accentColor)
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        // Back arrow on the left
        if let onDismiss = onDismiss {
            ToolbarItem(placement: .topBarLeading) {
                Button {
                    onDismiss()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 17, weight: .semibold))
                }
            }
        }

        // Toolbar buttons on the right
        ToolbarItemGroup(placement: .topBarTrailing) {
            // Sync button (if pending)
            if viewModel.pendingSyncCount > 0 {
                Button {
                    showPendingSyncSheet = true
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
                .accessibilityIdentifier("pending_sync_button")
            }

            // Create board button
            Button {
                showCreateSheet = true
            } label: {
                Image(systemName: "plus")
            }
        }
    }

    // MARK: - Actions

    private func handleMenuAction(_ action: BoardMenuAction, for board: Board) {
        switch action {
        case .open:
            showUpcomingCards = false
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
        .previewDevice("iPad Pro (12.9-inch) (6th generation)")
}

#Preview("iPad Landscape") {
    DeckSplitView()
        .previewDevice("iPad Pro (12.9-inch) (6th generation)")
        .previewInterfaceOrientation(.landscapeLeft)
}
