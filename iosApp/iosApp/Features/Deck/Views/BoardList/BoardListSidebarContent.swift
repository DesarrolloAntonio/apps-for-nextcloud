import SwiftUI
import ComposeApp

/// Reusable board list content for both iPhone (NavigationStack) and iPad (NavigationSplitView sidebar)
struct BoardListSidebarContent: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var viewModel: BoardListViewModelWrapper
    @Binding var searchText: String
    @Binding var showArchived: Bool
    @Binding var selectedBoard: Board?
    @Binding var showUpcomingCards: Bool
    @Binding var showCreateSheet: Bool
    @Binding var boardToEdit: Board?
    @Binding var boardToClone: Board?
    @Binding var boardForDetails: Board?
    /// State for pending sync sheet
    @State private var showPendingSyncSheet = false
    /// Optional callback to dismiss and return to Home (for iPad)
    var onDismiss: (() -> Void)?
    /// Optional callback to refresh the selected board's workspace
    var onRefreshSelectedBoard: (() async -> Void)?

    var body: some View {
        listContent
            .listStyle(.sidebar)
            .scrollContentBackground(.hidden)
            .background(backgroundGradient)
            .refreshable {
                await viewModel.refresh(selectedBoardId: selectedBoard?.id)
                // Also notify the workspace to refresh if there's a selected board
                if selectedBoard != nil {
                    await onRefreshSelectedBoard?()
                }
            }
            .navigationTitle("Boards")
            // iPhone: large title with search below, iPad: inline with pill toolbar
            .navigationBarTitleDisplayMode(isPadLayout(horizontalSizeClass) ? .inline : .large)
            .searchable(text: $searchText, prompt: "Search")
            .toolbar { toolbarContent }
            .onChange(of: searchText) { _, newValue in
                viewModel.updateSearchQuery(newValue)
            }
            .errorAlert(error: $viewModel.error)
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
            // Gemelo de `deck_upcoming_entry` en Compose.
            .accessibilityIdentifier("deck_upcoming_entry")
        }
        .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
    }

    private var activeBoardsSection: some View {
        Section {
            ForEach(activeBoards, id: \.id) { board in
                Button {
                    showUpcomingCards = false
                    selectedBoard = board
                } label: {
                    boardButton(for: board, isArchived: false)
                }
                .buttonStyle(.plain)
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
            isSelected: selectedBoard?.id == board.id && !showUpcomingCards,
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
        AppBackgroundGradient()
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
                .fill(accent)
        )
    }

    // MARK: - Archived Section

    private var archivedSection: some View {
        DisclosureGroup(
            isExpanded: $showArchived,
            content: {
                ForEach(archivedBoards, id: \.id) { board in
                    Button {
                        showUpcomingCards = false
                        selectedBoard = board
                    } label: {
                        BoardRowView(
                            board: board,
                            isArchived: true,
                            hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
                            isSelected: selectedBoard?.id == board.id && !showUpcomingCards,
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
        AppLoadingView(message: AppStrings.loadingBoards)
    }

    private var emptyStateView: some View {
        // Buscar algo que no está NO es «no tienes tableros»: enseñar «Create your first board» en
        // una cuenta con 20 tableros es mentira. Aquí la barra de `.searchable` no desaparece —el
        // sistema la mantiene—, así que basta con cambiar el texto.
        if searchText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return AnyView(
                AppEmptyStateView.noBoards {
                    showCreateSheet = true
                }
            )
        }
        return AnyView(
            ContentUnavailableView.search(text: searchText)
        )
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        // Back-to-Home button whenever a dismiss handler is set (iPad). Kept
        // OUTSIDE the size-class check: inside a NavigationSplitView sidebar the
        // size class can report .compact even on iPad, which was hiding it.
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

        if isPadLayout(horizontalSizeClass) {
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

                    // Sync button hidden on iPad — shown in workspace pane instead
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
