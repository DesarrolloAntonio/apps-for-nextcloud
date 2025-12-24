import SwiftUI
import ComposeApp

/// Board list view showing all Deck boards - iOS native version matching Android design
struct BoardListView: View {
    @StateObject private var viewModel = BoardListViewModelWrapper()
    @State private var showCreateSheet = false
    @State private var searchText = ""
    @State private var showArchived = false

    var body: some View {
        ZStack {
            // Background gradient similar to Android
            backgroundGradient

            ScrollView {
                LazyVStack(spacing: 12) {
                    // Search bar
                    searchBar
                        .padding(.horizontal, 16)
                        .padding(.top, 8)

                    if viewModel.isLoading && viewModel.boards.isEmpty {
                        loadingView
                            .frame(maxWidth: .infinity)
                            .padding(.top, 100)
                    } else if viewModel.filteredBoards.isEmpty && !viewModel.isLoading {
                        emptyStateView
                            .padding(.top, 60)
                    } else {
                        // Upcoming cards card
                        upcomingCardsCard
                            .padding(.horizontal, 16)

                        // Active boards
                        ForEach(activeBoards, id: \.id) { board in
                            NavigationLink {
                                BoardDetailPlaceholderView(board: board)
                            } label: {
                                BoardCardView(
                                    board: board,
                                    hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
                                    onMenuAction: { action in
                                        handleMenuAction(action, for: board)
                                    }
                                )
                            }
                            .buttonStyle(.plain)
                            .padding(.horizontal, 16)
                        }

                        // Archived boards section
                        if !archivedBoards.isEmpty {
                            archivedSection
                                .padding(.horizontal, 16)
                        }
                    }
                }
                .padding(.bottom, 100) // Space for FAB
            }
            .refreshable {
                await viewModel.refresh()
            }

            // Floating Action Button
            VStack {
                Spacer()
                HStack {
                    Spacer()
                    fabButton
                        .padding(.trailing, 16)
                        .padding(.bottom, 16)
                }
            }
        }
        .navigationTitle("Boards")
        .navigationBarTitleDisplayMode(.large)
        .toolbar {
            toolbarContent
        }
        .sheet(isPresented: $showCreateSheet) {
            CreateBoardSheet(onCreate: { title, color in
                viewModel.createBoard(title: title, color: color)
            })
        }
        .onChange(of: searchText) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
        .errorAlert(error: $viewModel.error)
    }

    // MARK: - Computed Properties

    private var activeBoards: [Board] {
        viewModel.filteredBoards.filter { !$0.archived }
    }

    private var archivedBoards: [Board] {
        viewModel.filteredBoards.filter { $0.archived }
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

    // MARK: - Search Bar

    private var searchBar: some View {
        HStack(spacing: 12) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(.secondary)

            TextField("Search boards...", text: $searchText)
                .textFieldStyle(.plain)
        }
        .padding(14)
        .background(
            RoundedRectangle(cornerRadius: 28)
                .fill(Color(.systemBackground).opacity(0.9))
        )
    }

    // MARK: - Upcoming Cards Card

    private var upcomingCardsCard: some View {
        Button {
            // TODO: Navigate to upcoming cards
        } label: {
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

                Image(systemName: "chevron.right")
                    .foregroundStyle(.white.opacity(0.7))
            }
            .padding(16)
            .background(
                RoundedRectangle(cornerRadius: 16)
                    .fill(Color.nextcloudBlue)
            )
        }
        .buttonStyle(.plain)
    }

    // MARK: - Archived Section

    private var archivedSection: some View {
        VStack(spacing: 12) {
            // Archived header
            Button {
                withAnimation(.easeInOut(duration: 0.3)) {
                    showArchived.toggle()
                }
            } label: {
                HStack(spacing: 12) {
                    Image(systemName: showArchived ? "chevron.down" : "chevron.right")
                        .font(.subheadline)
                        .foregroundStyle(.white)

                    Image(systemName: "archivebox")
                        .foregroundStyle(.white)

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Archived boards")
                            .font(.headline)
                            .foregroundStyle(.white)

                        Text("\(archivedBoards.count) \(archivedBoards.count == 1 ? "board" : "boards")")
                            .font(.caption)
                            .foregroundStyle(.white.opacity(0.8))
                    }

                    Spacer()
                }
                .padding(16)
                .background(
                    RoundedRectangle(cornerRadius: 16)
                        .fill(Color.gray.opacity(0.6))
                )
            }
            .buttonStyle(.plain)

            // Archived boards
            if showArchived {
                ForEach(archivedBoards, id: \.id) { board in
                    NavigationLink {
                        BoardDetailPlaceholderView(board: board)
                    } label: {
                        BoardCardView(
                            board: board,
                            isArchived: true,
                            hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
                            onMenuAction: { action in
                                handleMenuAction(action, for: board)
                            }
                        )
                    }
                    .buttonStyle(.plain)
                    .transition(.opacity.combined(with: .move(edge: .top)))
                }
            }
        }
    }

    // MARK: - FAB

    private var fabButton: some View {
        Button {
            showCreateSheet = true
        } label: {
            Image(systemName: "plus")
                .font(.title2.weight(.semibold))
                .foregroundStyle(.white)
                .frame(width: 56, height: 56)
                .background(
                    Circle()
                        .fill(Color.nextcloudBlue)
                        .shadow(color: Color.nextcloudBlue.opacity(0.4), radius: 8, x: 0, y: 4)
                )
        }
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
        }
    }

    // MARK: - Actions

    private func handleMenuAction(_ action: BoardMenuAction, for board: Board) {
        switch action {
        case .archive:
            viewModel.archiveBoard(boardId: board.id)
        case .unarchive:
            viewModel.unarchiveBoard(boardId: board.id)
        case .delete:
            viewModel.deleteBoard(boardId: board.id)
        case .edit:
            // TODO: Show edit sheet
            break
        case .clone:
            // TODO: Show clone sheet
            break
        }
    }
}

