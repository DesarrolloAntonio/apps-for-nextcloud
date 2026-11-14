import SwiftUI
import ComposeApp

/// Sort options for articles
enum ArticleSortOption: String, CaseIterable {
    case newest = "Newest First"
    case oldest = "Oldest First"
}

/// Filter options for articles with display properties
enum ArticleFilterOption: String, CaseIterable {
    case all = "All"
    case unread = "Unread"
    case starred = "Starred"

    var symbol: String {
        switch self {
        case .all: return "tray.full"
        case .unread: return "envelope.badge"
        case .starred: return "star"
        }
    }

    var index: Int { Self.allCases.firstIndex(of: self) ?? 0 }

    /// Convert to NewsFilter for ViewModel
    var newsFilter: NewsFilter {
        switch self {
        case .all: return .all
        case .unread: return .unread
        case .starred: return .starred
        }
    }
}

// MARK: - Glass Segmented Filter Bar

struct GlassSegmentedFilterBar<TabItemView: View>: UIViewRepresentable {
    var size: CGSize
    var activeTint: Color = .primary
    var inactiveTint: Color = .primary.opacity(0.45)
    var barTint: Color = .gray.opacity(0.2)
    @Binding var activeFilter: ArticleFilterOption
    @ViewBuilder var tabItemView: (ArticleFilterOption) -> TabItemView

    func makeCoordinator() -> Coordinator { Coordinator(parent: self) }

    func makeUIView(context: Context) -> UISegmentedControl {
        let items = ArticleFilterOption.allCases.map(\.rawValue)
        let control = UISegmentedControl(items: items)
        control.selectedSegmentIndex = activeFilter.index

        for (index, filter) in ArticleFilterOption.allCases.enumerated() {
            let renderer = ImageRenderer(content: tabItemView(filter))
            renderer.scale = 2
            control.setImage(renderer.uiImage, forSegmentAt: index)
        }

        DispatchQueue.main.async {
            control.subviews.forEach { view in
                if view is UIImageView, view != control.subviews.last {
                    view.alpha = 0
                }
            }
        }

        control.selectedSegmentTintColor = UIColor(barTint)
        control.setTitleTextAttributes([.foregroundColor: UIColor(activeTint)], for: .selected)
        control.setTitleTextAttributes([.foregroundColor: UIColor(inactiveTint)], for: .normal)
        control.addTarget(context.coordinator, action: #selector(Coordinator.filterSelected(_:)), for: .valueChanged)
        return control
    }

    func updateUIView(_ uiView: UISegmentedControl, context: Context) {
        uiView.selectedSegmentIndex = activeFilter.index
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView: UISegmentedControl, context: Context) -> CGSize? {
        size
    }

    final class Coordinator: NSObject {
        var parent: GlassSegmentedFilterBar
        init(parent: GlassSegmentedFilterBar) { self.parent = parent }

        @objc func filterSelected(_ control: UISegmentedControl) {
            let newFilter = ArticleFilterOption.allCases[control.selectedSegmentIndex]
            // Defer state update to allow UIKit animation to complete
            DispatchQueue.main.async { [weak self] in
                self?.parent.activeFilter = newFilter
            }
        }
    }
}

/// Articles list view - displays news items from a feed, folder, or filter
struct NewsArticlesView: View {
    let feed: NewsFeed?
    let folder: NewsFolder?
    @ObservedObject var viewModel: NewsViewModelWrapper
    @Binding var selectedArticle: NewsItem?
    @State private var selectedFilter: ArticleFilterOption = .all
    @State private var sortOption: ArticleSortOption = .newest
    @State private var showMarkAllReadAlert = false
    @State private var displayedItems: [NewsItem] = []

    // Sticky filter: IDs captured when filter was applied (items stay visible until refresh)
    @State private var stickyUnreadIds: Set<Int64> = []
    @State private var stickyStarredIds: Set<Int64> = []

    // Mark-as-read tracking via per-row geometry (iOS 18 .onGeometryChange).
    // rowMinYs maps item id → minY in the List's named coord space.
    // A row with minY < 0 is cut by the top edge, so every row BEFORE it has scrolled off the top.
    // lastReadIndex is a monotonic high-water mark — only grows. Scroll UP never marks anything.
    @State private var markAsReadTimer: Timer? = nil
    @State private var isViewingDetail: Bool = false  // Pause tracking while in article detail
    @State private var rowMinYs: [Int64: CGFloat] = [:]
    @State private var lastReadIndex: Int = -1  // -1 sentinel = nothing marked yet
    // Ignore transient geometry reports right after a feed/folder change.
    // Without this, the scrollTo-top animation + the deferred Kotlin→Swift item
    // propagation can leave a stale high-water mark that the timer applies to
    // the wrong feed's items 1s later — marking the new feed's unreads in bulk.
    @State private var ignoreGeometryUntil: Date = .distantPast

    /// Para qué filtro se sembró ya el `sticky`.
    ///
    /// `.task(id:)` se ejecuta también **cada vez que la vista reaparece**, no sólo cuando cambia el
    /// id. Al volver del detalle volvía a sembrar el sticky con lo que estuviera sin leer EN ESE
    /// MOMENTO — o sea, sin el artículo que se acababa de leer— y por eso desaparecía de la lista.
    @State private var seededFilter: ArticleFilterOption?

    /// El chip se siembra desde el ViewModel una sola vez por vista (ver el `onAppear`).
    @State private var chipSeededFromViewModel = false

    // Scroll position management - ID for scrolling to top
    @Namespace private var topID

    /// Callback to navigate to a different feed (arrow navigation)
    var onFeedChange: ((NewsFeed) -> Void)?

