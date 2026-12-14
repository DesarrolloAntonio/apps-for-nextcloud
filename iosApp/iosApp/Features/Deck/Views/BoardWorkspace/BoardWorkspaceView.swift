import SwiftUI
import ComposeApp

/// Kanban board workspace showing stacks and cards
/// Adapts layout based on screen size:
/// - iPhone (compact): Horizontal scroll with stack columns
/// - iPad (regular): Vertical grid with 2 columns of stacks
struct BoardWorkspaceView: View {
    let board: Board

    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var colorScheme
    @StateObject private var viewModel: BoardWorkspaceViewModelWrapper
    @State private var showAddStackSheet = false
    @State private var showFilterPanel = false
    @State private var showReorderStacksSheet = false
    @State private var selectedCard: Card?
    @State private var addCardStackId: Int32?
    @State private var cardToEditTitle: Card?
    @State private var stackToRename: Stack?
    @State private var stackToReorder: Stack?
    @State private var cardToMoveCopy: (card: Card, stackId: Int32)?
    @State private var showPendingSyncSheet = false
    /// Only to ignore the search field's echo when leaving the screen. See the binding's `set:`.
    @State private var isOnScreen = true
    /// Search text. It lives here and not in the ViewModel: see `.searchable`.
    @State private var searchText = ""

    init(board: Board) {
        self.board = board
        _viewModel = StateObject(wrappedValue: BoardWorkspaceViewModelWrapper(boardId: board.id))
    }

    var body: some View {
        ZStack {
            // Background
            backgroundGradient

            // `isLoading` is already `!stacksReady` and that is enough. With an extra `&& stacks.isEmpty` it never
            // went away after a login: the columns arrive from the board sync before their cards, so there were empty
            // columns with no indicator until everything came down. Going back to an already loaded board is still
            // instant (`stacksReady` is already true).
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
        .navigationTitle(board.title)
        .navigationBarTitleDisplayMode(.inline)
        // Search for columns and cards: the **native, plain** `.searchable`, with no `placement` and no
        // conditional mounting. Every attempt to move it or hide it turned out worse:
        //
        // - `placement: .navigationBarDrawer(.automatic)` ties the bar to the **vertical** scroll, and this board
        //   scrolls **horizontally**: it only appeared when moving columns sideways.
        // - `.navigationBarDrawer(.always)` is **ignored by iOS 26** on the iPhone: it draws it at the bottom anyway.
        // - `.searchToolbarBehavior(.minimize)` leaves a round button at the bottom, above the FAB.
        // - Mounting it only when a magnifier is tapped worked, but the bar jumped around depending on the case and
        //   an `\.isSearching` observer was needed to close it.
        //
        // Without any of that, the bar shows up wherever iOS puts it (at the bottom on iPhone 26, in the navigation
        // bar on iPad) and behaves like in any system app. It always takes its space, and that is the agreed price
        // for being predictable.
        // The field writes to a local `@State` and from there it is sent to the ViewModel. Before, the `get` read
        // `viewModel.boardSearchQuery`, which comes back from Kotlin with a delay: when typing fast, each new letter
        // was overwritten with the old value and characters were lost ("kauri" ended up as "kau", measured on an
        // iPhone).
        .searchable(text: $searchText, prompt: "Search cards and lists")
        .onChange(of: searchText) { _, newValue in
            // When leaving the screen the search field rewrites its last text. Without this guard, that echo
            // arrives after the `clearBoardSearch()` below and the filter travels to the next board (the ViewModel is
            // a single instance).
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
        // `onDisappear` also fires when opening a card (the detail is stacked on top), and without this
        // `isOnScreen` stayed `false` forever: on return, the search field kept accepting text but the guard
        // dropped every letter and nothing was filtered. On return the step is reopened and what was being
        // searched is restored; if what happened was leaving the board, the `@State` dies with the view and
        // there is nothing to restore.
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
            ReorderStacksSheet(stacks: viewModel.stacks) { reorderedStacks in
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
        .navigationDestination(item: $selectedCard) { card in
            CardDetailsView(
                card: card,
                boardId: board.id,
                availableLabels: viewModel.availableLabels,
                availableUsers: viewModel.availableUsers
            )
        }
        .onChange(of: selectedCard) { oldValue, newValue in
            // Refresh board when returning from card details
            if oldValue != nil && newValue == nil {
                viewModel.refreshBoard()
            }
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

    // MARK: - Background

    private var backgroundGradient: some View {
        // The board color takes the place of the purple blob: it brings back the per-board tint that existed
        // before Mist (`BoardTintedBackgroundGradient`).
        MistBackground(tint: Color(hex: board.color), spansSplitView: true)
    }

    // MARK: - Stacks Content

    @ViewBuilder
    private var stacksContent: some View {
        // Both iPhone and iPad: Horizontal scroll with stack columns
        // iPad gets wider columns
        horizontalStacksScroll
    }

    /// Horizontal scrolling stack columns (used on both iPhone and iPad)
    private var horizontalStacksScroll: some View {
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
            onCardTap: { card in
                selectedCard = card
            },
            onAddCard: {
                addCardStackId = stack.id
            },
            onCardAction: { action, card in
                handleCardAction(action, card: card, stackId: stack.id)
            },
            onStackAction: { action in
                handleStackAction(action, stack: stack)
            },
            canManage: board.permissions.manage,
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

    /// Creating a column needs `manage`, `edit` is not enough. On a shared board without that permission the
    /// server returns 403, so the button is not shown instead of offering something that will fail. Cards use
    /// `edit` and are untouched.
    @ViewBuilder
    private var fabButton: some View {
        if board.permissions.manage {
            // "stack" is the API's internal name; the web and Android say "list".
            AppFAB(icon: "plus.rectangle.portrait", accessibilityLabel: "Add list", tint: Color(hex: board.color)) {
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
            AppEmptyStateView.noStacks(accentColor: Color(hex: board.color)) {
                showAddStackSheet = true
            }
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
                // It is the only conditional of the three (`pendingSyncCount > 0`), and the group is right-aligned: in
                // the middle, every time it appeared or went away it **moved the filter button**, right when the user
                // has just made a change offline and is about to tap something. In front, only the transient one takes
                // and frees space on the outside, and the two fixed ones never move.
                //
                // It is also what News (`NewsFeedsView`) and Notes (`NotesSplitView`) already do: the conditional
                // first, the permanent ones last. Deck was the odd one out.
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

                    // Moving columns needs `manage`: without it the server returns 403 (same as on Android).
                    if board.permissions.manage {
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
            viewModel.deleteCard(cardId: card.id, stackId: stackId)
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
            viewModel.deleteStack(stackId: stack.id)
        }
    }
}
