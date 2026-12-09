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
    /// El buscador se enseña sólo cuando se pide desde el menú. Ver `searchField`.
    /// Sólo para ignorar el eco del buscador al salir de la pantalla. Ver el `set:` del binding.
    @State private var isOnScreen = true
    /// Texto del buscador. Vive aquí y no en el ViewModel: ver el `.searchable`.
    @State private var searchText = ""

    /// Grid columns for iPad: 2 columns like Android's StaggeredGridCells.Fixed(2)
    private let iPadColumns = [
        GridItem(.flexible(), spacing: 16),
        GridItem(.flexible(), spacing: 16)
    ]

    init(board: Board) {
        self.board = board
        _viewModel = StateObject(wrappedValue: BoardWorkspaceViewModelWrapper(boardId: board.id))
    }

    var body: some View {
        ZStack {
            // Background
            backgroundGradient

            // AND-745, lado iOS: `isLoading` ya es `!stacksReady` y basta. Con el `&& stacks.isEmpty`
            // de antes no salía nunca tras un login: las columnas llegan del sync de tableros antes
            // que sus tarjetas, así que había columnas vacías sin indicador hasta que bajaba todo.
            // Volver a un tablero ya cargado sigue siendo instantáneo (`stacksReady` ya es true).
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
        // Buscador de columnas y tarjetas: el `.searchable` **nativo y a pelo**, sin `placement` ni
        // montaje condicional. Cada intento de moverlo de sitio o de esconderlo salió peor:
        //
        // - `placement: .navigationBarDrawer(.automatic)` ata la barra al scroll **vertical**, y
        //   este tablero scrollea en **horizontal**: sólo aparecía al mover columnas de lado.
        // - `.navigationBarDrawer(.always)` **iOS 26 lo ignora** en el iPhone: la pinta abajo igual.
        // - `.searchToolbarBehavior(.minimize)` deja un botón redondo abajo, encima del FAB.
        // - Montarlo sólo al pulsar una lupa funcionaba, pero la barra saltaba de sitio según el
        //   caso y hacía falta un observador de `\.isSearching` para cerrarla.
        //
        // Sin nada de eso, la barra sale donde iOS diga —abajo en iPhone 26, en la barra de
        // navegación en iPad— y se comporta igual que en cualquier app del sistema. Ocupa su sitio
        // siempre, y ese es el precio acordado a cambio de que sea predecible.
        // El campo escribe en un `@State` local y de ahí se manda al ViewModel. Antes el `get` leía
        // `viewModel.boardSearchQuery`, que vuelve de Kotlin con retraso: tecleando deprisa, cada
        // letra nueva se pisaba con el valor viejo y se perdían caracteres («kauri» se quedaba en
        // «kau», medido en el iPhone el 2026-10-07).
        .searchable(text: $searchText, prompt: "Search cards and lists")
        .onChange(of: searchText) { _, newValue in
            // Al salir de la pantalla el buscador reescribe su último texto. Sin este guard, ese eco
            // llega después del `clearBoardSearch()` de abajo y el filtro viaja al siguiente
            // tablero (el ViewModel es único).
            guard isOnScreen else { return }
            viewModel.updateBoardSearchQuery(newValue)
        }
        // Si el ViewModel lo vacía por su cuenta (p. ej. «Clear all» del panel de filtros), el campo
        // también. Sólo cuando el ViewModel ya iba al día con el campo (`old == searchText`): si no,
        // es el eco atrasado de algo que el usuario acaba de borrar y reescribir.
        .onChange(of: viewModel.boardSearchQuery) { old, query in
            if isOnScreen && query.isEmpty && !searchText.isEmpty && old == searchText {
                searchText = ""
            }
        }
        // Se busca en títulos que casi siempre van en minúscula; sin esto sale «Stack2».
        .textInputAutocapitalization(.never)
        .autocorrectionDisabled()
        .onDisappear {
            isOnScreen = false
            viewModel.clearBoardSearch()
        }
        // `onDisappear` salta también al abrir una tarjeta (el detalle se apila encima), y sin
        // esto `isOnScreen` se quedaba en `false` para siempre: al volver, el buscador seguía
        // escribiendo pero el guard tiraba cada letra y no filtraba nada (iPhone, 2026-10-07). Al
        // volver se reabre el paso y se repone lo que se estaba buscando; si lo que se hizo fue
        // salir del tablero, el `@State` muere con la vista y no hay nada que reponer.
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
        // El color del tablero toma el sitio de la mancha violeta: recupera el tinte por tablero
        // que había antes de Mist (`BoardTintedBackgroundGradient`).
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

    /// QA 2026-08-13: crear una columna pide `manage`, no basta con `edit`. En un tablero
    /// compartido sin ese permiso el servidor devuelve 403, así que el botón no se enseña en vez de
    /// ofrecer algo que va a fallar. Las tarjetas van con `edit` y no se tocan.
    @ViewBuilder
    private var fabButton: some View {
        if board.permissions.manage {
            // F16 (QA 2026-11-13): «stack» es el nombre interno de la API; la web y Android dicen «list».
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
                // El botón de sincronizar va el PRIMERO del grupo, no en medio.
                //
                // Es el único condicional de los tres (`pendingSyncCount > 0`), y el grupo se
                // alinea a la derecha: metido en medio, cada vez que aparecía o se iba **movía de
                // sitio el botón de filtrar** — justo cuando el usuario acaba de hacer un cambio
                // sin red y va a tocar algo. Delante, sólo el transitorio ocupa y libera hueco por
                // fuera, y los dos fijos no se mueven nunca.
                //
                // Es además lo que ya hacían News (`NewsFeedsView`) y Notes (`NotesSplitView`):
                // el condicional primero, los permanentes al final. Deck era el raro.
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

                    // Mover columnas pide `manage`: sin él el servidor da 403 (igual que en Android).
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
