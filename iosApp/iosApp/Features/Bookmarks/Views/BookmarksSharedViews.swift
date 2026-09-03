import SwiftUI
import ComposeApp

/// Sidebar + bookmark-list building blocks shared by the iPad `BookmarksSplitView`
/// and the iPhone `BookmarksListView`. Keeping them here means the two layouts share
/// the exact same sections, tag chips, empty states and toolbars — only the
/// navigation container differs (NavigationSplitView on iPad, a pushed stack on iPhone).

// MARK: - Sidebar

/// The Bookmarks sidebar List (Quick Access + Folders + Tags).
///
/// Sidebar rows are Buttons, so selecting one only mutates the ViewModel; the parent
/// decides what "navigate" means via `onNavigate` — flip the split's detail column on
/// iPad, push the list on iPhone. Sheets/toolbars stay with the parent so each layout
/// can present them in its own hierarchy.
struct BookmarksSidebarContent: View {
    @Environment(\.appAccent) private var accent
    @ObservedObject var viewModel: BookmarksViewModelWrapper
    @Binding var tagSearchQuery: String
    /// Called after a filter/folder/tag/search selection so the parent can reveal the list.
    let onNavigate: () -> Void
    let onRenameFolder: (Folder) -> Void
    /// Present the folder-details sheet (parent owns it, like the rename sheet).
    var onFolderDetails: (Folder) -> Void = { _ in }
    /// Present the move-folder picker (parent owns it).
    var onMoveFolder: (Folder) -> Void = { _ in }
    /// Present the share-folder sheet (parent owns it).
    var onShareFolder: (Folder) -> Void = { _ in }
    /// Present the bulk-move destination picker (parent owns it).
    var onBulkMoveFolders: () -> Void = {}
    /// IOS-66: en el iPad esta vista es **una columna al lado de otra**, y con el fondo normal de la
    /// app los dos paneles salían iguales — no se veía dónde acababa uno. Con esto la barra lateral
    /// coge el degradado teñido del color de acento, el mismo recurso que ya usan News y Notes.
    /// En el iPhone ocupa la pantalla entera y no hay nada de qué distinguirla, así que va a `false`.
    var usesTintedSidebarBackground: Bool = false
    @EnvironmentObject private var themeManager: ThemeManager
    /// Folders whose subtree is expanded in the sidebar. Lives here (not per-row @State)
    /// so it survives navigation pushes — Android parity (`rememberSaveable`).
    @State private var expandedFolderIds: Set<Int32> = []
    /// IOS-11: Rename escribía en un `@State tagToRename` de los padres que no tenía ningún
    /// `.sheet` ni `.alert` detrás — el botón no hacía absolutamente nada — y Delete iba directo al
    /// ViewModel sin confirmar, mientras Android avisa de que el tag se quita de TODOS los
    /// bookmarks. El usuario intentaba renombrar, no pasaba nada, reintentaba y rozaba «Delete».
    /// Las dos cosas viven ahora aquí, que es donde están cableadas las filas.
    @State private var tagBeingRenamed: String?
    @State private var renamedTagText: String = ""
    @State private var tagToDelete: String?
    /// IOS-14: borrar una carpeta de Bookmarks tampoco pedía confirmación, y se lleva lo que tenga
    /// dentro. Android sí avisa.
    @State private var folderToDelete: Folder?

