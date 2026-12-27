import SwiftUI
import ComposeApp

/// Reusable board list content for both iPhone (NavigationStack) and iPad (NavigationSplitView sidebar)
struct BoardListSidebarContent: View {
    @Environment(\.appAccent) private var accent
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
    /// Board waiting for its deletion to be confirmed.
    @State private var boardToDelete: Board?
    /// Optional callback to dismiss and return to Home (for iPad)
    var onDismiss: (() -> Void)?
    /// Optional callback to refresh the selected board's workspace
    var onRefreshSelectedBoard: (() async -> Void)?

    var body: some View {
        listContent
            .scrollIndicators(.hidden)
            // iPad (signal: the parent passes `onDismiss`, see `showsDisclosure`): no background of its
            // own. The system sidebar is glass and the board passes underneath when scrolling
            // horizontally; an opaque background here would cover it and cut the columns off sharply
            // against the sidebar.
            .background { if onDismiss == nil { MistBackground(spansSplitView: true) } }
            .refreshable {
                await viewModel.refresh(selectedBoardId: selectedBoard?.id)
                // Also notify the workspace to refresh if there's a selected board
                if selectedBoard != nil {
                    await onRefreshSelectedBoard?()
                }
            }
            .deleteConfirmation(String(localized: "Delete board?"), item: $boardToDelete) { board in
                String(localized: "\"\(board.title)\" and all its lists and cards will be deleted. You can't undo this from the app.")
            } onDelete: { board in
                viewModel.deleteBoard(boardId: board.id)
            }
            .navigationTitle("Boards")
            .navigationBarTitleDisplayMode(.large)
            .searchable(text: $searchText, prompt: "Search")
            .toolbar { toolbarContent }
            .errorAlert(viewModel.error) { viewModel.dismissError() }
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
        ScrollView {
            VStack(spacing: 0) {
                if viewModel.phase == .loading {
                    loadingView
                        .frame(maxWidth: .infinity)
                        .padding(.top, 60)
                } else if viewModel.phase == .failed {
                    AppEmptyStateView.loadFailed(viewModel.loadFailure) { Task { await viewModel.refresh() } }
                        .padding(.top, 40)
                } else if filteredBoards.isEmpty && !viewModel.isLoading {
                    emptyStateView
                        .padding(.top, 40)
                } else {
                    upcomingCardsSection
                        .padding(.horizontal, MistScheme.pad)
                        .padding(.top, 8)
                        .padding(.bottom, 26)

                    MistGroupLabel(String(localized: "Boards"))
                    activeBoardsSection
                        .padding(.bottom, 26)

                    archivedBoardsSection
                }
            }
            .padding(.bottom, 40)
        }
    }

    // MARK: - List Sections

    private var upcomingCardsSection: some View {
        AppHeroFilterCard(
            title: String(localized: "Upcoming cards"),
            subtitle: String(localized: "View all upcoming cards"),
            icon: "clock",
            tint: accent,
            isSelected: showUpcomingCards,
            showChevron: true
        ) {
            showUpcomingCards = true
        }
        // Twin of `deck_upcoming_entry` in Compose.
        .accessibilityIdentifier("deck_upcoming_entry")
    }

    private var activeBoardsSection: some View {
        MistGroup {
            ForEach(Array(activeBoards.enumerated()), id: \.element.id) { index, board in
                Button {
                    openBoard(board)
                } label: {
                    boardButton(for: board, isArchived: false, showsTopSeparator: index > 0)
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private var archivedBoardsSection: some View {
        if !archivedBoards.isEmpty {
            MistGroupLabel(String(localized: "Archived (\(archivedBoards.count))")) {
                // A "Show/Hide" in the header instead of a `DisclosureGroup`: the archive is a footnote,
                // not another group with the same weight as "Boards".
                Button {
                    withAnimation(.easeInOut(duration: 0.2)) { showArchived.toggle() }
                } label: {
                    Text(showArchived ? "Hide" : "Show")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(accent)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("deck_archived_toggle")
            }

            if showArchived {
                MistGroup {
                    ForEach(Array(archivedBoards.enumerated()), id: \.element.id) { index, board in
                        Button {
                            openBoard(board)
                        } label: {
                            boardButton(for: board, isArchived: true, showsTopSeparator: index > 0)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    private func boardButton(for board: Board, isArchived: Bool,
                             showsTopSeparator: Bool = true) -> some View {
        BoardRowView(
            board: board,
            isArchived: isArchived,
            hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
            isSelected: selectedBoard?.id == board.id && !showUpcomingCards,
            onMenuAction: { action in
                handleMenuAction(action, for: board)
            },
            showsTopSeparator: showsTopSeparator,
            // The size class does not tell the iPad from the iPhone here: inside the sidebar of a
            // `NavigationSplitView` it is `.compact`. The reliable signal is that on the
            // iPad the parent passes `onDismiss`.
            showsDisclosure: onDismiss == nil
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

    // MARK: - Loading & Empty States

    private var loadingView: some View {
        AppLoadingView(message: AppStrings.loadingBoards)
    }

    private var emptyStateView: some View {
        // Searching for something that is not there is NOT "you have no boards": showing "Create your
        // first board" on an account with 20 boards is a lie. Here the `.searchable` bar does not
        // disappear (the system keeps it), so it is enough to change the text.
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
        // Back-to-Home button whenever a dismiss handler is set (iPad).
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

    private func openBoard(_ board: Board) {
        showUpcomingCards = false
        selectedBoard = board
    }

    private func handleMenuAction(_ action: BoardMenuAction, for board: Board) {
        switch action {
        case .open:
            openBoard(board)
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
            // Asks for confirmation first, as on Android.
            boardToDelete = board
        }
    }
}