// MARK: - Board Card View (matching Android design)

struct BoardCardView: View {
    let board: Board
    var isArchived: Bool = false
    var hasPendingSync: Bool = false
    var onMenuAction: ((BoardMenuAction) -> Void)?

    @State private var showMenu = false

    var body: some View {
        HStack(spacing: 16) {
            // Board icon with color background
            boardIcon

            // Board info
            VStack(alignment: .leading, spacing: 4) {
                Text(board.title)
                    .font(.headline)
                    .foregroundStyle(isArchived ? .secondary : .primary)
                    .lineLimit(1)

                // Members info row
                HStack(spacing: 4) {
                    Image(systemName: "person.2")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    Text("\(board.users.count) members")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    if hasPendingSync {
                        Image(systemName: "icloud.slash")
                            .font(.caption)
                            .foregroundStyle(.red)
                    }

                    if isArchived {
                        Text("Archived")
                            .font(.caption2)
                            .fontWeight(.medium)
                            .foregroundStyle(.orange)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(
                                RoundedRectangle(cornerRadius: 4)
                                    .fill(Color.orange.opacity(0.15))
                            )
                    }
                }
            }

            Spacer()

            // Menu button
            if onMenuAction != nil {
                Menu {
                    if isArchived {
                        Button {
                            onMenuAction?(.unarchive)
                        } label: {
                            Label("Unarchive", systemImage: "tray.and.arrow.up")
                        }
                    } else {
                        Button {
                            onMenuAction?(.edit)
                        } label: {
                            Label("Edit", systemImage: "pencil")
                        }

                        Button {
                            onMenuAction?(.clone)
                        } label: {
                            Label("Clone", systemImage: "doc.on.doc")
                        }

                        Button {
                            onMenuAction?(.archive)
                        } label: {
                            Label("Archive", systemImage: "archivebox")
                        }
                    }

                    Divider()

                    Button(role: .destructive) {
                        onMenuAction?(.delete)
                    } label: {
                        Label("Delete", systemImage: "trash")
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.title3)
                        .foregroundStyle(.secondary)
                        .frame(width: 40, height: 40)
                }
            }
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(Color(.systemBackground))
        )
    }

    private var boardIcon: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 12)
                .fill(Color(hex: board.color).opacity(isArchived ? 0.08 : 0.15))
                .frame(width: 48, height: 48)

            Image(systemName: isArchived ? "archivebox" : "rectangle.split.3x3")
                .font(.title3)
                .foregroundStyle(Color(hex: board.color).opacity(isArchived ? 0.6 : 1.0))
        }
    }
}

// MARK: - Menu Actions

enum BoardMenuAction {
    case edit
    case clone
    case archive
    case unarchive
    case delete
}

// MARK: - Board Detail Placeholder

struct BoardDetailPlaceholderView: View {
    let board: Board

    var body: some View {
        ContentUnavailableView(
            board.title,
            systemImage: "rectangle.stack",
            description: Text("Board detail view coming in Sprint 4")
        )
        .navigationTitle(board.title)
        .navigationBarTitleDisplayMode(.inline)
    }
}