    var body: some View {
        List {
            // Hero filter card (matches News/Deck pattern)
            Section {
                AppHeroFilterCard(
                    title: "All bookmarks",
                    subtitle: "Everything you've saved",
                    icon: "bookmark.fill",
                    tint: accent,
                    count: viewModel.totalBookmarkCount,
                    isSelected: viewModel.activeFilter == .all && viewModel.selectedFolder == nil,
                    showChevron: false
                ) {
                    viewModel.navigateToRoot()
                    viewModel.selectFilter(.all)
                    onNavigate()
                }
            }
            .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)

            Section {
                ForEach([
                    BookmarkFilterOption.recent,
                    .frequentlyClicked,
                    .sharedWithYou,
                    .archived,
                    .duplicated,
                    // Mismo orden que Android (`BookmarksSidebarPaneContent.kt`): Untagged va
                    // entre Duplicated y Broken links.
                    .untagged,
                    .brokenLinks,
                    .trash
                ], id: \.self) { option in
                    AppSidebarFilterRow(
                        icon: option.icon,
                        title: option.displayName,
                        isSelected: viewModel.activeFilter == option
                    ) {
                        viewModel.selectFilter(option)
                        onNavigate()
                    }
                    .accessibilityIdentifier(option.testIdentifier)
                }
            } header: {
                Text("Quick Access")
            }

            // Folders section — always shown so the "No folder" (root-only) entry is
            // reachable even for accounts with no folders.
            // Bulk-selection action bar (Android parity) — appears while folders are selected.
            if viewModel.isFolderSelectionMode {
                Section {
                    HStack(spacing: 0) {
                        Text("\(viewModel.selectedFolderIds.count) selected")
                            .font(.subheadline).fontWeight(.medium)
                        Spacer()
                        // Icon buttons (Android parity: DriveFileMove / Delete / Close), 44pt targets.
                        Button { onBulkMoveFolders() } label: {
                            Image(systemName: "folder")
                                .frame(width: 44, height: 44)
                                .contentShape(Rectangle())
                        }
                        .accessibilityLabel("Move")
                        .accessibilityIdentifier("bm_bulk_move")
                        Button(role: .destructive) { viewModel.deleteSelectedFolders() } label: {
                            Image(systemName: "trash")
                                .foregroundStyle(.red)
                                .frame(width: 44, height: 44)
                                .contentShape(Rectangle())
                        }
                        .accessibilityLabel("Delete")
                        .accessibilityIdentifier("bm_bulk_delete")
                        Button { viewModel.clearFolderSelection() } label: {
                            Image(systemName: "xmark")
                                .frame(width: 44, height: 44)
                                .contentShape(Rectangle())
                        }
                        .accessibilityLabel("Cancel")
                        .accessibilityIdentifier("bm_bulk_cancel")
                    }
                    .buttonStyle(.borderless)
                }
            }

            Section {
                // "No folder": bookmarks that live in root only (BookmarkFilter.ROOT).
                AppSidebarFilterRow(
                    icon: BookmarkFilterOption.noFolder.icon,
                    title: BookmarkFilterOption.noFolder.displayName,
                    isSelected: viewModel.activeFilter == .noFolder,
                    count: viewModel.folderCounts[-1]
                ) {
                    viewModel.selectFilter(.noFolder)
                    onNavigate()
                }
                .accessibilityIdentifier(BookmarkFilterOption.noFolder.testIdentifier)

                ForEach(viewModel.folders, id: \.id) { folder in
                    BookmarksSidebarFolderTree(
                        folder: folder,
                        level: 0,
                        expandedIds: $expandedFolderIds,
                        viewModel: viewModel,
                        onNavigate: onNavigate,
                        onRenameFolder: onRenameFolder,
                        onDeleteFolder: { folderToDelete = $0 },
                        onFolderDetails: onFolderDetails,
                        onMoveFolder: onMoveFolder,
                        onShareFolder: onShareFolder
                    )
                }
            } header: {
                Text("Folders")
            }

            if !viewModel.tags.isEmpty {
                Section {
                    if viewModel.tags.count > 5 {
                        sidebarTagSearchField
                    }

                    let filteredTags = tagSearchQuery.isEmpty
                        ? viewModel.tags
                        : viewModel.tags.filter { $0.localizedCaseInsensitiveContains(tagSearchQuery) }

                    ForEach(filteredTags, id: \.self) { tag in
                        BookmarksSidebarTagRow(
                            tag: tag,
                            isSelected: viewModel.selectedTags.contains(tag),
                            count: viewModel.tagCounts[tag],
                            onToggle: {
                                viewModel.selectTag(tag)
                                onNavigate()
                            },
                            onRename: {
                                renamedTagText = tag
                                tagBeingRenamed = tag
                            },
                            onDelete: { tagToDelete = tag }
                        )
                    }
                } header: {
                    Text("Tags")
                }
            }
        }
        .listStyle(.sidebar)
        .scrollContentBackground(.hidden)
        .background {
            if usesTintedSidebarBackground {
                LinearGradient(
                    colors: themeManager.gradientColors,
                    startPoint: .top,
                    endPoint: .bottom
                )
                .ignoresSafeArea()
            } else {
                AppBackgroundGradient()
            }
        }
        .navigationTitle("Bookmarks")
        .navigationBarTitleDisplayMode(.large)
        .searchable(text: $viewModel.searchQuery, prompt: "Search")
        .onSubmit(of: .search) {
            // Results render in the list; reveal it on submit.
            onNavigate()
        }
        .onChange(of: viewModel.searchQuery) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
        .refreshable {
            await viewModel.refresh()
        }
        .alert(
            "Rename tag",
            isPresented: Binding(
                get: { tagBeingRenamed != nil },
                set: { if !$0 { tagBeingRenamed = nil } }
            ),
            presenting: tagBeingRenamed
        ) { oldTag in
            TextField("Tag name", text: $renamedTagText)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            Button("Cancel", role: .cancel) { tagBeingRenamed = nil }
            Button("Rename") {
                let newTag = renamedTagText.trimmingCharacters(in: .whitespacesAndNewlines)
                if !newTag.isEmpty && newTag != oldTag {
                    viewModel.renameTag(oldTag: oldTag, newTag: newTag)
                }
                tagBeingRenamed = nil
            }
        } message: { _ in
            Text("The new name applies to every bookmark with this tag.")
        }
        // Medido contra el servidor (2026-08-20): la carpeta y sus subcarpetas van a la PAPELERA
        // —restaurables— y los marcadores de dentro NO se borran, se quedan sin carpeta. Esto
        // decía «se borra todo lo de dentro, no se puede deshacer»: las dos mitades eran falsas.
        // La web lo llama «Colocar carpeta en la papelera de reciclaje».
        .alert(
            "Move folder to trash",
            isPresented: Binding(
                get: { folderToDelete != nil },
                set: { if !$0 { folderToDelete = nil } }
            ),
            presenting: folderToDelete
        ) { folder in
            Button("Cancel", role: .cancel) { folderToDelete = nil }
            Button("Move to trash", role: .destructive) {
                viewModel.deleteFolder(folder)
                folderToDelete = nil
            }
        } message: { folder in
            Text("\"\(folder.title)\" and its subfolders go to the trash, where you can restore them. The bookmarks inside stay, but without a folder.")
        }
        .alert(
            "Delete tag",
            isPresented: Binding(
                get: { tagToDelete != nil },
                set: { if !$0 { tagToDelete = nil } }
            ),
            presenting: tagToDelete
        ) { tag in
            Button("Cancel", role: .cancel) { tagToDelete = nil }
            Button("Delete", role: .destructive) {
                viewModel.deleteTag(tag)
                tagToDelete = nil
            }
        } message: { tag in
            Text("\"\(tag)\" will be removed from all bookmarks. This can't be undone.")
        }
    }

    private var sidebarTagSearchField: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.caption)
                .foregroundStyle(.secondary)
            TextField("Search tags...", text: $tagSearchQuery)
                .font(.callout)
            if !tagSearchQuery.isEmpty {
                Button {
                    tagSearchQuery = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
    }
}