    init(feed: NewsFeed? = nil, folder: NewsFolder? = nil, viewModel: NewsViewModelWrapper, selectedArticle: Binding<NewsItem?>, onFeedChange: ((NewsFeed) -> Void)? = nil) {
        self.feed = feed
        self.folder = folder
        self.viewModel = viewModel
        self._selectedArticle = selectedArticle
        self.onFeedChange = onFeedChange
    }

    var title: String {
        feed?.title ?? folder?.name ?? "Articles"
    }

    /// Human-readable scope for the "Mark all as read" confirmation. Tiene que decir la verdad:
    /// desde un feed marca ese feed, desde una carpeta marca esa carpeta (IOS-9), y solo la vista
    /// global marca todo.
    private var markAllReadScope: String {
        if let feed = feed {
            return "\"\(feed.title)\""
        } else if let folder = folder {
            return "\"\(folder.name)\""
        } else {
            return "all feeds"
        }
    }

    /// Folder name lookup: folderId → folder name (lowercased for sorting)
    private var folderNameMap: [Int64: String] {
        Dictionary(uniqueKeysWithValues: viewModel.folders.map { ($0.id, $0.name.lowercased()) })
    }

    /// Feeds with unread articles (plus the current feed so arrows stay enabled),
    /// sorted matching sidebar visual order:
    /// root feeds (no folder) first by title, then folder feeds grouped by folder NAME (alphabetical)
    private var sortedFeeds: [NewsFeed] {
        let nameMap = folderNameMap
        let currentFeedId = feed?.id
        return viewModel.feeds
            .filter { $0.unreadCount > 0 || $0.id == currentFeedId }
            .sorted {
                let aIsRoot = $0.folderId?.int64Value == nil || $0.folderId?.int64Value == 0
                let bIsRoot = $1.folderId?.int64Value == nil || $1.folderId?.int64Value == 0
                if aIsRoot != bIsRoot { return aIsRoot }
                let aFolderName = nameMap[$0.folderId?.int64Value ?? 0] ?? ""
                let bFolderName = nameMap[$1.folderId?.int64Value ?? 0] ?? ""
                if aFolderName != bFolderName { return aFolderName < bFolderName }
                return $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedAscending
            }
    }

    /// Previous feed (nil if current is first or not viewing a feed)
    private var previousFeed: NewsFeed? {
        guard let feed = feed else { return nil }
        let feeds = sortedFeeds
        guard let index = feeds.firstIndex(where: { $0.id == feed.id }), index > 0 else { return nil }
        return feeds[index - 1]
    }

    /// Next feed (nil if current is last or not viewing a feed)
    private var nextFeed: NewsFeed? {
        guard let feed = feed else { return nil }
        let feeds = sortedFeeds
        guard let index = feeds.firstIndex(where: { $0.id == feed.id }), index < feeds.count - 1 else { return nil }
        return feeds[index + 1]
    }

    /// Unread count computed from actual loaded items (reactive, updates on mark as read)
    private var currentUnreadCount: Int {
        viewModel.items.filter { $0.unread }.count
    }

    /// Compute filtered and sorted items (used for async update)
    /// Uses sticky IDs so items remain visible after being marked as read during scroll
    /// Pone el chip a lo que diga el ViewModel.
    ///
    /// Sólo asigna cuando difiere: el chip no escribe en el ViewModel (ver el `onChange` de
    /// `selectedFilter`), pero la guarda evita recomposiciones de más.
    /// El filtro del ViewModel, traducido al chip.
    private var filterFromViewModel: ArticleFilterOption {
        switch viewModel.uiState.currentFilter {
        case .unread: return .unread
        case .starred: return .starred
        default: return .all
        }
    }

    private func syncFilterChipFromViewModel() {
        let fromViewModel = filterFromViewModel
        if selectedFilter != fromViewModel {
            selectedFilter = fromViewModel
        }
    }

    /// Recalcula la lista, quedándose antes con lo que se está viendo sin leer.
    ///
    /// El `sticky` se sembraba SÓLO al cambiar de filtro, con los artículos que hubiera cargados en
    /// ese instante — y entrando con el filtro ya puesto (barra lateral «Unread») todavía no había
    /// ninguno, así que quedaba vacío. Resultado: al abrir un artículo se marcaba como leído y
    /// **desaparecía de la lista**, que se recolocaba bajo el dedo. Acumulando aquí, lo que se ha
    /// visto sin leer aguanta hasta el próximo refresh, que es lo que el sticky prometía.
    private func refreshDisplayedItems() {
        if selectedFilter == .unread {
            stickyUnreadIds.formUnion(viewModel.items.filter { $0.unread }.map { $0.id })
        }
        displayedItems = computeDisplayedItems()
    }

    private func computeDisplayedItems() -> [NewsItem] {
        let items = viewModel.items

        // Filter using sticky IDs (items stay visible until refresh)
        let filtered: [NewsItem]
        switch selectedFilter {
        case .all:
            filtered = items
        case .unread:
            // Show items that are unread OR were unread when filter was applied
            filtered = items.filter { $0.unread || stickyUnreadIds.contains($0.id) }
        case .starred:
            // Show items that are starred OR were starred when filter was applied
            filtered = items.filter { $0.starred || stickyStarredIds.contains($0.id) }
        }

        // Sort
        switch sortOption {
        case .newest:
            return filtered.sorted { ($0.pubDate?.int64Value ?? 0) > ($1.pubDate?.int64Value ?? 0) }
        case .oldest:
            return filtered.sorted { ($0.pubDate?.int64Value ?? 0) < ($1.pubDate?.int64Value ?? 0) }
        }
    }

