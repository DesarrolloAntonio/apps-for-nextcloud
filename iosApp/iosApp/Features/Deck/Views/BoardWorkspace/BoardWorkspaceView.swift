import SwiftUI
import ComposeApp

/// Kanban board workspace showing stacks and cards: a horizontal scroll of stack columns on both
/// iPhone and iPad, with wider columns on iPad.
struct BoardWorkspaceView: View {
    let board: Board
    @Binding var selectedCard: Card?

    @StateObject private var viewModel: BoardWorkspaceViewModelWrapper
    @State private var showAddStackSheet = false
    @State private var showFilterPanel = false
    @State private var showReorderStacksSheet = false
    @State private var addCardStackId: Int32?
    @State private var cardToEditTitle: Card?
    @State private var stackToRename: Stack?
    @State private var stackToReorder: Stack?
    @State private var cardToMoveCopy: (card: Card, stackId: Int32)?
    /// The card and the list waiting for their deletion to be confirmed.
    @State private var cardToDelete: Card?
    @State private var stackToDelete: Stack?
    @State private var showPendingSyncSheet = false
    /// Only to ignore the search field's echo when leaving the screen. See the `onChange` of `searchText`.
    @State private var isOnScreen = true
    /// Search text. It lives here and not in the ViewModel: see `.searchable`.
    @State private var searchText = ""

    init(board: Board, selectedCard: Binding<Card?>) {
        self.board = board
        _selectedCard = selectedCard
        _viewModel = StateObject(wrappedValue: BoardWorkspaceViewModelWrapper(boardId: board.id))
    }

    /// Creating, renaming, moving and deleting lists needs `manage`; the cards also work with `edit`. Without them
    /// the server returns 403, so what would fail is not offered. Same rules as Android (`BoardTabsContent`).
    private var canManage: Bool { board.permissions.manage }
    private var canEdit: Bool { canManage || board.permissions.edit }

    /// The card detail and the move/copy sheet show the same error, and they are the ones on top.
    private var errorToShow: String? {
        selectedCard == nil && cardToMoveCopy == nil ? viewModel.error : nil
    }

