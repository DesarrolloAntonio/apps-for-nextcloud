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

// MARK: - Stack Column View

struct StackColumnView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var colorScheme

    let stack: Stack
    let boardColor: String
    let boardId: Int32
    let authHeader: String
    let serverUrl: String
    let showImages: Bool
    let onCardTap: (Card) -> Void
    let onAddCard: () -> Void
    let onCardAction: (CardMenuAction, Card) -> Void
    let onStackAction: (StackMenuAction) -> Void
    /// `manage` del tablero: renombrar y borrar columnas lo exigen. Ver `fabButton`.
    var canManage: Bool = true
    /// Tirar hacia abajo en cualquier columna recarga el tablero entero. El tablero scrollea en
    /// horizontal, así que el gesto va en el scroll vertical de cada columna (decisión del usuario,
    /// 2026-10-07: en el iPhone no había forma de traer un cambio hecho en la web sin abrir una
    /// tarjeta). El iPad usa la misma columna, así que lo tiene igual.
    var onRefresh: (() async -> Void)? = nil
    let onLoadImages: () -> Void
    /// Callback when a card is dropped (from same or different stack)
    var onMoveCard: ((TransferableCard, Int32, Int32) -> Void)?

    @State private var isDropTargeted = false
    @State private var cardFrames: [Int32: CGRect] = [:]
    @State private var dropIndicatorIndex: Int? = nil

    /// Column width: wider on iPad for better use of space
    private var columnWidth: CGFloat {
        isPadLayout(horizontalSizeClass) ? 340 : 280
    }

    var body: some View {
        let cards = Array(stack.cards)

        VStack(alignment: .leading, spacing: 8) {
            // Stack header
            stackHeader

            // Cards list with internal scroll
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(Array(cards.enumerated()), id: \.element.id) { index, card in
                        VStack(spacing: 0) {
                            // Drop indicator before this card
                            if dropIndicatorIndex == index {
                                dropIndicator
                            }

                            cardItemView(for: card)
                                // Sin esto la vista previa al levantar la tarjeta es un rectángulo
                                // con esquinas vivas (reportado 2026-09-25).
                                .contentShape(.dragPreview,
                                              RoundedRectangle(cornerRadius: 22, style: .continuous))
                                .draggable(TransferableCard(from: card))
                                .padding(.vertical, 7)
                                .background(
                                    GeometryReader { geo in
                                        Color.clear
                                            .onAppear {
                                                cardFrames[card.id] = geo.frame(in: .named("stackScroll"))
                                            }
                                            .onChange(of: geo.frame(in: .named("stackScroll"))) { _, newFrame in
                                                cardFrames[card.id] = newFrame
                                            }
                                    }
                                )
                        }
                    }

                    // Drop indicator at the end
                    if dropIndicatorIndex == cards.count {
                        dropIndicator
                    }
                }
                // Margen para la sombra de las tarjetas (radio 10, y 6): con 4 pt el scroll la
                // recortaba y cada tarjeta llevaba un halo de esquinas rectas, a la derecha y bajo
                // la última (reportado 2026-09-25). El negativo de fuera devuelve el ancho.
                .padding(.horizontal, 14)
                .padding(.top, 4)
                .padding(.bottom, 16)
            }
            .coordinateSpace(name: "stackScroll")
            .refreshable { await onRefresh?() }
            .padding(.horizontal, -14)

            // Add card button
            addCardButton
        }
        .frame(width: columnWidth)
        .padding(.horizontal, 4)
        // Sin tarjeta maciza detrás: en el lienzo la columna es sólo su cabecera flotante y las
        // tarjetas. Al soltar encima, el realce se queda — es la única señal de dónde va a caer.
        .background {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .fill(Color(hex: boardColor).opacity(isDropTargeted ? 0.10 : 0))
        }
        .overlay {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .strokeBorder(Color(hex: boardColor).opacity(isDropTargeted ? 0.6 : 0), lineWidth: 2)
        }
        .onDrop(of: [.deckCard], delegate: CardDropDelegate(
            stack: stack,
            boardColor: boardColor,
            cardFrames: cardFrames,
            isDropTargeted: $isDropTargeted,
            dropIndicatorIndex: $dropIndicatorIndex,
            onMoveCard: onMoveCard
        ))
        .onAppear {
            // Trigger image loading when stack becomes visible
            if showImages {
                onLoadImages()
            }
        }
    }

    /// Visual indicator showing where card will be dropped
    private var dropIndicator: some View {
        RoundedRectangle(cornerRadius: 4)
            .fill(Color(hex: boardColor).opacity(0.4))
            .frame(height: 4)
            .padding(.vertical, 8)
            .transition(.opacity.combined(with: .scale(scale: 0.8)))
    }

    private func cardItemView(for card: Card) -> some View {
        CardItemView(
            card: card,
            boardColor: boardColor,
            boardId: boardId,
            authHeader: authHeader,
            serverUrl: serverUrl,
            showImages: showImages,
            onTap: { onCardTap(card) },
            onAction: { action in onCardAction(action, card) }
        )
    }

    private var stackHeader: some View {
        // Variante C (2026-11-23): píldora con un VELO del color del tablero. Las tarjetas son
        // neutras; esto las separa sin el bloque macizo de la variante B. El texto sigue siendo
        // `label`, y el punto y el contador usan `mistCanvasInk` para leerse con colores claros.
        let s = MistScheme.current(colorScheme)
        let tint = Color(hex: boardColor)
        let ink = tint.mistCanvasInk(dark: s.isDark)
        return HStack(spacing: 8) {
            Circle()
                .fill(ink)
                .frame(width: 8, height: 8)

            // Estilos de texto, no tamaños fijos: las tarjetas usan `.subheadline`, que crece con el
            // tamaño de letra del sistema. Con 15 pt fijos, en un iPhone con letra grande el título
            // de la columna se quedaba más pequeño que el de sus tarjetas.
            Text(stack.title)
                .font(.headline.weight(.bold))
                .foregroundStyle(s.label)
                .lineLimit(1)

            Spacer(minLength: 4)

            MistCount(value: stack.cards.count, tint: ink)

            Menu {
                if canManage {
                    Button {
                        onStackAction(.rename)
                    } label: {
                        Label("Rename", systemImage: "pencil")
                    }
                }

                Button {
                    onStackAction(.reorderCards)
                } label: {
                    Label("Reorder Cards", systemImage: "arrow.up.arrow.down")
                }

                Button {
                    onStackAction(.archiveAll)
                } label: {
                    Label("Archive all cards", systemImage: "archivebox")
                }

                if canManage {
                    Divider()

                    Button(role: .destructive) {
                        onStackAction(.delete)
                    } label: {
                        Label("Delete list", systemImage: "trash")
                    }
                }
            } label: {
                Image(systemName: "ellipsis")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(s.secondary)
                    .frame(width: 30, height: 30)
                    .contentShape(Rectangle())
            }
            .accessibilityIdentifier("stack_menu_\(stack.title)")
        }
        .padding(.leading, 14)
        .padding(.trailing, 4)
        .padding(.vertical, 6)
        .background(Capsule().fill(tint.opacity(s.isDark ? 0.22 : 0.16)))
        .overlay { Capsule().strokeBorder(ink.opacity(s.isDark ? 0.45 : 0.30), lineWidth: 1) }
        .padding(.bottom, 4)
    }

    private var addCardButton: some View {
        // El color del tablero como TINTA: un verde o un amarillo pálidos (los elige el usuario)
        // no se leen sobre el lienzo claro; `mistCanvasInk` los oscurece y deja el resto igual.
        let ink = Color(hex: boardColor).mistCanvasInk(dark: MistScheme.current(colorScheme).isDark)
        return Button {
            onAddCard()
        } label: {
            HStack {
                Image(systemName: "plus")
                Text("Add Card")
            }
            .font(.system(size: 15, weight: .medium))
            .foregroundStyle(ink)
            .frame(maxWidth: .infinity)
            .frame(height: 44)
            .background {
                Capsule()
                    .strokeBorder(ink.opacity(0.45),
                                  style: StrokeStyle(lineWidth: 1, dash: [5]))
            }
        }
        .accessibilityIdentifier("add_card_\(stack.title)")
    }
}