// MARK: - Bookmark list content

/// The bookmark list surface (tag chips + loading/empty/list + toolbar) shown in the
/// detail pane on iPad and pushed on iPhone. The caller wraps it in the appropriate
/// navigation container and attaches the `detailBookmark` destination.
struct BookmarksBookmarkListContent: View {
    @ObservedObject var viewModel: BookmarksViewModelWrapper
    @EnvironmentObject private var themeManager: ThemeManager
    @Binding var editingBookmark: Bookmark?
    @Binding var detailBookmark: Bookmark?
    /// Asks the parent to confirm emptying the trash (parent owns the alert).
    let onEmptyTrash: () -> Void
    /// Create a bookmark with the folder picker visible (destination chosen in the sheet).
    let onAddGeneral: () -> Void
    /// Create a bookmark locked to the given folder (no picker).
    let onAddInFolder: (Folder) -> Void
    /// Create a bookmark in root (no picker), used from the "No folder" list.
    let onAddInRoot: () -> Void
    /// ¿Pinta esta lista su propio "+"?
    ///
    /// En el **iPhone** sí: la lista es la pantalla entera y no hay nadie más que ofrezca crear.
    /// En el **iPad** no: los dos paneles se ven a la vez y la barra lateral ya tiene su "+"
    /// (con menú «New bookmark» / «New folder»), así que saldrían dos idénticos en la misma
    /// pantalla.
    var showsAddButton: Bool = true