    /// Check if there are unread items (for mark all button)
    private var hasUnreadItems: Bool {
        viewModel.items.contains { $0.unread }
    }

    var body: some View {
        Group {
            if viewModel.isLoading && viewModel.items.isEmpty {
                loadingView
            } else if displayedItems.isEmpty {
                emptyStateView
            } else {
                articleListContent
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        // El fondo va aquí y no en la lista: puesto sólo en la lista, «Loading articles…» y el
        // vacío salían sobre el blanco del sistema (reportado 2026-09-29).
        .background { MistBackground(spansSplitView: true) }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            // Left-aligned title with unread count
            ToolbarItem(placement: .principal) {
                VStack(spacing: 1) {
                    Text(title)
                        .font(.headline)
                        .lineLimit(1)
                    if currentUnreadCount > 0 {
                        Text("\(currentUnreadCount) unread")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }

            ToolbarItemGroup(placement: .topBarTrailing) {
                // Sync pending changes button
                if viewModel.pendingSyncCount > 0 || viewModel.isSyncing {
                    Button {
                        viewModel.syncPendingChanges()
                    } label: {
                        if viewModel.isSyncing {
                            ProgressView()
                        } else {
                            Image(systemName: "arrow.triangle.2.circlepath.icloud")
                        }
                    }
                    .disabled(viewModel.isSyncing)
                }

                // Feed navigation arrows
                if feed != nil && onFeedChange != nil {
                    Button {
                        if let prev = previousFeed { onFeedChange?(prev) }
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.subheadline.weight(.semibold))
                            .padding(10)
                            .contentShape(Circle())
                    }
                    .disabled(previousFeed == nil)

                    Button {
                        if let next = nextFeed { onFeedChange?(next) }
                    } label: {
                        Image(systemName: "chevron.right")
                            .font(.subheadline.weight(.semibold))
                            .padding(10)
                            .contentShape(Circle())
                    }
                    .disabled(nextFeed == nil)
                }
            }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            filterToolbar
                .padding(.horizontal, 16)
                .padding(.bottom, 8)
        }
        .navigationDestination(item: $selectedArticle) { article in
            if let index = displayedItems.firstIndex(where: { $0.id == article.id }) {
                NewsArticleDetailView(
                    article: article,
                    articles: displayedItems,
                    currentIndex: index,
                    viewModel: viewModel,
                    onNavigateToArticle: { newArticle in
                        selectedArticle = newArticle
                    }
                )
            } else {
                NewsArticleDetailView(article: article, viewModel: viewModel)
            }
        }
        .alert("Mark All as Read", isPresented: $showMarkAllReadAlert) {
            Button("Cancel", role: .cancel) { }
            Button("Mark All Read", role: .destructive) {
                if let feed = feed {
                    viewModel.markFeedRead(feedId: feed.id)
                } else if let folder = folder {
                    // IOS-9: antes esto caía en markAllRead() y se llevaba por delante el
                    // no-leído de TODA la cuenta.
                    viewModel.markFolderRead(folderId: folder.id)
                } else {
                    viewModel.markAllRead()
                }
            }
        } message: {
            Text("This marks every article in \(markAllReadScope) as read. This can't be undone.")
        }
        .task {
            refreshDisplayedItems()
        }
        .onChange(of: selectedArticle) { oldValue, newValue in
            if newValue != nil {
                // Entering article detail - pause scroll tracking
                isViewingDetail = true
                markAsReadTimer?.invalidate()
            } else if oldValue != nil {
                // Returning from article detail - keep paused briefly, then resume
                Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(300))
                    isViewingDetail = false
                }
            }
        }
        .task(id: selectedFilter) {
            // Sólo cuando el filtro cambia de verdad; al reaparecer la vista no se toca nada.
            guard seededFilter != selectedFilter else { return }
            seededFilter = selectedFilter

            // Reset mark-as-read tracking on filter change
            markAsReadTimer?.invalidate()
            lastReadIndex = -1
            rowMinYs.removeAll()

            // Capture sticky IDs when applying a filter
            switch selectedFilter {
            case .all:
                stickyUnreadIds.removeAll()
                stickyStarredIds.removeAll()
            case .unread:
                stickyUnreadIds = Set(viewModel.items.filter { $0.unread }.map { $0.id })
                stickyStarredIds.removeAll()
            case .starred:
                stickyStarredIds = Set(viewModel.items.filter { $0.starred }.map { $0.id })
                stickyUnreadIds.removeAll()
            }

            // Small yield to allow animation to complete
            try? await Task.sleep(for: .milliseconds(50))
            refreshDisplayedItems()
        }
        .task(id: sortOption) {
            // Reset scroll tracking
            markAsReadTimer?.invalidate()

            try? await Task.sleep(for: .milliseconds(50))
            refreshDisplayedItems()
        }
        .onChange(of: viewModel.items) { _, _ in
            // Don't clear sticky IDs here - they should persist until filter changes or refresh
            // The sticky IDs are cleared in .task(id: selectedFilter) and .refreshable

            // Don't reset scroll tracking on item changes - just update displayed items
            refreshDisplayedItems()
        }
        .onAppear {
            // QA 2026-08-11: el chip arrancaba SIEMPRE en `.all` y nadie lo sembraba desde el
            // ViewModel. Entrando por la tarjeta «Unread» del inicio, el VM sí filtraba —su
            // consulta pasa a `observeUnreadItems`— pero la barra decía «All». Y como «All» ya
            // salía seleccionado, tocarlo no emitía cambio: **no había forma de volver a ver
            // todos los artículos** desde esta pantalla. Comprobado en el simulador.
            //
            // Sólo la PRIMERA vez. `onAppear` salta también al volver del detalle, y el chip filtra
            // en local (el ViewModel sigue en «All» con un feed elegido): resembrarlo ahí devolvía
            // el chip a «All» y la lista cambiaba bajo el dedo — volvías con «Unread» y aparecías
            // en otra posición, con los leídos mezclados (iPad A16, 2026-10-07). Los cambios de
            // verdad del ViewModel los sigue el `onChange(of: currentFilter)` de la lista.
            if !chipSeededFromViewModel {
                chipSeededFromViewModel = true
                syncFilterChipFromViewModel()
            }

            // Only select if not already selected — this fires on every appear,
            // including when returning from a pushed article detail. Calling selectFeed
            // unconditionally would clear items in the ViewModel and destroy the List,
            // losing scroll position.
            if let feed = feed, viewModel.selectedFeed?.id != feed.id {
                viewModel.selectFeed(feed)
            } else if let folder = folder, viewModel.selectedFolder?.id != folder.id {
                viewModel.selectFolder(folder)
            }
        }
    }