// MARK: - Card Drop Delegate

/// Custom drop delegate for card drag & drop with position tracking
struct CardDropDelegate: DropDelegate {
    let stack: Stack
    let boardColor: String
    let cardFrames: [Int32: CGRect]
    @Binding var isDropTargeted: Bool
    @Binding var dropIndicatorIndex: Int?
    var onMoveCard: ((TransferableCard, Int32, Int32) -> Void)?

    /// Header + padding offset for Y coordinate calculation
    private let headerAndPaddingOffset: CGFloat = 52

    func validateDrop(info: DropInfo) -> Bool {
        info.hasItemsConforming(to: [.deckCard])
    }

    func dropEntered(info: DropInfo) {
        withAnimation(.easeInOut(duration: 0.2)) {
            isDropTargeted = true
        }
        updateDropIndicator(at: info.location)
    }

    func dropUpdated(info: DropInfo) -> DropProposal? {
        updateDropIndicator(at: info.location)
        return DropProposal(operation: .move)
    }

    func dropExited(info: DropInfo) {
        withAnimation(.easeInOut(duration: 0.2)) {
            isDropTargeted = false
            dropIndicatorIndex = nil
        }
    }

    func performDrop(info: DropInfo) -> Bool {
        isDropTargeted = false
        dropIndicatorIndex = nil

        guard let itemProvider = info.itemProviders(for: [.deckCard]).first else {
            return false
        }

        let cards = Array(stack.cards)
        let dropIndex = calculateDropIndex(at: info.location, cards: cards)

        // Load the transferable card data
        _ = itemProvider.loadTransferable(type: TransferableCard.self) { result in
            DispatchQueue.main.async {
                switch result {
                case .success(let droppedCard):
                    // IOS-6(b): `dropIndex` se calcula sobre una lista que TODAVÍA contiene la
                    // carta arrastrada, pero el repositorio re-indexa con ella ya fuera
                    // (`CardRepositoryImpl.reorderCard` hace `.filter { it.id != cardId }`).
                    // Al arrastrar hacia abajo dentro del mismo stack, todo lo que hay entre el
                    // origen y el destino sube una posición, así que el índice pedido se pasaba
                    // siempre en uno: soltabas en la posición 3 y la carta acababa en la 4.
                    var targetIndex = dropIndex
                    if droppedCard.stackId == stack.id,
                       let currentIndex = cards.firstIndex(where: { $0.id == droppedCard.cardId }) {
                        // Soltar justo encima o justo debajo de sí misma no es un movimiento.
                        if currentIndex == dropIndex || currentIndex == dropIndex - 1 {
                            return
                        }
                        if currentIndex < dropIndex {
                            targetIndex -= 1
                        }
                    }
                    onMoveCard?(droppedCard, stack.id, Int32(targetIndex))

                case .failure:
                    break
                }
            }
        }

        return true
    }

    private func updateDropIndicator(at location: CGPoint) {
        let cards = Array(stack.cards)
        let newIndex = calculateDropIndex(at: location, cards: cards)

        if dropIndicatorIndex != newIndex {
            withAnimation(.easeInOut(duration: 0.15)) {
                dropIndicatorIndex = newIndex
            }
        }
    }

    /// PENDIENTE de IOS-6, los dos frentes que no se han cerrado:
    ///
    /// (a) `cards` viene de `uiState` **ya filtrado** —las archivadas están ocultas por defecto— y
    ///     el índice resultante viaja como posición ABSOLUTA hasta `reorderCard`, que re-indexa
    ///     sobre TODAS las cartas del stack leyendo el DAO sin filtro. Con archivadas de por medio
    ///     la carta aterriza donde no toca. Cerrarlo pide la lista sin filtrar aquí (o mover el
    ///     cálculo a Kotlin, que es quien la tiene); no es un ajuste de esta función.
    ///
    /// (c) `headerAndPaddingOffset` está cableado a 52 pt para reconciliar los dos espacios de
    ///     coordenadas. Con Dynamic Type grande la cabecera crece y el offset se desvía ~20 pt, lo
    ///     bastante para equivocar la posición en los bordes. Lo correcto es medir la cabecera con
    ///     un GeometryReader en el mismo espacio con nombre que `cardFrames`.
    private func calculateDropIndex(at location: CGPoint, cards: [Card]) -> Int {
        let adjustedY = location.y - headerAndPaddingOffset

        if adjustedY < 0 {
            return 0
        }

        for (index, card) in cards.enumerated() {
            if let frame = cardFrames[card.id] {
                let cardMidY = frame.midY
                if adjustedY < cardMidY {
                    return index
                }
            }
        }

        return cards.count
    }
}

// MARK: - Card Item View

struct CardItemView: View {
    @Environment(\.colorScheme) private var colorScheme

    /// La URL de la tarjeta, si lleva alguna y se puede abrir.
    ///
    /// Sólo `http`/`https`: el título de una tarjeta lo escribe cualquiera con acceso al tablero,
    /// así que un esquema de otra app no puede llegar a `openURL`. Es el mismo guard que el
    /// `openUrl` compartido de `core/common` (O5-P0-3), que desde Swift no se ve — el framework
    /// no exporta `core/common`.
    private var cardLinkURL: URL? {
        guard let link = CardReferenceKt.cardLinkOf(card: card),
              let url = URL(string: link),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else { return nil }
        return url
    }