// MARK: - Create Board Sheet

struct CreateBoardSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var title = ""
    @State private var selectedColor = "0082c9"

    let onCreate: (String, String) -> Void

    private let colors = [
        "0082c9", "317CBA", "4169E1", "9C27B0",
        "E91E63", "F44336", "FF9800", "FFEB3B",
        "4CAF50", "009688", "795548", "607D8B"
    ]

    var body: some View {
        NavigationStack {
            Form {
                Section("Board Name") {
                    TextField("Enter board name", text: $title)
                }

                Section("Color") {
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 6), spacing: 12) {
                        ForEach(colors, id: \.self) { color in
                            Circle()
                                .fill(Color(hex: color))
                                .frame(width: 40, height: 40)
                                .overlay {
                                    if selectedColor == color {
                                        Image(systemName: "checkmark")
                                            .foregroundStyle(.white)
                                            .fontWeight(.bold)
                                    }
                                }
                                .onTapGesture {
                                    selectedColor = color
                                }
                        }
                    }
                    .padding(.vertical, 8)
                }
            }
            .navigationTitle("New Board")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Create") {
                        onCreate(title, selectedColor)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }
}

// MARK: - ViewModel Wrapper

/// Thin wrapper that observes Kotlin ViewModel state and exposes it to SwiftUI.
/// Avoids duplicating state - just forwards the DeckUiState directly.
@MainActor
class BoardListViewModelWrapper: ObservableObject {
    /// The UI state from Kotlin ViewModel - single source of truth
    @Published private(set) var uiState: DeckUiState

    /// Pending sync count (separate flow)
    @Published private(set) var pendingSyncCount: Int = 0

    /// Error exposed for alert binding
    @Published var error: String?

    private let viewModel: BoardsListViewModel
    private var uiStateCancellable: Cancellable?
    private var syncCountCancellable: Cancellable?

    // MARK: - Computed Properties (derived from uiState)

    var boards: [Board] { Array(uiState.boards) }
    var isLoading: Bool { uiState.isLoading }
    var showArchived: Bool { uiState.showArchived }
    var searchQuery: String { uiState.searchQuery }

    var filteredBoards: [Board] {
        let query = uiState.searchQuery.lowercased()
        guard !query.isEmpty else { return boards }
        return boards.filter { $0.title.lowercased().contains(query) }
    }

    func hasPendingSync(boardId: Int32) -> Bool {
        // TODO: Track per-board sync status if needed
        false
    }

    init() {
        // Initialize with empty state
        self.uiState = DeckUiState(
            boards: [],
            selectedBoard: nil,
            isLoading: true,
            error: nil,
            searchQuery: "",
            showArchived: false,
            searchedUsers: [],
            isSearchingUsers: false
        )
        self.viewModel = KoinHelper.shared.getBoardsListViewModel()
        observeState()
    }

    private func observeState() {
        // Observe UI State
        // Note: Need MainActor.run to ensure SwiftUI @Published updates work correctly
        let uiStateWrapper = KoinIOSHelperKt.koinHelper.observeBoardsListUiState()
        uiStateCancellable = uiStateWrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.uiState = state
                if let errorMessage = state.error {
                    self?.error = errorMessage
                }
            }
        }

        // Observe pending sync count
        let syncCountWrapper = KoinIOSHelperKt.koinHelper.observePendingSyncCount()
        syncCountCancellable = syncCountWrapper.watch { [weak self] count in
            Task { @MainActor in
                self?.pendingSyncCount = Int(count)
            }
        }
    }

    // MARK: - Actions (delegate to Kotlin ViewModel)

    func refresh() async {
        viewModel.refreshBoards()
        try? await Task.sleep(nanoseconds: 500_000_000)
    }

    func updateSearchQuery(_ query: String) {
        viewModel.updateSearchQuery(query: query)
    }

    func createBoard(title: String, color: String) {
        viewModel.createNewBoard(title: title, color: color)
    }

    func deleteBoard(boardId: Int32) {
        viewModel.deleteBoard(boardId: boardId)
    }

    func archiveBoard(boardId: Int32) {
        viewModel.archiveBoard(boardId: boardId)
    }

    func unarchiveBoard(boardId: Int32) {
        viewModel.unarchiveBoard(boardId: boardId)
    }

    func toggleShowArchived() {
        viewModel.toggleShowArchived()
    }

    func syncAll() {
        viewModel.syncAll()
    }

    deinit {
        uiStateCancellable?.cancel()
        syncCountCancellable?.cancel()
    }
}