    // MARK: - Filter Toolbar

    @ViewBuilder
    private var filterToolbar: some View {
        if #available(iOS 26.0, *) {
            glassFilterToolbar
        } else {
            legacyFilterToolbar
        }
    }

    @available(iOS 26.0, *)
    private var glassFilterToolbar: some View {
        HStack(spacing: 8) {
            // Segmented filter with glass effect
            GlassSegmentedFilterBar(
                size: CGSize(width: 220, height: 44),
                barTint: .gray.opacity(0.3),
                activeFilter: $selectedFilter
            ) { filter in
                VStack(spacing: 2) {
                    Image(systemName: filter.symbol)
                        .font(.system(size: 14))
                    Text(filter.rawValue)
                        .font(.system(size: 10))
                        .fontWeight(.medium)
                }
                .symbolVariant(.fill)
                .frame(maxWidth: .infinity)
            }
            .glassEffect(.regular.interactive(), in: .capsule)
            .frame(width: 220, height: 44)

            // Sort button with glass effect
            Menu {
                Picker("Sort", selection: $sortOption) {
                    ForEach(ArticleSortOption.allCases, id: \.self) { option in
                        Text(option.rawValue).tag(option)
                    }
                }
            } label: {
                Image(systemName: "arrow.up.arrow.down")
                    .font(.system(size: 18, weight: .medium))
                    .frame(width: 44, height: 44)
                    .contentShape(Circle())
            }
            .glassEffect(.regular.interactive(), in: .circle)

            // Mark all as read button with glass effect
            Button {
                showMarkAllReadAlert = true
            } label: {
                Image(systemName: "checkmark.rectangle.stack")
                    .font(.system(size: 18, weight: .medium))
                    .frame(width: 44, height: 44)
                    .contentShape(Circle())
            }
            .glassEffect(.regular.interactive(), in: .circle)
            .disabled(!hasUnreadItems)
        }
    }