    /// El título con la marca de enlace **dentro del texto**, y esa marca es pulsable.
    ///
    /// Como icono aparte al lado del ⋯ reservaba una columna para todo el alto del título: cuatro
    /// líneas de título perdían tres líneas de ancho por un icono que ocupa una. En línea no
    /// reserva nada.
    ///
    /// Por qué no el símbolo SF que usa Android: en SwiftUI un `Text(Image(...))` no admite acción,
    /// y `AttributedString` —que sí admite `.link` por tramos— no sabe pintar símbolos SF. La marca
    /// tiene que ser un **carácter** para poder ser botón sin salirse del flujo del texto.
    ///
    /// Y por eso NO es el 🔗: un emoji no admite tinte, así que se saltaba el azul con el que iOS
    /// dice «esto se toca» y quedaba de adorno. Probado en el simulador (2026-08-13): `\u{FE0E}`
    /// —el selector de presentación de texto— **no** funciona sobre el 🔗 (U+1F517), que sigue
    /// saliendo en color; sí funciona sobre ⛓ y no hace falta en ⚭ (U+26AD), que no es emoji. Se
    /// usa ⚭ porque son dos anillos entrelazados, que es lo más parecido al icono de Android; ⛓ es
    /// una cadena vertical y a este tamaño queda sucia.
    ///
    /// Al ser un carácter de texto normal **hereda el azul del enlace**, y con eso basta: en iOS el
    /// azul ya es la señal de «esto se toca», que es justo lo que le faltaba al emoji. Se probó
    /// también con un `backgroundColor` tonal, como la pastilla de Android, y se descartó: parecía
    /// texto resaltado más que un control, y con varias tarjetas de enlace seguidas ensuciaba la
    /// columna. Por eso la marca no es igual en las dos plataformas.
    ///
    /// Pega: VoiceOver lo lee por su nombre Unicode.
    private var cardTitleText: AttributedString {
        let title = AttributedString(CardReferenceKt.displayTitleOf(card: card))
        guard let url = cardLinkURL else { return title }

        var mark = AttributedString("⚭")
        mark.link = url

        // Espacio que no parte (U+00A0): con uno normal, un título de una sola palabra larga bajaba
        // entero a la segunda línea y dejaba la marca sola arriba.
        return mark + AttributedString("\u{00A0}") + title
    }

    let card: Card
    let boardColor: String
    let boardId: Int32
    let authHeader: String
    let serverUrl: String
    let showImages: Bool
    let onTap: () -> Void
    let onAction: (CardMenuAction) -> Void

    // Get image attachments for preview
    private var imageAttachments: [Attachment] {
        guard let attachments = card.attachments else { return [] }
        return AttachmentUtils.getPreviewImages(Array(attachments), maxCount: 3)
    }

    private var hasImages: Bool {
        !imageAttachments.isEmpty
    }

    private var shouldShowImagePreview: Bool {
        showImages && hasImages && boardId != 0
    }

    // Per-card colour (Deck 1.18.0+). Kept in sync with the Android `CardItem`.
    private static let colorTintAlpha: Double = 0.10
    private static let colorStripWidth: CGFloat = 8

    private var cardColor: Color? {
        guard let hex = card.color, !hex.isEmpty else { return nil }
        return Color(hex: hex)
    }