    var body: some View {
        ZStack {
            // El mismo degradado teñido que News. `AppBackgroundGradient()` en modo oscuro es casi
            // negro, y las tarjetas —que iban en `systemBackground`, negro puro— desaparecían
            // dentro de él.
            LinearGradient(
                colors: themeManager.gradientColors,
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            VStack(spacing: 0) {
                tagChips

                // "Shared with You" and Trash surface folders (shared-with-me / deleted) that live
                // in `currentFolderChildren`, not `bookmarks`. Render them as cards above the list;
                // for other views this is always empty.
                let folderCards = folderCardsForActiveFilter
                let hasContent = !viewModel.bookmarks.isEmpty || !folderCards.isEmpty

                if viewModel.isLoading && !hasContent {
                    Spacer()
                    AppLoadingView(message: AppStrings.loadingBookmarks)
                    Spacer()
                } else if !hasContent {
                    Spacer()
                    emptyStateView
                    Spacer()
                } else {
                    BookmarksListPane(
                        viewModel: viewModel,
                        editingBookmark: $editingBookmark,
                        detailBookmark: $detailBookmark,
                        folders: folderCards
                    )
                }
            }
        }
        .navigationTitle(viewModel.screenTitle)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { toolbarContent }
    }

    /// Folders to render as cards in the content pane:
    /// - "Shared with You" (folders shared with me) and Trash (deleted folders), whose folders
    ///   only exist in `currentFolderChildren`.
    /// - Browsing INSIDE a folder (`selectedFolder != nil`, filter is ALL): its subfolders —
    ///   the sidebar only lists top-level folders, so without these cards nested folders are
    ///   unreachable on iOS (parity with Android's in-folder folder cards).
    /// Root "All bookmarks" stays card-free (the sidebar already lists the root folders).
    private var folderCardsForActiveFilter: [Folder] {
        switch viewModel.activeFilter {
        case .sharedWithYou, .trash:
            return viewModel.currentFolderChildren
        case .all where viewModel.selectedFolder != nil:
            return viewModel.currentFolderChildren
        default:
            return []
        }
    }

    @ViewBuilder
    private var tagChips: some View {
        if viewModel.activeFilter == .all {
            let displayTags = viewModel.selectedFolder != nil
                ? viewModel.bookmarks.flatMap { Array($0.tags) }.uniqued().sorted()
                : viewModel.tags

            if !displayTags.isEmpty {
                BookmarksTagsScrollView(
                    tags: displayTags,
                    selectedTags: viewModel.selectedTags,
                    onToggle: { viewModel.toggleTag($0) }
                )
                .padding(.vertical, 8)
            }
        }
    }

    @ViewBuilder
    private var emptyStateView: some View {
        switch viewModel.activeFilter {
        case .brokenLinks:
            AppEmptyStateView(
                icon: "link.badge.plus",
                title: "No broken links",
                description: "All your bookmarks are healthy"
            )
        case .sharedWithYou:
            AppEmptyStateView(
                icon: "person.2",
                title: "Nothing shared yet",
                description: "No bookmarks have been shared with you"
            )
        case .archived:
            AppEmptyStateView(
                icon: "archivebox",
                title: "No archived bookmarks",
                description: "Bookmarks with a saved page archive show up here"
            )
        case .duplicated:
            AppEmptyStateView(
                icon: "doc.on.doc",
                title: "No duplicated bookmarks",
                description: "No bookmarks are in multiple folders"
            )
        case .untagged:
            // Sin botón de añadir, como el resto de vistas calculadas por el servidor: crear un
            // marcador aquí no lo haría aparecer necesariamente.
            AppEmptyStateView(
                icon: "tag.slash",
                title: "No untagged bookmarks",
                description: "Every bookmark has at least one tag"
            )
        case .trash:
            AppEmptyStateView(
                icon: "trash",
                title: "Trash is empty",
                description: "Deleted bookmarks land here for two months before being purged."
            )
        default:
            if !viewModel.searchQuery.isEmpty {
                AppEmptyStateView(
                    icon: "magnifyingglass",
                    title: "No results found",
                    description: "Try a different search term"
                )
            } else {
                AppEmptyStateView.noBookmarks {
                    addBookmark()
                }
            }
        }
    }

    /// Adds into the current folder when one is open, otherwise opens the general sheet.
    private func addBookmark() {
        if let folder = viewModel.selectedFolder {
            onAddInFolder(folder)
        } else if viewModel.activeFilter == .noFolder {
            onAddInRoot()
        } else {
            onAddGeneral()
        }
    }

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            // UN solo "+", y SIEMPRE presente. `addBookmark()` ya decide el destino: dentro de
            // la carpeta abierta, en la raíz si es la lista «No folder», o la hoja general.
            //
            // Antes eran dos botones condicionados a `viewModel.selectedFolder` /
            // `activeFilter`, y eso daba los dos fallos reportados el 2026-08-10:
            //  - Entrando por una **etiqueta** no se cumplía ninguna condición y la pantalla se
            //    quedaba sin botón de añadir.
            //  - Al entrar en una carpeta, `selectedFolder` llega del flow de Kotlin **después**
            //    de la transición, así que el "+" se insertaba en una toolbar ya quieta: los otros
            //    dos botones animaban y éste aparecía de golpe. Con el grupo de tamaño fijo no hay
            //    inserción que animar.
            // Dentro de la PAPELERA no se crea nada: el marcador se crearía en la raíz y
            // desaparecería de la pantalla en el acto. Mismo criterio que Android.
            if showsAddButton && !viewModel.isTrashFilter {
                Button {
                    addBookmark()
                } label: {
                    Image(systemName: "plus")
                }
                .accessibilityLabel("New bookmark")
            }

            if viewModel.isTrashFilter && !viewModel.bookmarks.isEmpty {
                Button(role: .destructive) {
                    onEmptyTrash()
                } label: {
                    Image(systemName: "trash.slash")
                }
                .accessibilityLabel("Empty trash")
                .accessibilityIdentifier("bm_empty_trash")
            }

            Button {
                viewModel.toggleViewMode()
            } label: {
                Image(systemName: viewModel.isGridView ? "list.bullet" : "square.grid.2x2")
            }
            .accessibilityLabel(viewModel.isGridView ? "List view" : "Grid view")
            .accessibilityIdentifier("bm_viewmode_toggle")

            Menu {
                ForEach(BookmarkSortOption.allCases, id: \.self) { option in
                    Button {
                        viewModel.changeSortBy(option)
                    } label: {
                        HStack {
                            Text(option.displayName)
                            if viewModel.sortBy == option {
                                Image(systemName: "checkmark")
                            }
                        }
                    }
                    .accessibilityIdentifier("bm_sort_option_" + option.testIdentifierSuffix)
                }
            } label: {
                Image(systemName: "arrow.up.arrow.down")
            }
            .accessibilityLabel("Sort")
            .accessibilityIdentifier("bm_sort_menu")
        }
    }
}