    private var legacyFilterToolbar: some View {
        HStack(spacing: 12) {
            // Segmented picker for filters
            Picker("Filter", selection: $selectedFilter) {
                ForEach(ArticleFilterOption.allCases, id: \.self) { filter in
                    Text(filter.rawValue).tag(filter)
                }
            }
            .pickerStyle(.segmented)

            Spacer()

            // Sort menu
            Menu {
                Picker("Sort", selection: $sortOption) {
                    ForEach(ArticleSortOption.allCases, id: \.self) { option in
                        Text(option.rawValue).tag(option)
                    }
                }
            } label: {
                Image(systemName: "arrow.up.arrow.down")
            }

            // Mark all as read button
            Button {
                showMarkAllReadAlert = true
            } label: {
                Image(systemName: "checkmark.circle")
            }
            .disabled(!hasUnreadItems)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(.ultraThinMaterial)
    }

    // MARK: - Views

    private var loadingView: some View {
        VStack(spacing: 16) {
            ProgressView()
            Text("Loading articles...")
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var emptyStateView: some View {
        ContentUnavailableView {
            Label("No Articles", systemImage: "doc.text")
        } description: {
            Text("No articles found in this feed")
        }
    }

    private var articleListContent: some View {
        ScrollViewReader { proxy in
            List {
                // Invisible anchor for scrolling to top
                Color.clear
                    .frame(height: 0)
                    .listRowInsets(EdgeInsets())
                    .listRowSeparator(.hidden)
                    .listRowBackground(Color.clear)
                    .id(topID)

                ForEach(displayedItems, id: \.id) { article in
                    ArticleRowView(
                        article: article,
                        settings: viewModel.settings,
                        feedTitle: feed != nil ? nil : viewModel.feedTitle(forFeedId: article.feedId)
                    ) {
                        selectedArticle = article
                    }
                    // La tarjeta de cristal del lienzo se le da a la fila; el aire va DENTRO
                    // de la tarjeta, o su `clipShape` le corta el texto.
                    .padding(.horizontal, 15)
                    .padding(.vertical, 13)
                    .mistCard(radius: 26)
                    .padding(.vertical, 7)
                    // IOS-36: las acciones de deslizar salen de los AJUSTES, no cableadas a mano.
                    //
                    // Estaban fijas —arrastrar a la derecha marcaba leído, a la izquierda ponía
                    // estrella— y el ajuste «Swipe actions» no hacía absolutamente nada: podías
                    // elegir Share o None y seguías teniendo lo mismo. En SwiftUI el borde
                    // `leading` se descubre arrastrando hacia la DERECHA, así que va con
                    // `swipeRightAction`, y `trailing` con `swipeLeftAction`.
                    .swipeActions(edge: .leading, allowsFullSwipe: true) {
                        swipeButton(for: viewModel.settings.swipeRightAction, article: article)
                    }
                    .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                        swipeButton(for: viewModel.settings.swipeLeftAction, article: article)
                    }
                    // Se mide el `minY`, no el `maxY`: el `List` suelta la celda en cuanto su borde
                    // inferior cruza el de arriba, así que el `maxY` de una fila nunca llega a
                    // informar un valor negativo (medido: el último que llega es 0,67 o 2,0). Antes
                    // de Mist funcionaba de rebote, porque el `listRowInsets` de 8 pt dejaba la fila
                    // más baja que su celda; con el aire dentro de la fila eso se acabó.
                    .onGeometryChange(for: CGFloat.self) { geo in
                        geo.frame(in: .named("articleListSpace")).minY
                    } action: { _, newMinY in
                        rowMinYs[article.id] = newMinY
                        updateMarkAsReadFromGeometry()
                    }
                    // Los `listRow*` tienen que ir **lo último**, DETRÁS de `.onGeometryChange`.
                    //
                    // Medido el 2026-09-11 por bisección: puestos antes, ese modificador los
                    // envuelve y el `List` deja de verlos — fondo blanco opaco en cada fila,
                    // separadores entre tarjetas, insets ignorados. Tres filas mínimas con los
                    // mismos `listRow*` como último modificador salían perfectas en esta misma
                    // lista, así que el contenedor estaba bien y el fallo era el orden.
                    .listRowInsets(EdgeInsets(top: 0, leading: MistScheme.pad,
                                              bottom: 0, trailing: MistScheme.pad))
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
                }
            }
            .listStyle(.plain)
            .listSectionSeparator(.hidden, edges: .all)
            .scrollContentBackground(.hidden)
            .environment(\.defaultMinListRowHeight, 0)
            .coordinateSpace(name: "articleListSpace")
            .onAppear {
                debugLog("🔵 [iOS] articleListContent appeared, items count: \(displayedItems.count), markReadOnScroll: \(viewModel.settings.markReadOnScroll)")
            }
            .refreshable {
                stickyUnreadIds.removeAll()
                stickyStarredIds.removeAll()
                markAsReadTimer?.invalidate()
                lastReadIndex = -1
                rowMinYs.removeAll()
                await viewModel.refresh()
            }
            // IOS-8: cambiar el filtro o el orden reemplaza `displayedItems` ENTERO y anima un
            // scrollTo-top, pero `resetScrollState()` —lo único que abre la ventana de 0,6 s en la
            // que se ignora la geometría— solo se llamaba al cambiar de feed o de carpeta. Con
            // `lastReadIndex` y `rowMinYs` vivos sobre una lista nueva, el marcador de leídos se
            // disparaba sobre artículos que el usuario no había visto jamás: hasta 50 de golpe.
            // En el iPad es peor todavía, porque ahí alternar Unread↔Starred deja feed y folder
            // en `nil` y no había ningún reset posible.
            // `onAppear` no basta: `updateFilter` va a Kotlin y el estado se publica **después**,
            // así que al sembrar el chip se lee todavía el valor viejo. Comprobado en el
            // simulador: seguía diciendo «All». Esto lo sigue cuando de verdad cambia.
            .onChange(of: viewModel.uiState.currentFilter) { _, _ in
                syncFilterChipFromViewModel()
            }
            // OJO: aquí NO se llama a `viewModel.updateFilter`. Se intentó, para que el chip
            // mandase de verdad, y **vacía la pantalla**: con `ALL` y sin feed ni carpeta
            // seleccionados el ViewModel no carga nada a propósito (ver el `else` de
            // `observeItems`, «No selection, no filter → feeds list only»). Entrando por la
            // tarjeta «Unread» no hay selección, así que pasar a `ALL` deja «No Articles».
            // Comprobado en el simulador el 2026-08-11. El chip filtra sólo en local.
            .onChange(of: selectedFilter) { _, newFilter in
                // Filtrar es cambiar de lista, y ahí subir al principio es lo correcto. Pero al
                // VOLVER DEL DETALLE el chip se pone al día con el ViewModel (`onAppear` →
                // `syncFilterChipFromViewModel`), y eso disparaba este mismo `onChange`: la lista
                // era la misma y aun así se iba al principio. Ése era el fallo que veía Antonio en
                // el iPad con «solo sin leer».
                //
                // Se distingue SIN estado: si el chip acaba justo en lo que ya dice el ViewModel,
                // es que se ha puesto al día. Una bandera «esto lo hago yo» se queda pillada si el
                // `onChange` que la consume no llega, y entonces deja de subir cuando sí toca.
                if newFilter == filterFromViewModel {
                    return
                }
                resetScrollState()
                withAnimation {
                    proxy.scrollTo(topID, anchor: .top)
                }
            }
            .onChange(of: sortOption) { _, _ in
                resetScrollState()
                withAnimation {
                    proxy.scrollTo(topID, anchor: .top)
                }
            }
            // El Timer de 1 s no se invalidaba en ningún sitio (no había un solo `.onDisappear` en
            // todo el módulo News): salir de la pantalla durante el debounce dejaba el disparo
            // pendiente y marcaba leído después de irse.
            .onDisappear {
                markAsReadTimer?.invalidate()
                markAsReadTimer = nil
            }
            // Scroll to top and reset state when feed or folder changes
            .onChange(of: feed?.id) { _, newFeedId in
                resetScrollState()
                withAnimation {
                    proxy.scrollTo(topID, anchor: .top)
                }
                // Update ViewModel selection when feed changes (for iPad split view)
                if let feed = feed, newFeedId != nil {
                    viewModel.selectFeed(feed)
                }
            }
            .onChange(of: folder?.id) { _, newFolderId in
                resetScrollState()
                withAnimation {
                    proxy.scrollTo(topID, anchor: .top)
                }
                // Update ViewModel selection when folder changes (for iPad split view)
                if let folder = folder, newFolderId != nil {
                    viewModel.selectFolder(folder)
                }
            }
        }
    }

    /// Reset mark-as-read tracking when feed/folder changes
    private func resetScrollState() {
        markAsReadTimer?.invalidate()
        lastReadIndex = -1
        rowMinYs.removeAll()
        stickyUnreadIds.removeAll()
        stickyStarredIds.removeAll()
        // Settling window: ignore geometry reports while the new feed's items
        // propagate from Kotlin (deferred via Task @MainActor) and the
        // scrollTo-top animation completes.
        ignoreGeometryUntil = Date().addingTimeInterval(0.6)
    }

    /// Recompute the high-water mark from per-row geometry.
    /// The HIGHEST row with minY < 0 is the one cut by the top edge: it is still on screen, but
    /// every row before it has scrolled OFF THE TOP. Monotonic guard rejects scroll-UP.
    private func updateMarkAsReadFromGeometry() {
        var cutByTopEdge = -1
        for (idx, item) in displayedItems.enumerated() {
            guard let minY = rowMinYs[item.id] else { continue }
            if minY < 0 && idx > cutByTopEdge {
                cutByTopEdge = idx
            }
        }
        let highestPast = cutByTopEdge - 1

        guard !isViewingDetail else { return }
        guard viewModel.settings.markReadOnScroll else { return }
        // Drop geometry reports during the post-feed-change settling window.
        // The scrollTo-top animation + deferred item propagation can produce
        // transient minY<0 readings that have nothing to do with user scroll.
        guard Date() >= ignoreGeometryUntil else { return }

        guard highestPast > lastReadIndex else { return }

        lastReadIndex = highestPast
        scheduleMarkAsRead()
    }

    /// Schedule mark as read with debounce - like FeedFlow's scheduleReadMark()
    private func scheduleMarkAsRead() {
        markAsReadTimer?.invalidate()
        markAsReadTimer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: false) { [self] _ in
            // lastReadIndex is @State — reads the current value, not a captured copy.
            // If feed/folder changed during the debounce, resetScrollState() set it
            // back to -1, and the guard below rejects this stale fire.
            let indexToMark = lastReadIndex

            guard indexToMark >= 0 && indexToMark < displayedItems.count else { return }

            let itemsToMark = displayedItems[0...indexToMark]
                .filter { $0.unread }
                .map { $0.id }

            guard !itemsToMark.isEmpty else { return }

            // Add to sticky IDs so they remain visible until refresh
            if selectedFilter == .unread {
                stickyUnreadIds.formUnion(itemsToMark)
            }

            // El `Timer` se programó desde la vista, así que dispara en el run loop principal.
            MainActor.assumeIsolated {
                viewModel.markItemsAsReadOnScroll(itemIds: itemsToMark)
            }
        }
    }


    /// IOS-36: traduce el ajuste elegido en el botón real del gesto. `NONE` no pinta nada, que es
    /// justo lo que el usuario ha pedido cuando lo elige.
    @ViewBuilder
    private func swipeButton(for action: KotlinSwipeAction, article: NewsItem) -> some View {
        switch action {
        case .markRead:
            Button {
                viewModel.toggleItemRead(itemId: article.id, isCurrentlyRead: !article.unread)
            } label: {
                Label(
                    article.unread ? "Read" : "Unread",
                    systemImage: article.unread ? "envelope.open" : "envelope.badge"
                )
            }
            .tint(.blue)
        case .star:
            Button {
                viewModel.toggleItemStarred(itemId: article.id, isCurrentlyStarred: article.starred)
            } label: {
                Label(
                    article.starred ? "Unstar" : "Star",
                    systemImage: article.starred ? "star.slash" : "star"
                )
            }
            .tint(.yellow)
        case .share:
            if let url = URL(string: article.url ?? "") {
                ShareLink(item: url) {
                    Label("Share", systemImage: "square.and.arrow.up")
                }
                .tint(.gray)
            }
        default:
            EmptyView()
        }
    }
}

// MARK: - Article Row View

struct ArticleRowView: View {
    let article: NewsItem
    let settings: NewsSettings
    let feedTitle: String?
    let onTap: () -> Void