    var body: some View {
        // NOTE: Using onTapGesture instead of Button to avoid expanded touch
        // targets conflicting with .draggable() gesture recognizers, which caused
        // long-pressing cards above the image card to drag the image card instead.
        VStack(alignment: .leading, spacing: 0) {
            // Image preview section
            if shouldShowImagePreview {
                imagePreviewSection
            }

            // Card content
            VStack(alignment: .leading, spacing: 6) {
                // Title row with menu
                HStack(alignment: .top) {
                    // Si el título es sólo una URL y el servidor ha resuelto el enlace, se enseña
                    // el título de la página — como la web. Lo que se edita sigue siendo el título
                    // de verdad; esto es sólo lo que se pinta. El 🔗 delante abre el enlace.
                    Text(cardTitleText)
                        .font(.subheadline)
                        .fontWeight(.medium)
                        // Mismo tope que Android: el título resuelto de una web puede ser larguísimo
                        // y se comería la columna. El completo está en el detalle.
                        .lineLimit(4)
                        .foregroundStyle(card.archived ? .secondary : .primary)
                        .multilineTextAlignment(.leading)

                    Spacer()

                    cardMenu
                }

                // Tarjeta hecha: check verde + cuándo se hizo. Va ANTES de las etiquetas, igual
                // que en Android (`CardIndicators.kt`), y con el mismo verde. `done` es un
                // ISO-8601, no un booleano: hecha = no vacío.
                if let done = card.done, !done.isEmpty {
                    HStack(spacing: 4) {
                        Image(systemName: "checkmark.circle")
                        Text(DateUtils.formatDueDate(done))
                    }
                    .font(.caption2)
                    .fontWeight(.medium)
                    .foregroundStyle(Color(red: 0.30, green: 0.69, blue: 0.31))
                }

                // Labels - FlowLayout like Android
                if let labels = card.labels, !labels.isEmpty {
                    CardFlowLayout(spacing: 4) {
                        ForEach(Array(labels), id: \.id) { label in
                            LabelBadgeView(label: label)
                        }
                    }
                }

                // Footer row: due date, attachments, description, comments, spacer, avatars
                HStack(spacing: 8) {
                    // Fecha de vencimiento. Va la PRIMERA, como en la web y como en Android
                    // (`CardIndicators.kt`), y se oculta si la tarjeta está hecha — mismo criterio
                    // que allí. `done` es un ISO-8601, no un booleano: hecha = no vacío.
                    if card.done?.isEmpty != false, let dueDate = card.duedate, !dueDate.isEmpty {
                        dueDateBadge(dueDate: dueDate)
                    }

                    // Attachments count
                    if let attachmentCount = card.attachmentCount?.int32Value, attachmentCount > 0 {
                        HStack(spacing: 2) {
                            Image(systemName: "paperclip")
                            Text("\(attachmentCount)")
                        }
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    }

                    // Description indicator (icon only, no text)
                    if let description = card.description_, !description.isEmpty {
                        Image(systemName: "text.alignleft")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }

                    // Contador «3/5» de la lista de tareas de la descripción, igual que la web.
                    // El parser es el mismo que usa Android (`core/model`), así que las dos
                    // plataformas cuentan exactamente lo mismo.
                    if let checklist = CardChecklistKt.checklistProgressOf(description: card.description_) {
                        HStack(spacing: 2) {
                            Image(systemName: checklist.isComplete ? "checkmark.square" : "checklist")
                            Text("\(checklist.done)/\(checklist.total)")
                        }
                        .font(.caption2)
                        .foregroundStyle(checklist.isComplete ? Color.green : Color.secondary)
                    }

                    // Comments count
                    if card.commentsCount > 0 {
                        HStack(spacing: 2) {
                            Image(systemName: "bubble.left")
                            Text("\(card.commentsCount)")
                        }
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    }

                    Spacer()

                    // Assigned users avatars
                    if let assignedUsers = card.assignedUsers, !assignedUsers.isEmpty {
                        let usersArray = Array(assignedUsers)
                        HStack(spacing: -6) {
                            ForEach(Array(usersArray.prefix(3)), id: \.participant.uid) { assignment in
                                UserAvatarView(user: assignment.participant, size: 22)
                            }
                            if usersArray.count > 3 {
                                Text("+\(usersArray.count - 3)")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }
            }
            .padding(14)
        }
        // Cristal de Mist. El color propio de la tarjeta pasa de ser una franja lateral a teñir la
        // superficie entera y el borde, como en el lienzo: la franja competía con el cuadrado de
        // color del tablero y a 4 pt casi no se veía.
        .background {
            let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
            let mist = MistScheme.current(colorScheme)
            shape
                .fill(.ultraThinMaterial)
                .overlay { shape.fill(mist.cardTint) }
                .overlay {
                    if let colour = cardColor {
                        shape.fill(colour.opacity(mist.isDark ? 0.22 : 0.16))
                    }
                }
        }
        .overlay {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .strokeBorder(cardColor?.opacity(0.45) ?? MistScheme.current(colorScheme).cardRim,
                              lineWidth: 0.5)
        }
        .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .shadow(color: MistScheme.current(colorScheme).shadows[0].color,
                radius: 10, y: 6)
        .contentShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .onTapGesture { onTap() }
    }

    // MARK: - Image Preview Section

    private var imagePreviewSection: some View {
        let imageHeight: CGFloat = 90
        let cornerRadius: CGFloat = 11 // Slightly less than card's 12 to account for border

        return HStack(spacing: 2) {
            ForEach(imageAttachments, id: \.id) { attachment in
                let imageUrl = AttachmentUtils.buildAttachmentPreviewUrl(
                    serverUrl: serverUrl,
                    boardId: boardId,
                    stackId: card.stackId,
                    cardId: card.id,
                    attachmentId: attachment.id,
                    attachment: attachment,
                    width: imageAttachments.count == 1 ? 1024 : (imageAttachments.count == 2 ? 512 : 340),
                    height: 0
                )

                ZStack {
                    // Placeholder background
                    Color(.systemGray5)

                    AuthenticatedAsyncImage(
                        url: imageUrl,
                        authHeader: authHeader,
                        contentMode: .fill,
                        showLoadingIndicator: false,
                        showErrorIcon: false
                    )
                }
                .frame(maxWidth: .infinity)
                .frame(height: imageHeight)
            }
        }
        .frame(height: imageHeight)
        .clipShape(UnevenRoundedRectangle(topLeadingRadius: cornerRadius, topTrailingRadius: cornerRadius))
    }

    private var cardMenu: some View {
        Menu {
            Button {
                onAction(.viewDetails)
            } label: {
                Label("Card details", systemImage: "doc.text")
            }

            Button {
                onAction(.editTitle)
            } label: {
                Label("Edit title", systemImage: "pencil")
            }

            // Assign/Unassign self
            if isCurrentUserAssigned {
                Button {
                    onAction(.unassignSelf)
                } label: {
                    Label("Unassign from me", systemImage: "person.badge.minus")
                }
            } else {
                Button {
                    onAction(.assignSelf)
                } label: {
                    Label("Assign to me", systemImage: "person.badge.plus")
                }
            }

            Button {
                onAction(.toggleDone)
            } label: {
                Label(
                    card.done?.isEmpty == false ? "Mark as not done" : "Mark as done",
                    systemImage: card.done?.isEmpty == false ? "xmark.circle" : "checkmark.circle"
                )
            }

            Divider()

            Button {
                onAction(.moveCopy)
            } label: {
                Label("Move/copy card", systemImage: "rectangle.portrait.and.arrow.right")
            }

            if card.archived {
                Button {
                    onAction(.unarchive)
                } label: {
                    Label("Unarchive card", systemImage: "tray.and.arrow.up")
                }
            } else {
                Button {
                    onAction(.archive)
                } label: {
                    Label("Archive card", systemImage: "archivebox")
                }
            }

            Button(role: .destructive) {
                onAction(.delete)
            } label: {
                Label("Delete card", systemImage: "trash")
            }
        } label: {
            Image(systemName: "ellipsis")
                .font(.caption)
                .foregroundStyle(.secondary)
                .frame(width: 24, height: 24)
        }
        .accessibilityIdentifier("card_menu_\(card.id)")
    }

    /// Check if current user is assigned to this card
    private var isCurrentUserAssigned: Bool {
        guard let assignedUsers = card.assignedUsers else { return false }
        let currentUserId = KoinIOSHelperKt.koinHelper.getSessionInfo().username
        return assignedUsers.contains { $0.participant.uid == currentUserId }
    }

    /// QA 2026-08-12: vencida, esto era una **cápsula roja rellena con el texto en blanco**,
    /// mientras que Android y la web ponen sólo el texto en rojo. Se alinea con esos dos: la web
    /// es el árbitro y ahí no hay pastilla, sólo el icono y la fecha en rojo.
    private func dueDateBadge(dueDate: String) -> some View {
        let isOverdue = isDueDateOverdue(dueDate)
        return HStack(spacing: 2) {
            Image(systemName: "calendar")
            Text(formatDueDate(dueDate))
        }
        .font(.caption2)
        .fontWeight(isOverdue ? .medium : .regular)
        .foregroundStyle(isOverdue ? Color.red : Color.secondary)
    }

    private func isDueDateOverdue(_ dueDate: String) -> Bool {
        DateUtils.isOverdue(dueDate)
    }

    /// Mismo formato que Android (`feature.deck.utils.DateUtils.formatDueDate`): si vence hoy,
    /// sólo la hora (`14:30`); cualquier otro día, `dd/MM`. Antes esto devolvía los 10 primeros
    /// caracteres del ISO (`2026-06-23`), que no es lo que pinta la otra plataforma.
    private func formatDueDate(_ dueDate: String) -> String {
        DateUtils.formatDueDate(dueDate)
    }
}


// MARK: - Supporting Views

struct LabelBadgeView: View {
    let label: ComposeApp.Label

    var body: some View {
        Text(label.title)
            .font(.caption2)
            .fontWeight(.medium)
            .foregroundStyle(.white)
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(
                Capsule().fill(Color(hex: label.color))
            )
    }
}

struct UserAvatarView: View {
    let user: Owner
    var size: CGFloat = 28

    var body: some View {
        ZStack {
            Circle()
                .fill(Color(hex: stringToColor(user.uid)))

            // Misma inicial que Android: si no hay nombre visible, la del `uid` — antes salía «?».
            Text(UserColorsKt.userInitial(displayName: user.displayname, uid: user.uid))
                .font(.system(size: size * 0.45, weight: .semibold))
                .foregroundStyle(.white)
        }
        .frame(width: size, height: size)
        .overlay(
            Circle()
                .stroke(Color(.systemBackground), lineWidth: 2)
        )
    }

    /// QA 2026-08-12. Esto usaba `string.hashValue` con su propia paleta de 8 colores, y tenía dos
    /// problemas: no coincidía con la de Android **y**, peor, en Swift `hashValue` va con una
    /// **semilla aleatoria por proceso**, así que el color de una persona cambiaba en cada arranque
    /// de la app. Un color que cambia no identifica a nadie.
    ///
    /// Ahora lo calcula `UserColorsKt.userColorHex` (`core/model`), que es la misma función que usa
    /// Android: misma paleta, mismo hash, mismo color para la misma persona en las dos plataformas.
    private func stringToColor(_ string: String) -> String {
        UserColorsKt.userColorHex(uid: string)
    }
}

struct StatusBadge: View {
    let text: String
    let color: Color

    var body: some View {
        Text(text)
            .font(.caption2)
            .fontWeight(.medium)
            .foregroundStyle(color)
            .padding(.horizontal, 6)
            .padding(.vertical, 2)
            .background(
                RoundedRectangle(cornerRadius: 4)
                    .fill(color.opacity(0.15))
            )
    }
}

// MARK: - Card Flow Layout (for wrapping labels)

struct CardFlowLayout: Layout {
    var spacing: CGFloat = 4

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let result = flowResult(in: proposal.width ?? 0, subviews: subviews)
        return result.size
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let result = flowResult(in: bounds.width, subviews: subviews)
        for (index, subview) in subviews.enumerated() {
            subview.place(
                at: CGPoint(x: bounds.minX + result.positions[index].x,
                           y: bounds.minY + result.positions[index].y),
                proposal: .unspecified
            )
        }
    }

    private func flowResult(in maxWidth: CGFloat, subviews: Subviews) -> (size: CGSize, positions: [CGPoint]) {
        var positions: [CGPoint] = []
        var x: CGFloat = 0
        var y: CGFloat = 0
        var rowHeight: CGFloat = 0
        var maxX: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x + size.width > maxWidth && x > 0 {
                x = 0
                y += rowHeight + spacing
                rowHeight = 0
            }
            positions.append(CGPoint(x: x, y: y))
            rowHeight = max(rowHeight, size.height)
            x += size.width + spacing
            maxX = max(maxX, x)
        }

        return (CGSize(width: maxX, height: y + rowHeight), positions)
    }
}

// MARK: - Add Stack Sheet

struct AddStackSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var title = ""