    private var boardArea: some View {
        ZStack {
            // Background
            backgroundGradient

            // `isLoading` is already `!stacksReady`. Do not add `&& stacks.isEmpty`: after a login the columns arrive
            // from the board sync before their cards, and the board would show empty columns with no indicator. Going
            // back to an already loaded board is instant because `stacksReady` is already true.
            if viewModel.isLoading {
                loadingView
            } else if viewModel.stacks.isEmpty {
                emptyStateView
            } else {
                stacksContent
            }

            // FAB for adding stack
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
    }

    var body: some View {
        boardArea
        .navigationTitle(board.title)
        .navigationBarTitleDisplayMode(.inline)
        // The plain `.searchable`, because none of its variants fits this board:
        //
        // - `.navigationBarDrawer(.automatic)` ties the bar to the vertical scroll, and the board scrolls
        //   horizontally.
        // - `.navigationBarDrawer(.always)` is ignored by iOS 26 on the iPhone, which draws it at the bottom anyway.
        // - `.searchToolbarBehavior(.minimize)` leaves a round button at the bottom, above the FAB.
        //
        // The field writes to a local `@State` and from there it is sent to the ViewModel. Bound directly to
        // `viewModel.boardSearchQuery`, which comes back from Kotlin with a delay, it would lose letters when typing
        // fast.
        .searchable(text: $searchText, prompt: "Search cards and lists")
        .onChange(of: searchText) { _, newValue in
            // When leaving the screen the search field rewrites its last text. Without this guard, that echo would
            // arrive after the `clearBoardSearch()` below and the filter would travel to the next board (the ViewModel
            // is a single instance).
            guard isOnScreen else { return }
            viewModel.updateBoardSearchQuery(newValue)
        }
        // If the ViewModel clears it by itself (e.g. "Clear all" in the filter panel), the field is cleared too.
        // Only when the ViewModel was already in step with the field (`old == searchText`): otherwise it is the
        // late echo of something the user just deleted and retyped.
        .onChange(of: viewModel.boardSearchQuery) { old, query in
            if isOnScreen && query.isEmpty && !searchText.isEmpty && old == searchText {
                searchText = ""
            }
        }
        // Titles are mostly lowercase; without this it shows up as "Stack2".
        .textInputAutocapitalization(.never)
        .autocorrectionDisabled()
        .onDisappear {
            isOnScreen = false
            viewModel.clearBoardSearch()
        }
        // `onDisappear` also fires when opening a card (the detail is stacked on top), so on return `isOnScreen`
        // has to be set again, or the guard above would drop every letter typed, and the search is restored. After
        // leaving the board there is nothing to restore: the `@State` dies with the view.
        .onAppear {
            isOnScreen = true
            if !searchText.isEmpty {
                viewModel.updateBoardSearchQuery(searchText)
            }
        }
        .toolbar {
            toolbarContent
        }
        .sheet(isPresented: $showAddStackSheet) {
            AddStackSheet { title in
                viewModel.createStack(title: title)
            }
        }
        .sheet(item: $addCardStackId) { stackId in
            AddCardSheet { title, description in
                viewModel.createCard(stackId: stackId, title: title, description: description)
            }
        }
        .sheet(isPresented: $showFilterPanel) {
            FilterPanelView(viewModel: viewModel)
        }
        .sheet(isPresented: $showReorderStacksSheet) {
            // The whole board: the search leaves lists out, and the ones left out could not be placed.
            ReorderStacksSheet(stacks: viewModel.allStacks) { reorderedStacks in
                viewModel.reorderStacks(reorderedStacks)
            }
        }
        .sheet(item: $cardToEditTitle) { card in
            EditCardTitleSheet(card: card) { newTitle in
                viewModel.updateCardTitle(card: card, newTitle: newTitle)
            }
        }
        .sheet(item: $stackToRename) { stack in
            RenameStackSheet(stack: stack) { newTitle in
                viewModel.renameStack(stackId: stack.id, newTitle: newTitle)
            }
        }
        .sheet(item: $stackToReorder) { stack in
            ReorderCardsSheet(stack: stack) { orderedCardIds in
                viewModel.reorderCardsInStack(stackId: stack.id, orderedCardIds: orderedCardIds)
            }
        }
        .sheet(isPresented: Binding(
            get: { cardToMoveCopy != nil },
            set: { if !$0 { cardToMoveCopy = nil } }
        )) {
            if let moveCopyData = cardToMoveCopy {
                MoveCopyCardSheet(
                    card: moveCopyData.card,
                    currentBoardId: board.id,
                    currentStackId: moveCopyData.stackId,
                    viewModel: viewModel
                ) {
                    cardToMoveCopy = nil
                }
            }
        }
        .onChange(of: selectedCard) { oldValue, newValue in
            // Refresh board when returning from card details
            if oldValue != nil && newValue == nil {
                viewModel.refreshBoard()
            }
        }
        .errorAlert(errorToShow) { viewModel.dismissError() }
        .deleteConfirmation(String(localized: "Delete card"), item: $cardToDelete) { card in
            String(localized: "Delete \"\(card.title)\"? This can't be undone.")
        } onDelete: { card in
            viewModel.deleteCard(cardId: card.id, stackId: card.stackId)
        }
        .deleteConfirmation(String(localized: "Delete list"), item: $stackToDelete) { stack in
            String(localized: "Delete \"\(stack.title)\" and all the cards in it? This can't be undone.")
        } onDelete: { stack in
            viewModel.deleteStack(stackId: stack.id)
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

    // MARK: - Background

    private var backgroundGradient: some View {
        // The board color takes the place of the violet blob.
        MistBackground(tint: Color(hex: board.color), spansSplitView: true)
    }

    // MARK: - Stacks Content

    /// Horizontal scrolling stack columns (used on both iPhone and iPad)
    private var stacksContent: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(alignment: .top, spacing: 16) {
                ForEach(viewModel.stacks, id: \.id) { stack in
                    stackColumnView(for: stack)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
        }
        .scrollEdgeEffectHidden(true, for: .top)
    }

    /// Creates a stack column view with shared configuration
    private func stackColumnView(for stack: Stack) -> some View {
        StackColumnView(
            stack: stack,
            boardColor: board.color,
            boardId: board.id,
            authHeader: viewModel.authHeader,
            serverUrl: viewModel.serverUrl,
            showImages: viewModel.showCardCoverImages,
            isCompact: viewModel.isCompactMode,
            onCardTap: { card in
                selectedCard = card
            },
            onAddCard: canEdit ? { addCardStackId = stack.id } : nil,
            onCardAction: { action, card in
                handleCardAction(action, card: card, stackId: stack.id)
            },
            onStackAction: { action in
                handleStackAction(action, stack: stack)
            },
            canManage: canManage,
            canEdit: canEdit,
            onRefresh: { await viewModel.refresh() },
            onLoadImages: {
                viewModel.loadImagesForStack(stackId: stack.id)
            },
            onMoveCard: { transferableCard, targetStackId, targetIndex in
                viewModel.moveCardToStack(
                    cardId: transferableCard.cardId,
                    fromStackId: transferableCard.stackId,
                    toStackId: targetStackId,
                    atIndex: targetIndex
                )
            }
        )
    }

    // MARK: - FAB

    @ViewBuilder
    private var fabButton: some View {
        if canManage {
            // "stack" is the API's internal name; the web and Android say "list".
            AppFAB(icon: "plus.rectangle.portrait", accessibilityLabel: String(localized: "Add list"), tint: Color(hex: board.color)) {
                showAddStackSheet = true
            }
        }
    }

    // MARK: - Loading & Empty States

    private var loadingView: some View {
        AppLoadingView(message: AppStrings.loadingBoard)
    }

    @ViewBuilder
    private var emptyStateView: some View {
        let query = viewModel.boardSearchQuery.trimmingCharacters(in: .whitespaces)
        if query.isEmpty {
            AppEmptyStateView.noStacks(
                accentColor: Color(hex: board.color),
                onCreate: canManage ? { showAddStackSheet = true } : nil
            )
        } else {
            AppEmptyStateView.noSearchResults(query: query)
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        ToolbarItem(placement: .primaryAction) {
            HStack(spacing: 12) {
                // The sync button goes FIRST in the group, not in the middle.
                //
                // It is the only conditional one of the three (`pendingSyncCount > 0`) and the group is right-aligned:
                // in the middle, it would move the filter button every time it appears or goes away. News
                // (`NewsFeedsView`) and Notes (`NotesSplitView`) use the same order.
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

                // Filter button
                Button {
                    showFilterPanel = true
                } label: {
                    ZStack(alignment: .topTrailing) {
                        Image(systemName: "line.3.horizontal.decrease.circle")

                        if viewModel.hasActiveFilters {
                            Circle()
                                .fill(Color.red)
                                .frame(width: 8, height: 8)
                                .offset(x: 4, y: -4)
                        }
                    }
                }

                // Display options menu
                Menu {
                    Button {
                        viewModel.toggleShowArchivedCards()
                    } label: {
                        Label(
                            viewModel.showArchivedCards ? "Hide Archived" : "Show Archived",
                            systemImage: "archivebox"
                        )
                    }
                    .accessibilityIdentifier("toggle_show_archived")

                    Button {
                        viewModel.toggleShowCardCoverImages()
                    } label: {
                        Label(
                            viewModel.showCardCoverImages ? "Hide Covers" : "Show Covers",
                            systemImage: "photo"
                        )
                    }
                    .accessibilityIdentifier("toggle_card_covers")

                    Button {
                        viewModel.toggleCompactMode()
                    } label: {
                        Label(
                            viewModel.isCompactMode ? "Normal Mode" : "Compact Mode",
                            systemImage: "rectangle.compress.vertical"
                        )
                    }
                    .accessibilityIdentifier("toggle_compact_mode")

                    if canManage {
                        Divider()

                        Button {
                            showReorderStacksSheet = true
                        } label: {
                            Label("Reorder lists", systemImage: "arrow.up.arrow.down")
                        }
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                }
                .accessibilityIdentifier("view_options_menu")
            }
        }
    }

    // MARK: - Actions

    private func handleCardAction(_ action: CardMenuAction, card: Card, stackId: Int32) {
        switch action {
        case .viewDetails:
            selectedCard = card
        case .editTitle:
            cardToEditTitle = card
        case .toggleDone:
            viewModel.toggleCardDone(cardId: card.id, stackId: stackId, isDone: card.done?.isEmpty == false)
        case .archive:
            viewModel.archiveCard(cardId: card.id, stackId: stackId)
        case .unarchive:
            viewModel.unarchiveCard(cardId: card.id, stackId: stackId)
        case .delete:
            cardToDelete = card
        case .assignSelf:
            viewModel.assignCurrentUserToCard(cardId: card.id, stackId: stackId)
        case .unassignSelf:
            viewModel.unassignCurrentUserFromCard(cardId: card.id, stackId: stackId)
        case .moveCopy:
            cardToMoveCopy = (card: card, stackId: stackId)
        }
    }

    private func handleStackAction(_ action: StackMenuAction, stack: Stack) {
        switch action {
        case .rename:
            stackToRename = stack
        case .reorderCards:
            stackToReorder = stack
        case .archiveAll:
            viewModel.archiveAllCardsInStack(stackId: stack.id)
        case .delete:
            stackToDelete = stack
        }
    }
}