    /// Get the thumbnail URL from mediaThumbnail, enclosureLink (if image), or first image in body
    private var thumbnailURL: URL? {
        guard settings.showThumbnails else { return nil }
        // 1. Try mediaThumbnail first
        if let thumbnail = article.mediaThumbnail, !thumbnail.isEmpty {
            return URL(string: thumbnail)
        }
        // 2. Try enclosureLink if it's an image
        if let enclosure = article.enclosureLink,
           let mime = article.enclosureMime,
           mime.hasPrefix("image/") {
            return URL(string: enclosure)
        }
        // 3. Extract first image from body HTML
        if let body = article.body, !body.isEmpty,
           let imageUrl = extractFirstImageURL(from: body) {
            return URL(string: imageUrl)
        }
        return nil
    }

    /// Extract the first image URL from HTML content
    private func extractFirstImageURL(from html: String) -> String? {
        let pattern = "<img[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']"
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else {
            return nil
        }
        let nsString = html as NSString
        let range = NSRange(location: 0, length: nsString.length)
        guard let match = regex.firstMatch(in: html, options: [], range: range),
              match.numberOfRanges > 1 else {
            return nil
        }
        let urlRange = match.range(at: 1)
        let imageUrl = nsString.substring(with: urlRange)
        // Skip data URLs and tracking pixels
        if imageUrl.hasPrefix("data:") || imageUrl.contains("1x1") || imageUrl.contains("pixel") {
            return nil
        }
        return imageUrl
    }