    let onCreate: (String) -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section("List name") {
                    TextField("Enter list name", text: $title)
                }
            }
            .navigationTitle("New list")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Create") {
                        onCreate(title)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

// MARK: - Add Card Sheet

struct AddCardSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var title = ""
    @State private var description = ""

    let onCreate: (String, String) -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section("Card Title") {
                    TextField("Enter card title", text: $title)
                        .onChange(of: title) { _, newValue in
                            if newValue.count > 255 {
                                title = String(newValue.prefix(255))
                            }
                        }
                    Text("\(title.count)/255")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                }

                Section("Description (Optional)") {
                    TextEditor(text: $description)
                        .frame(minHeight: 100)
                }
            }
            .navigationTitle("New Card")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Create") {
                        onCreate(title, description)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

// MARK: - Edit Card Title Sheet

struct EditCardTitleSheet: View {
    @Environment(\.dismiss) private var dismiss
    let card: Card
    let onSave: (String) -> Void

    @State private var title: String

    init(card: Card, onSave: @escaping (String) -> Void) {
        self.card = card
        self.onSave = onSave
        _title = State(initialValue: card.title)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Card Title") {
                    TextField("Enter card title", text: $title)
                        .onChange(of: title) { _, newValue in
                            if newValue.count > 255 {
                                title = String(newValue.prefix(255))
                            }
                        }
                    Text("\(title.count)/255")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                }
            }
            .navigationTitle("Edit Card")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(title)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

// MARK: - Rename Stack Sheet

struct RenameStackSheet: View {
    @Environment(\.dismiss) private var dismiss
    let stack: Stack
    let onSave: (String) -> Void

    @State private var title: String

    init(stack: Stack, onSave: @escaping (String) -> Void) {
        self.stack = stack
        self.onSave = onSave
        _title = State(initialValue: stack.title)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("List name") {
                    TextField("Enter list name", text: $title)
                }
            }
            .navigationTitle("Rename list")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(title)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

// MARK: - Reorder Cards Sheet

struct ReorderCardsSheet: View {
    @Environment(\.dismiss) private var dismiss
    let stack: Stack
    /// IOS-7: el orden FINAL completo, en una sola llamada. Antes era `(Card, Int32) -> Void`
    /// disparado una vez por carta movida, y cada una abría su propia corrutina.
    let onReorder: ([Int32]) -> Void

    @State private var cards: [Card]
    @State private var hasChanges = false

    init(stack: Stack, onReorder: @escaping ([Int32]) -> Void) {
        self.stack = stack
        self.onReorder = onReorder
        _cards = State(initialValue: Array(stack.cards))
    }

    var body: some View {
        NavigationStack {
            List {
                ForEach(cards, id: \.id) { card in
                    HStack {
                        Image(systemName: "line.3.horizontal")
                            .foregroundStyle(.secondary)

                        VStack(alignment: .leading, spacing: 2) {
                            Text(card.title)
                                .font(.body)
                                .lineLimit(2)

                            if card.done?.isEmpty == false {
                                Text("Done")
                                    .font(.caption)
                                    .foregroundStyle(.green)
                            }
                        }

                        Spacer()
                    }
                    .padding(.vertical, 4)
                }
                .onMove { from, to in
                    cards.move(fromOffsets: from, toOffset: to)
                    hasChanges = true
                }
            }
            .environment(\.editMode, .constant(.active))
            .navigationTitle("Reorder Cards")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        saveReorderedCards()
                        dismiss()
                    }
                    .disabled(!hasChanges)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private func saveReorderedCards() {
        // IOS-7: una sola llamada con el orden final. Antes se emitía una por carta movida y las
        // N corrutinas resultantes se pisaban en Room, cada una re-numerando el stack entero.
        onReorder(cards.map { $0.id })
    }
}

// MARK: - Reorder Stacks Sheet

struct ReorderStacksSheet: View {
    @Environment(\.dismiss) private var dismiss
    let initialStacks: [Stack]
    let onSave: ([Stack]) -> Void

    @State private var stacks: [Stack]
    @State private var hasChanges = false

