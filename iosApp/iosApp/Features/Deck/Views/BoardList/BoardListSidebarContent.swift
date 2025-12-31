import SwiftUI
import ComposeApp

/// Reusable board list content for both iPhone (NavigationStack) and iPad (NavigationSplitView sidebar)
struct BoardListSidebarContent: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @ObservedObject var viewModel: BoardListViewModelWrapper
    @Binding var searchText: String
    @Binding var showArchived: Bool
    @Binding var selectedBoard: Board?
    @Binding var showUpcomingCards: Bool
    @Binding var showCreateSheet: Bool
    @Binding var boardToEdit: Board?
    @Binding var boardToClone: Board?
    @Binding var boardForDetails: Board?
    /// Optional callback to dismiss and return to Home (for iPad)
    var onDismiss: (() -> Void)?

    var body: some View {
        listContent
            .listStyle(.sidebar)
            .scrollContentBackground(.hidden)
            .background(backgroundGradient)
            .refreshable {
                await viewModel.refresh()
            }
            .navigationTitle("Boards")
            // iPhone: large title with search below, iPad: inline with pill toolbar
            .navigationBarTitleDisplayMode(horizontalSizeClass == .regular ? .inline : .large)
            .searchable(text: $searchText, prompt: "Search")
            .toolbar { toolbarContent }
            .onChange(of: searchText) { _, newValue in
                viewModel.updateSearchQuery(newValue)
            }
            .errorAlert(error: $viewModel.error)
    }

    // MARK: - List Content

    @ViewBuilder
    private var listContent: some View {
        List(selection: $selectedBoard) {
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
                    .tag(board)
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
        BoardRowView(
            board: board,
            isArchived: isArchived,
            hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
            onMenuAction: { action in
                handleMenuAction(action, for: board)
            }
        )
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
                    BoardRowView(
                        board: board,
                        isArchived: true,
                        hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
                        onMenuAction: { action in
                            handleMenuAction(action, for: board)
                        }
                    )
                    .tag(board)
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
        if horizontalSizeClass == .regular {
            // iPad: Home button on the left (inside sidebar)
            if let onDismiss = onDismiss {
                ToolbarItem(placement: .topBarLeading) {
                    Button {
                        onDismiss()
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "square.grid.2x2")
                                .font(.system(size: 14, weight: .medium))
                            Text("Home")
                                .font(.system(size: 14, weight: .medium))
                        }
                        .foregroundStyle(.primary)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(
                            Capsule()
                                .fill(Color(.systemGray5))
                        )
                    }
                }
            }

            // iPad: Grouped buttons in a pill-shaped container on the right
            ToolbarItem(placement: .topBarTrailing) {
                HStack(spacing: 0) {
                    // Create board button
                    Button {
                        showCreateSheet = true
                    } label: {
                        Image(systemName: "plus")
                            .font(.system(size: 15, weight: .medium))
                            .foregroundStyle(.primary)
                            .frame(width: 36, height: 32)
                    }

                    // Sync button (if pending)
                    if viewModel.pendingSyncCount > 0 {
                        Divider()
                            .frame(height: 16)

                        Button {
                            viewModel.syncAll()
                        } label: {
                            ZStack(alignment: .topTrailing) {
                                Image(systemName: "arrow.triangle.2.circlepath.icloud")
                                    .font(.system(size: 15, weight: .medium))
                                    .foregroundStyle(.primary)

                                Text("\(viewModel.pendingSyncCount)")
                                    .font(.system(size: 9, weight: .bold))
                                    .foregroundStyle(.white)
                                    .padding(3)
                                    .background(Circle().fill(Color.red))
                                    .offset(x: 6, y: -6)
                            }
                            .frame(width: 36, height: 32)
                        }
                    }
                }
                .background(
                    Capsule()
                        .fill(Color(.systemGray5))
                )
            }
        } else {
            // iPhone: Traditional toolbar items
            ToolbarItemGroup(placement: .topBarTrailing) {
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
