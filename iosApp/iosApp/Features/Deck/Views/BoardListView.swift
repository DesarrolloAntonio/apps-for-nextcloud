import SwiftUI
import ComposeApp

/// Board list view showing all Deck boards - iOS native version with Notes app style
struct BoardListView: View {
    @StateObject private var viewModel = BoardListViewModelWrapper()
    @State private var showCreateSheet = false
    @State private var searchText = ""
    @State private var showArchived = false

    var body: some View {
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
                // Upcoming cards card
                Section {
                    NavigationLink {
                        UpcomingCardsView()
                    } label: {
                        upcomingCardsRow
                    }
                }
                .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
                .listRowBackground(Color.clear)
                .listRowSeparator(.hidden)

                // Active boards section
                Section {
                    ForEach(activeBoards, id: \.id) { board in
                        NavigationLink {
                            BoardWorkspaceView(board: board)
                        } label: {
                            BoardRowView(
                                board: board,
                                hasPendingSync: viewModel.hasPendingSync(boardId: board.id),
                                onMenuAction: { action in
                                    handleMenuAction(action, for: board)
                                }
                            )
                        }
                    }
                }
                .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 4, trailing: 16))
                .listRowBackground(Color.clear)
                .listRowSeparator(.hidden)

                // Archived boards section
                if !archivedBoards.isEmpty {
                    Section {
                        archivedSection
                    }
                    .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 4, trailing: 16))
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
                }
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(backgroundGradient)
        .refreshable {
            await viewModel.refresh()
        }
        .navigationTitle("Boards")
        .navigationBarTitleDisplayMode(.large)
        .searchable(text: $searchText, prompt: "Search")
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
                    NavigationLink {
                        BoardWorkspaceView(board: board)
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
                    Image(systemName: "square.and.pencil")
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

// MARK: - Board Row View (iOS Notes style)

struct BoardRowView: View {
    let board: Board
    var isArchived: Bool = false
    var hasPendingSync: Bool = false
    var onMenuAction: ((BoardMenuAction) -> Void)?

    var body: some View {
        HStack(spacing: 12) {
            // Board icon with color
            Image(systemName: isArchived ? "archivebox.fill" : "rectangle.split.3x3.fill")
                .font(.title2)
                .foregroundStyle(Color(hex: board.color).opacity(isArchived ? 0.5 : 1.0))
                .frame(width: 32)

            // Board info
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(board.title)
                        .font(.body)
                        .foregroundStyle(isArchived ? .secondary : .primary)
                        .lineLimit(1)

                    if hasPendingSync {
                        Image(systemName: "icloud.slash")
                            .font(.caption2)
                            .foregroundStyle(.red)
                    }

                    if isArchived {
                        Text("Archived")
                            .font(.caption2)
                            .foregroundStyle(.orange)
                    }
                }

                Text("\(board.users.count) members")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            Spacer()

            // Item count (like Notes app)
            Text("\(board.users.count)")
                .font(.body)
                .foregroundStyle(.secondary)
        }
        .padding(.vertical, 8)
        .padding(.horizontal, 12)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(Color(.systemBackground))
        )
        .contextMenu {
            if let onMenuAction = onMenuAction {
                if isArchived {
                    Button {
                        onMenuAction(.unarchive)
                    } label: {
                        SwiftUI.Label("Unarchive", systemImage: "tray.and.arrow.up")
                    }
                } else {
                    Button {
                        onMenuAction(.edit)
                    } label: {
                        SwiftUI.Label("Edit", systemImage: "pencil")
                    }

                    Button {
                        onMenuAction(.clone)
                    } label: {
                        SwiftUI.Label("Clone", systemImage: "doc.on.doc")
                    }

                    Button {
                        onMenuAction(.archive)
                    } label: {
                        SwiftUI.Label("Archive", systemImage: "archivebox")
                    }
                }

                Divider()

                Button(role: .destructive) {
                    onMenuAction(.delete)
                } label: {
                    SwiftUI.Label("Delete", systemImage: "trash")
                }
            }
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