    init(stacks: [Stack], onSave: @escaping ([Stack]) -> Void) {
        self.initialStacks = stacks
        self.onSave = onSave
        _stacks = State(initialValue: stacks)
    }

    var body: some View {
        NavigationStack {
            List {
                ForEach(stacks, id: \.id) { stack in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(stack.title)
                                .font(.body)

                            Text(countOf(stack.cards.count, "card"))
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }

                        Spacer()
                    }
                    .padding(.vertical, 4)
                }
                .onMove { from, to in
                    stacks.move(fromOffsets: from, toOffset: to)
                    hasChanges = true
                }
            }
            .environment(\.editMode, .constant(.active))
            .navigationTitle("Reorder lists")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(stacks)
                        dismiss()
                    }
                    .disabled(!hasChanges)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

// MARK: - Filter Panel View

struct FilterPanelView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var viewModel: BoardWorkspaceViewModelWrapper

    var body: some View {
        NavigationStack {
            List {
                // Status filter
                Section("Status") {
                    ForEach(CardFilterStatusOption.allCases, id: \.self) { status in
                        Button {
                            viewModel.setStatusFilter(status)
                        } label: {
                            HStack {
                                Text(status.displayName)
                                    .foregroundStyle(.primary)
                                Spacer()
                                if viewModel.filterByStatus == status {
                                    Image(systemName: "checkmark")
                                        .foregroundStyle(.tint)
                                }
                            }
                        }
                    }
                }

                // Labels filter (if board has labels)
                if !viewModel.availableLabels.isEmpty {
                    Section("Labels") {
                        ForEach(viewModel.availableLabels, id: \.id) { label in
                            Button {
                                viewModel.toggleTagFilter(label)
                            } label: {
                                HStack {
                                    Circle()
                                        .fill(Color(hex: label.color))
                                        .frame(width: 12, height: 12)
                                    Text(label.title)
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    if viewModel.filterByTags.contains(where: { $0.id == label.id }) {
                                        Image(systemName: "checkmark")
                                            .foregroundStyle(.tint)
                                    }
                                }
                            }
                        }
                    }
                }

                // Clear filters
                if viewModel.hasActiveFilters {
                    Section {
                        Button(role: .destructive) {
                            viewModel.clearAllFilters()
                        } label: {
                            HStack {
                                Spacer()
                                Text("Clear All Filters")
                                Spacer()
                            }
                        }
                    }
                }
            }
            .navigationTitle("Filters")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

// MARK: - Move/Copy Card Sheet

struct MoveCopyCardSheet: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var boardsListViewModel = BoardListViewModelWrapper()

    let card: Card
    let currentBoardId: Int32
    let currentStackId: Int32
    let viewModel: BoardWorkspaceViewModelWrapper
    let onDismiss: () -> Void

    @State private var selectedBoard: Board?
    @State private var availableStacks: [Stack] = []
    @State private var selectedStack: Stack?
    @State private var isLoadingStacks = false
    /// IOS-41: la carga de listas en vuelo, para poder cancelarla al cambiar de tablero.
    @State private var stacksTask: Task<Void, Never>?

    var body: some View {
        NavigationStack {
            Form {
                // Board selection
                Section("Select a board") {
                    if boardsListViewModel.isLoading {
                        HStack {
                            Spacer()
                            ProgressView()
                            Spacer()
                        }
                    } else {
                        ForEach(boardsListViewModel.boards, id: \.id) { board in
                            Button {
                                selectBoard(board)
                            } label: {
                                HStack {
                                    Circle()
                                        .fill(Color(hex: board.color))
                                        .frame(width: 12, height: 12)
                                    Text(board.title)
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    if selectedBoard?.id == board.id {
                                        Image(systemName: "checkmark")
                                            .foregroundStyle(.tint)
                                    }
                                }
                            }
                        }
                    }
                }

                // Stack selection
                Section("Select a list") {
                    if selectedBoard == nil {
                        Text("Select a board first")
                            .foregroundStyle(.secondary)
                    } else if isLoadingStacks {
                        HStack {
                            Spacer()
                            ProgressView()
                            Spacer()
                        }
                    } else if availableStacks.isEmpty {
                        Text("No lists available")
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(availableStacks, id: \.id) { stack in
                            Button {
                                selectedStack = stack
                            } label: {
                                HStack {
                                    VStack(alignment: .leading) {
                                        Text(stack.title)
                                            .foregroundStyle(.primary)
                                        if !stack.cards.isEmpty {
                                            Text(countOf(stack.cards.count, "card"))
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }
                                    }
                                    Spacer()
                                    if selectedStack?.id == stack.id {
                                        Image(systemName: "checkmark")
                                            .foregroundStyle(.tint)
                                    }
                                }
                            }
                            .accessibilityIdentifier("move_copy_stack_\(stack.title)")
                        }
                    }
                }

                // Action buttons
                Section {
                    HStack(spacing: 12) {
                        Button {
                            moveCard()
                        } label: {
                            Text("Move")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.bordered)
                        .disabled(selectedBoard == nil || selectedStack == nil)

                        Button {
                            copyCard()
                        } label: {
                            Text("Copy")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.bordered)
                        .disabled(selectedBoard == nil || selectedStack == nil)
                    }
                    .listRowBackground(Color.clear)
                }
            }
            .navigationTitle("Move/copy card")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        onDismiss()
                    }
                }
            }
        }
        .presentationDetents([.large])
        .onAppear {
            // Pre-select current board once boards are loaded
            if let currentBoard = boardsListViewModel.boards.first(where: { $0.id == currentBoardId }) {
                selectBoard(currentBoard)
            }
        }
        .onChange(of: boardsListViewModel.boards) { _, newBoards in
            // Pre-select current board when boards finish loading
            if selectedBoard == nil, let currentBoard = newBoards.first(where: { $0.id == currentBoardId }) {
                selectBoard(currentBoard)
            }
        }
    }

    /// IOS-41: cargar las listas de un tablero es asíncrono, y aquí se puede reentrar.
    ///
    /// Tocabas el tablero A, cambiabas de idea y tocabas el B: dos `Task` en vuelo. Si la respuesta
    /// de A llegaba la última, sobrescribía `availableStacks` con **las listas de A** mientras la
    /// pantalla decía B. Elegías una, dabas a "Move", y la tarjeta se iba a un tablero distinto del
    /// que estabas viendo. Además `availableStacks` no se vaciaba al cambiar, así que durante la
    /// carga seguían ofreciéndose las listas del tablero anterior.
    ///
    /// Patrón "Job + guarda de vigencia" (S5): se cancela la carga anterior, se limpia lo que ya no
    /// vale, y el resultado sólo se escribe si sigue siendo el del tablero seleccionado.
    private func selectBoard(_ board: Board) {
        stacksTask?.cancel()
        selectedBoard = board
        selectedStack = nil
        availableStacks = []
        isLoadingStacks = true

        stacksTask = Task {
            let stacks = await viewModel.getStacksForBoard(boardId: board.id)
            guard !Task.isCancelled, selectedBoard?.id == board.id else { return }
            availableStacks = stacks
            isLoadingStacks = false
        }
    }