    /// Map Kotlin ImagePosition to Swift ArticleImagePosition for display logic
    private var currentImagePosition: ArticleImagePosition {
        switch settings.imagePosition {
        case .left: return .left
        case .right: return .right
        default: return .right
        }
    }

    /// Image dimensions matching Android: COMPACT 56×56, LARGE 140×90, SQUARE 90×90
    private var imageFrame: (width: CGFloat, height: CGFloat) {
        switch settings.imageSize {
        case .compact:
            return (56, 56)
        case .large:
            return (140, 90)
        case .square:
            return (90, 90)
        default:
            return (56, 56)
        }
    }

    /// Check if image size is compact (for two-row layout)
    private var isCompactImage: Bool {
        settings.imageSize == .compact
    }

    var body: some View {
        Button(action: onTap) {
            Group {
                if isCompactImage {
                    compactLayout
                } else {
                    standardLayout
                }
            }
            .padding(.vertical, 4)
            .contentShape(Rectangle())
            .opacity(settings.dimReadArticles && !article.unread ? 0.6 : 1.0)
        }
        .buttonStyle(.plain)
    }

    /// Standard layout for Large and Square image sizes (single row with image and content side by side)
    private var standardLayout: some View {
        HStack(alignment: .center, spacing: 12) {
            // Image on left with star badge
            if currentImagePosition == .left {
                thumbnailWithStarBadge(alignment: .topLeading)
            }

            // Text content
            VStack(alignment: .leading, spacing: 2) {
                // Feed title
                if let feedTitle = feedTitle {
                    Text(feedTitle)
                        .font(.caption2)
                        .foregroundStyle(Color.accentColor)
                        .lineLimit(1)
                }

                // Unread indicator + Article title
                HStack(alignment: .center, spacing: 6) {
                    if article.unread {
                        Circle()
                            .fill(Color.accentColor)
                            .frame(width: 8, height: 8)
                    }
                    Text(article.title ?? "Untitled")
                        .font(.subheadline)
                        .foregroundStyle(article.unread ? .primary : .secondary)
                        .lineLimit(2)
                        .fixedSize(horizontal: false, vertical: true)
                        .fontWeight(article.unread ? .bold : .regular)
                }

                // Body preview (2 lines like Android) — o la URL, si el artículo es sólo un enlace.
                if let link = linkOnlyURL {
                    linkLine(link)
                } else if let body = article.body {
                    let preview = String(stripHTML(body).prefix(100))
                    if !preview.isEmpty {
                        Text(preview)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(2)
                    }
                }

                // Author · Date
                HStack(spacing: 0) {
                    if let author = article.author, !author.isEmpty {
                        Text(author)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                        Text(" · ")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    if let pubDate = article.pubDate?.int64Value {
                        Text(formatDate(pubDate))
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }

            Spacer(minLength: 0)

            // Image on right with star badge (default)
            if currentImagePosition == .right {
                thumbnailWithStarBadge(alignment: .topTrailing)
            }

            // Star indicator when no thumbnail
            if thumbnailURL == nil && article.starred {
                Image(systemName: "star.fill")
                    .foregroundStyle(Color(red: 1.0, green: 0.7, blue: 0.0))
                    .font(.caption)
            }
        }
    }

    /// Compact layout: two rows - first row has image+title/meta, second row has preview
    private var compactLayout: some View {
        VStack(alignment: .leading, spacing: 8) {
            // First row: thumbnail + title + meta info
            HStack(alignment: .center, spacing: 12) {
                // Image on left with star badge
                if currentImagePosition == .left {
                    thumbnailWithStarBadge(alignment: .topLeading)
                }

                // Title and meta info
                VStack(alignment: .leading, spacing: 2) {
                    // Feed title
                    if let feedTitle = feedTitle {
                        Text(feedTitle)
                            .font(.caption2)
                            .foregroundStyle(Color.accentColor)
                            .lineLimit(1)
                    }

                    // Unread indicator + Article title
                    HStack(alignment: .center, spacing: 6) {
                        if article.unread {
                            Circle()
                                .fill(Color.accentColor)
                                .frame(width: 8, height: 8)
                        }
                        Text(article.title ?? "Untitled")
                            .font(.subheadline)
                            .foregroundStyle(article.unread ? .primary : .secondary)
                            .lineLimit(2)
                            // Sin esto, en las filas CON miniatura el `List` le daba una sola línea
                            // y cortaba el titular con «…» pese al `lineLimit(2)`; en las que no
                            // llevan imagen sí salían dos (visto en el simulador el 2026-09-11).
                            .fixedSize(horizontal: false, vertical: true)
                            .fontWeight(article.unread ? .bold : .regular)
                    }

                    // Author · Date
                    HStack(spacing: 0) {
                        if let author = article.author, !author.isEmpty {
                            Text(author)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                            Text(" · ")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        if let pubDate = article.pubDate?.int64Value {
                            Text(formatDate(pubDate))
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                }

                Spacer(minLength: 0)

                // Image on right with star badge (default)
                if currentImagePosition == .right {
                    thumbnailWithStarBadge(alignment: .topTrailing)
                }
            }

            // Second row: body preview (full width, 150 chars, 2 lines) — o la URL.
            if let link = linkOnlyURL {
                linkLine(link)
            } else if let body = article.body {
                let preview = String(stripHTML(body).prefix(150))
                if !preview.isEmpty {
                    Text(preview)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                }
            }
        }
    }

    // MARK: - Artículo-enlace

    /// La URL a enseñar cuando el artículo **no es más que un enlace** (feeds tipo Hacker News:
    /// `hnrss.org` manda de cuerpo «Article URL: … Comments URL: … Points: … # Comments: …»).
    ///
    /// El lienzo (`N_LINKS` en `ios4-news.jsx`) pinta esos artículos con una línea «🔗 URL» en vez
    /// de extracto. La app volcaba el cuerpo en crudo y salía «Article URL: https://… Comments
    /// URL: https://…» (visto en el simulador el 2026-09-11).
    ///
    /// La regla no mira el nombre del feed: quita del texto las URLs y las etiquetas de ese
    /// formato, y si no queda prosa, el artículo es un enlace.
    private var linkOnlyURL: String? {
        guard let url = article.url, !url.isEmpty else { return nil }
        let text = stripHTML(article.body ?? "")
        let withoutURLs = text.replacingOccurrences(of: "https?://\\S+", with: " ",
                                                     options: .regularExpression)
        let withoutLabels = withoutURLs.replacingOccurrences(
            of: "(?i)(article url|comments url|points|# ?comments)\\s*:?|[0-9#:]",
            with: " ", options: .regularExpression)
        let letters = withoutLabels.unicodeScalars.filter { CharacterSet.letters.contains($0) }.count
        return letters < 15 ? url : nil
    }

    private func linkLine(_ url: String) -> some View {
        HStack(spacing: 5) {
            Image(systemName: "link")
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(Color.accentColor)
            Text(URLUtils.formatForDisplay(url))
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(1)
                .truncationMode(.middle)
        }
    }

    // MARK: - Subviews

    /// Thumbnail with star badge overlay (matches Android ThumbnailWithStarBadge)
    @ViewBuilder
    private func thumbnailWithStarBadge(alignment: Alignment) -> some View {
        if let url = thumbnailURL {
            ZStack(alignment: alignment) {
                CachedAsyncImage(url: url) { phase in
                    switch phase {
                    case .empty:
                        RoundedRectangle(cornerRadius: 8)
                            .fill(Color.gray.opacity(0.2))
                            .overlay {
                                ProgressView()
                                    .scaleEffect(0.7)
                            }
                    case .success(let image):
                        image
                            .resizable()
                            .aspectRatio(contentMode: .fill)
                    case .failure:
                        RoundedRectangle(cornerRadius: 8)
                            .fill(Color.gray.opacity(0.1))
                            .overlay {
                                Image(systemName: "photo")
                                    .foregroundStyle(.tertiary)
                            }
                    @unknown default:
                        EmptyView()
                    }
                }
                .frame(width: imageFrame.width, height: imageFrame.height)
                .clipShape(RoundedRectangle(cornerRadius: 8))

                // Star badge overlay
                if article.starred {
                    Circle()
                        .fill(.ultraThinMaterial)
                        .frame(width: 20, height: 20)
                        .overlay {
                            Image(systemName: "star.fill")
                                .foregroundStyle(Color(red: 1.0, green: 0.7, blue: 0.0))
                                .font(.system(size: 10))
                        }
                        .offset(
                            x: alignment == .topTrailing ? 4 : -4,
                            y: -4
                        )
                }
            }
        }
    }

    // MARK: - Helpers

    private func formatDate(_ timestamp: Int64) -> String {
        let date = Date(timeIntervalSince1970: Double(timestamp))
        let formatter = RelativeDateTimeFormatter()
        formatter.unitsStyle = .abbreviated
        return formatter.localizedString(for: date, relativeTo: Date())
    }

    private func stripHTML(_ html: String) -> String {
        html.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            // La lista trae el cuerpo cortado a 500 caracteres y el corte puede caer dentro de una
            // etiqueta: `<a target="_blank" …` sin `>` salía tal cual (mismo arreglo que Android,
            // `HtmlUtils.stripHtmlTagsForPreview`, 2026-11-11). Va antes de decodificar entidades
            // para no comerse un `&lt;` legítimo.
            .replacingOccurrences(of: "<[^>]*$", with: "", options: .regularExpression)
            // F42: el mismo corte puede caer dentro de una entidad («&#03», «&») y salía tal cual.
            .replacingOccurrences(of: "&[#a-zA-Z0-9]{0,8}$", with: "", options: .regularExpression)
            .decodingHTMLEntities()
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

// MARK: - iPhone Wrapper (owns selectedArticle as @State)

/// Wrapper for iPhone: creates a local @State for selectedArticle
/// so NavigationStack push/pop works with internal state management.
/// iPad uses NewsArticlesView directly with a Binding from NewsSplitView.
struct NewsArticlesViewLocal: View {
    let feed: NewsFeed?
    let folder: NewsFolder?
    @ObservedObject var viewModel: NewsViewModelWrapper
    @State private var selectedArticle: NewsItem?
    var onFeedChange: ((NewsFeed) -> Void)?

    init(feed: NewsFeed? = nil, folder: NewsFolder? = nil, viewModel: NewsViewModelWrapper, onFeedChange: ((NewsFeed) -> Void)? = nil) {
        self.feed = feed
        self.folder = folder
        self.viewModel = viewModel
        self.onFeedChange = onFeedChange
    }

    var body: some View {
        NewsArticlesView(
            feed: feed,
            folder: folder,
            viewModel: viewModel,
            selectedArticle: $selectedArticle,
            onFeedChange: onFeedChange
        )
    }
}

// MARK: - Previews

#Preview {
    NavigationStack {
        NewsArticlesViewLocal(feed: nil, viewModel: NewsViewModelWrapper())
    }

}