    /// Última comprobación antes de tocar nada: que la lista elegida sea de verdad de ese tablero.
    /// La guarda de arriba ya debería bastar, pero esto es una operación que mueve datos del
    /// usuario a otro sitio y no cuesta nada asegurarlo.
    private func resolvedTarget() -> (board: Board, stack: Stack)? {
        guard let board = selectedBoard, let stack = selectedStack else { return nil }
        guard stack.boardId == board.id else { return nil }
        return (board, stack)
    }

    private func moveCard() {
        guard let target = resolvedTarget() else { return }
        viewModel.moveCardToBoard(
            card: card,
            sourceBoardId: currentBoardId,
            sourceStackId: currentStackId,
            targetBoardId: target.board.id,
            targetStackId: target.stack.id
        )
        onDismiss()
    }

    private func copyCard() {
        guard let target = resolvedTarget() else { return }
        viewModel.copyCardToBoard(
            card: card,
            targetBoardId: target.board.id,
            targetStackId: target.stack.id
        )
        onDismiss()
    }
}

// MARK: - Enums

enum CardMenuAction {
    case viewDetails
    case editTitle
    case toggleDone
    case archive
    case unarchive
    case delete
    case assignSelf
    case unassignSelf
    case moveCopy
}

enum StackMenuAction {
    case rename
    case reorderCards
    case archiveAll
    case delete
}

enum CardFilterStatusOption: String, CaseIterable {
    case all = "ALL"
    case active = "ACTIVE"
    case completed = "COMPLETED"
    case archived = "ARCHIVED"

    var displayName: String {
        switch self {
        case .all: return "All Cards"
        case .active: return "Active"
        case .completed: return "Completed"
        case .archived: return "Archived"
        }
    }
}

// MARK: - ViewModel Wrapper

@MainActor
class BoardWorkspaceViewModelWrapper: ObservableObject {
    @Published private(set) var uiState: BoardUiState
    @Published private(set) var pendingSyncCount: Int = 0
    @Published private(set) var pendingSyncItems: [PendingSyncOperation] = []
    @Published var error: String?

    private let viewModel: BoardContentViewModel
    private let boardId: Int32
    private var uiStateCancellable: Cancellable?
    private var syncCountCancellable: Cancellable?
    private var syncItemsCancellable: Cancellable?
    private var refreshingCancellable: Cancellable?

    // Session info for authenticated image loading
    // These are computed properties to always get fresh values after login
    var authHeader: String {
        KoinIOSHelperKt.koinHelper.getSessionInfo().authHeader
    }
    var serverUrl: String {
        KoinIOSHelperKt.koinHelper.getSessionInfo().baseUrl
    }

    // Computed properties from uiState
    var stacks: [Stack] { Array(uiState.stacks) }
    var board: Board? { uiState.board }
    var isLoading: Bool { uiState.isLoading }
    var showArchivedCards: Bool { uiState.showArchivedCards }
    var showCardCoverImages: Bool { uiState.showCardCoverImages }
    var isCompactMode: Bool { uiState.isCompactMode }
    var hasActiveFilters: Bool { uiState.hasActiveFilters }
    /// Buscador dentro del tablero (filtra columnas y tarjetas).
    var boardSearchQuery: String { uiState.boardSearchQuery }
    var filterByTags: Set<ComposeApp.Label> { uiState.filterByTags }
    var filterByStatus: CardFilterStatusOption {
        switch uiState.filterByStatus {
        case .all: return .all
        case .active: return .active
        case .completed: return .completed
        case .archived: return .archived
        default: return .all
        }
    }

    var availableLabels: [ComposeApp.Label] {
        board?.labels.compactMap { $0 } ?? []
    }

    var availableUsers: [Owner] {
        board?.users.compactMap { $0 } ?? []
    }

    init(boardId: Int32) {
        self.boardId = boardId
        self.uiState = BoardUiState(
            board: nil,
            stacks: [],
            allStacks: [],
            isLoading: true,
            error: nil,
            showArchivedCards: false,
            showCardCoverImages: true,
            isCompactMode: false,
            filterByTags: Set(),
            filterByUsers: Set(),
            filterByStatus: .all,
            filterByDueDate: .all,
            // Los valores por defecto de Kotlin no llegan a Obj-C: cada campo nuevo de
            // `BoardUiState` hay que añadirlo aquí a mano o iOS deja de compilar. Y en el MISMO
            // ORDEN que el `data class`: Swift no acepta reordenar los argumentos.
            hasActiveFilters: false,
            boardSearchQuery: "",
            activeFiltersCount: 0,
            initialLoadComplete: false,
            stacksReady: false
        )
        self.viewModel = KoinHelper.shared.getBoardContentViewModel()

        observeState()
        viewModel.loadBoard(boardId: boardId)
    }

    private func observeState() {
        let uiStateWrapper = KoinIOSHelperKt.koinHelper.observeBoardContentUiState()
        uiStateCancellable = uiStateWrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.uiState = state
                if let errorMessage = state.error {
                    // Don't show network/offline errors as alerts - handled via pending sync
                    if !NetworkErrorUtils.isNetworkError(errorMessage) {
                        self?.error = errorMessage
                    }
                }
            }
        }

        let syncCountWrapper = KoinIOSHelperKt.koinHelper.observeBoardContentPendingSyncCount()
        syncCountCancellable = syncCountWrapper.watch { [weak self] count in
            Task { @MainActor in
                self?.pendingSyncCount = count.intValue
            }
        }

        refreshingCancellable = FlowWrapper<KotlinBoolean>(flow: viewModel.isRefreshing).watch { [weak self] value in
            Task { @MainActor in
                self?.isRefreshingNow = value.boolValue
            }
        }

        let syncItemsWrapper = KoinIOSHelperKt.koinHelper.observePendingSyncItems()
        syncItemsCancellable = syncItemsWrapper.watch { [weak self] items in
            Task { @MainActor in
                self?.pendingSyncItems = (items as? [PendingSyncOperation]) ?? []
            }
        }
    }

    // MARK: - Stack Actions

    func createStack(title: String) {
        viewModel.createStack(title: title)
    }

    func deleteStack(stackId: Int32) {
        viewModel.deleteStack(stackId: stackId)
    }

    func archiveAllCardsInStack(stackId: Int32) {
        viewModel.archiveAllCardsInStack(stackId: stackId)
    }

    func renameStack(stackId: Int32, newTitle: String) {
        viewModel.renameStack(stackId: stackId, newTitle: newTitle)
    }

    func reorderStacks(_ reorderedStacks: [Stack]) {
        viewModel.reorderStacks(reorderedStacks: reorderedStacks)
    }

    // MARK: - Card Actions

    func createCard(stackId: Int32, title: String, description: String) {
        viewModel.createCard(stackId: stackId, title: title, description: description)
    }

    func deleteCard(cardId: Int32, stackId: Int32) {
        viewModel.deleteCard(cardId: cardId, stackId: stackId)
    }

    func updateCardTitle(card: Card, newTitle: String) {
        viewModel.updateCardTitle(card: card, newTitle: newTitle)
    }

    func toggleCardDone(cardId: Int32, stackId: Int32, isDone: Bool) {
        viewModel.toggleCardDone(cardId: cardId, stackId: stackId, currentlyDone: isDone)
    }

    func archiveCard(cardId: Int32, stackId: Int32) {
        viewModel.archiveCard(cardId: cardId, stackId: stackId)
    }

    func unarchiveCard(cardId: Int32, stackId: Int32) {
        viewModel.unarchiveCard(cardId: cardId, stackId: stackId)
    }

    func assignCurrentUserToCard(cardId: Int32, stackId: Int32) {
        viewModel.assignCurrentUserToCard(cardId: cardId, stackId: stackId)
    }

    func unassignCurrentUserFromCard(cardId: Int32, stackId: Int32) {
        viewModel.unassignCurrentUserFromCard(cardId: cardId, stackId: stackId)
    }

    func moveCardToBoard(card: Card, sourceBoardId: Int32, sourceStackId: Int32, targetBoardId: Int32, targetStackId: Int32) {
        viewModel.moveCardToBoard(
            card: card,
            sourceBoardId: sourceBoardId,
            sourceStackId: sourceStackId,
            targetBoardId: targetBoardId,
            targetStackId: targetStackId
        )
    }

    /// Reorder a card within its stack (same stack move)
    /// IOS-7: el reorden va en bloque y secuencial en el ViewModel compartido.
    func reorderCardsInStack(stackId: Int32, orderedCardIds: [Int32]) {
        KoinIOSHelperKt.koinHelper.deckReorderCardsInStack(
            stackId: stackId,
            orderedCardIds: orderedCardIds.map { KotlinInt(value: $0) }
        )
    }

    /// Move a card from one stack to another or reorder within same stack (drag & drop)
    func moveCardToStack(cardId: Int32, fromStackId: Int32, toStackId: Int32, atIndex: Int32) {
        // Find the card in the source stack
        guard let sourceStack = stacks.first(where: { $0.id == fromStackId }),
              let card = sourceStack.cards.first(where: { $0.id == cardId }) else {
            return
        }

        viewModel.moveCard(
            card: card,
            fromStackId: fromStackId,
            toStackId: toStackId,
            newIndex: atIndex
        )
    }

    func copyCardToBoard(card: Card, targetBoardId: Int32, targetStackId: Int32) {
        // Note: Kotlin/Native exports this as "doCopyCardToBoard" because "copy" is a reserved prefix
        viewModel.doCopyCardToBoard(
            card: card,
            targetBoardId: targetBoardId,
            targetStackId: targetStackId
        )
    }

    func getStacksForBoard(boardId: Int32) async -> [Stack] {
        return await withCheckedContinuation { continuation in
            Task {
                do {
                    let stacks = try await viewModel.getStacksForBoard(boardId: boardId)
                    continuation.resume(returning: Array(stacks))
                } catch {
                    continuation.resume(returning: [])
                }
            }
        }
    }

    // MARK: - Display Options

    func toggleShowArchivedCards() {
        viewModel.toggleShowArchivedCards()
    }

    func toggleShowCardCoverImages() {
        viewModel.toggleShowCardCoverImages()
    }

    func toggleCompactMode() {
        viewModel.toggleCompactMode()
    }

    // MARK: - Filters

    func toggleTagFilter(_ label: ComposeApp.Label) {
        viewModel.toggleTagFilter(label: label)
    }

    func setStatusFilter(_ status: CardFilterStatusOption) {
        switch status {
        case .all:
            viewModel.setStatusFilter(status: .all)
        case .active:
            viewModel.setStatusFilter(status: .active)
        case .completed:
            viewModel.setStatusFilter(status: .completed)
        case .archived:
            viewModel.setStatusFilter(status: .archived)
        }
    }

    func clearAllFilters() {
        viewModel.clearAllFilters()
    }

    // MARK: - Image Loading

    /// Load images for cards in a stack (lazy loading)
    func loadImagesForStack(stackId: Int32) {
        viewModel.loadImagesForStack(stackId: stackId)
    }

    // MARK: - Sync

    func syncAll() {
        viewModel.syncAll()
    }

    func discardPendingOperation(_ operation: PendingSyncOperation) {
        KoinIOSHelperKt.koinHelper.discardPendingOperation(operation: operation)
    }

    // MARK: - Refresh

    /// IOS-22: refrescar el tablero era un no-op durante cinco minutos.
    ///
    /// Llamaba a `loadBoard(boardId:)`, que tiene dos frenos: se salta la llamada si ya está
    /// cargando **ese mismo** tablero, y por debajo respeta un TTL de 300 s. O sea que tirar para
    /// refrescar en el tablero que ya tienes abierto —que es el único sitio desde donde se puede
    /// hacer— no pedía nada al servidor: veías los mismos datos y ninguna señal de por qué.
    /// `syncCurrentBoard()` es la ruta que sí fuerza la recarga, y ya existía en el ViewModel.
    /// Buscador dentro del tablero. Cerrar la lupa limpia el texto (ver `BoardWorkspaceView`).
    func updateBoardSearchQuery(_ query: String) {
        viewModel.updateBoardSearchQuery(query: query)
    }

    func clearBoardSearch() {
        viewModel.clearBoardSearch()
    }

    func refreshBoard() {
        viewModel.syncCurrentBoard()
    }

    /// Pull-to-refresh de las columnas: `refresh()` del ViewModel (fuerza la red, trae también las
    /// archivadas si se ven y el título del tablero) y espera a su `isRefreshing` real, así el
    /// indicador no se va hasta que llegan los datos (ver `AwaitLoading.swift`).
    func refresh() async {
        viewModel.refresh()
        await awaitLoadingFinished { [weak self] in self?.isRefreshingNow ?? false }
    }

    /// Espejo de `BoardContentViewModel.isRefreshing`. Sin SKIE el `.value` de un `StateFlow` no
    /// llega a Swift, así que se observa con el mismo `FlowWrapper` que usa `KoinIOSHelper`.
    private var isRefreshingNow = false

    deinit {
        uiStateCancellable?.cancel()
        syncCountCancellable?.cancel()
        syncItemsCancellable?.cancel()
        refreshingCancellable?.cancel()
    }
}
