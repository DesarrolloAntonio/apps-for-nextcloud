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
/// decides what "navigate" means via `onNavigate` — close the open bookmark on iPad,
/// push the list on iPhone. Sheets/toolbars stay with the parent so each layout
/// can present them in its own hierarchy.
struct BookmarksSidebarContent: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.colorScheme) private var colorScheme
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
    /// `true` when this view is the iPad sidebar, next to the list: it draws no background of its own
    /// (see `body`), marks "All bookmarks" when it is active and uses a single column in "Quick access".
    /// On iPhone it fills the whole screen, so it is `false`.
    var usesTintedSidebarBackground: Bool = false
    /// Folders whose subtree is expanded in the sidebar. Lives here (not per-row @State)
    /// so it survives navigation pushes — Android parity (`rememberSaveable`).
    @State private var expandedFolderIds: Set<Int32> = []
    /// Rename and Delete for tags live here, where the rows are wired. Rename needs a `.sheet` or
    /// `.alert` to write into, and Delete must confirm first: like Android, it warns that the tag is
    /// removed from ALL bookmarks.
    @State private var tagBeingRenamed: String?
    @State private var renamedTagText: String = ""
    @State private var tagToDelete: String?
    /// Deleting a folder asks for confirmation, as on Android, because its subfolders go with it.
    @State private var folderToDelete: Folder?
    @State private var showBulkDeleteConfirm = false

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                // The "46 links · 4 folders" line. It goes in the content and not in `.navigationSubtitle`: that
                // modifier switches the bar to an inline title and the large title is lost.
                Text(librarySummary)
                    .font(.system(size: 15))
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, MistScheme.pad + 4)
                    .padding(.bottom, 16)

                hero
                    .padding(.horizontal, MistScheme.pad)
                    .padding(.top, 0)
                    .padding(.bottom, 26)

                MistGroupLabel(String(localized: "Quick access"))
                quickAccessGrid
                    .padding(.horizontal, MistScheme.pad)
                    .padding(.bottom, 26)

                if viewModel.isFolderSelectionMode {
                    bulkSelectionBar
                        .padding(.bottom, 26)
                }

                MistGroupLabel(String(localized: "Folders"))
                foldersGroup
                    .padding(.bottom, 26)

                MistGroupLabel(String(localized: "Manage"))
                manageGroup
                    .padding(.bottom, 26)

                if !viewModel.tags.isEmpty {
                    MistGroupLabel(String(localized: "Tags"))
                    tagsGroup
                }
            }
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
        // iPad: no background of its own (like Deck). The system sidebar is glass and what is behind it shows
        // through; an opaque background here would cover it.
        .background { if !usesTintedSidebarBackground { MistBackground(spansSplitView: true) } }
        .navigationTitle("Bookmarks")
        .navigationBarTitleDisplayMode(.large)
        .searchable(text: $viewModel.searchQuery, prompt: "Search")
        .onSubmit(of: .search) {
            // Results render in the list; reveal it on submit.
            onNavigate()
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
        // The bookmarks of a deleted folder do not show up in the trash on their own, but they come back when the folder
        // is restored.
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
            Text("\"\(folder.title)\" goes to the trash with its subfolders and bookmarks. Restoring the folder brings them back.")
        }
        .alert("Move selected folders to trash?", isPresented: $showBulkDeleteConfirm) {
            Button("Cancel", role: .cancel) { }
            Button("Move to trash", role: .destructive) { viewModel.deleteSelectedFolders() }
        } message: {
            Text("They go with their subfolders and bookmarks. Restoring a folder brings back what it had.")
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

    // MARK: - Sections

    private var librarySummary: String {
        let links = viewModel.totalBookmarkCount
        let folders = viewModel.folders.count
        return String(localized: "\(links) links") + " · " + String(localized: "\(folders) folders")
    }

    private var hero: some View {
        MistHeroCard(
            kicker: String(localized: "All bookmarks"),
            count: viewModel.totalBookmarkCount,
            subtitle: String(localized: "everything you've saved"),
            systemImage: "bookmark.fill",
            tint: accent,
            // Only on iPad, where the list sits next to it and the white edge shows which one is on screen. On
            // iPhone "All" is the resting state, so the hero would always carry the edge and would not look like
            // the Upcoming cards one in Deck.
            // iPad signal: `usesTintedSidebarBackground` (passed by `BookmarksSplitView`), NOT
            // `isPadLayout(horizontalSizeClass)`: the sidebar column of the `NavigationSplitView` also gets the
            // `.compact` size class on iPad, so the edge would never show up.
            isSelected: usesTintedSidebarBackground
                && viewModel.activeFilter == .all && viewModel.selectedFolder == nil
        ) {
            viewModel.navigateToRoot()
            onNavigate()
        }
    }

    /// The four quick-access shortcuts, in a grid. The labels are short ("Frequent", not "Frequently
    /// Clicked") because the long name does not fit in half a column; the enum's `displayName` is the one
    /// used in the list bar.
    private var quickAccessGrid: some View {
        let items: [(BookmarkFilterOption, String, String, Color)] = [
            (.recent, String(localized: "Recent"), "clock.arrow.circlepath", Color(hex: "0A84FF")),
            (.frequentlyClicked, String(localized: "Frequent"), "chart.line.uptrend.xyaxis", Color(hex: "FF375F")),
            (.sharedWithYou, String(localized: "Shared"), "person.2.fill", Color(hex: "30B0C7")),
            (.untagged, String(localized: "Untagged"), "tag.fill", Color(hex: "8E63E8"))
        ]
        // Two columns on iPhone; one in the iPad sidebar, which is narrow and would cut the labels.
        let columns: [GridItem] = usesTintedSidebarBackground
            ? [GridItem(.flexible())]
            : [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)]
        return LazyVGrid(columns: columns, spacing: 10) {
            ForEach(items, id: \.0) { option, label, icon, tint in
                MistQuickCard(title: label,
                              systemImage: icon,
                              tint: tint,
                              isSelected: viewModel.activeFilter == option) {
                    viewModel.selectFilter(option)
                    onNavigate()
                }
                .accessibilityIdentifier(option.testIdentifier)
            }
        }
    }

    /// "Manage": the less frequent filters, as a group of rows below the grid.
    private var manageGroup: some View {
        let s = MistScheme.current(colorScheme)
        let items: [(BookmarkFilterOption, String, Bool)] = [
            (.archived, "archivebox", false),
            (.duplicated, "doc.on.doc", false),
            (.brokenLinks, "link.badge.plus", true),
            (.trash, "trash", false)
        ]
        return MistGroup {
            ForEach(Array(items.enumerated()), id: \.element.0) { index, item in
                let (option, icon, isWarning) = item
                MistGlyphRow(title: option.displayName,
                             systemImage: icon,
                             glyphColor: isWarning ? s.warn : nil,
                             isSelected: viewModel.activeFilter == option,
                             selectionColor: accent,
                             showsTopSeparator: index > 0,
                             action: {
                                 viewModel.selectFilter(option)
                                 onNavigate()
                             }) {
                    MistDisclosure()
                }
                .accessibilityIdentifier(option.testIdentifier)
            }
        }
    }

    private var foldersGroup: some View {
        let s = MistScheme.current(colorScheme)
        return MistGroup {
            // "No folder": bookmarks that live in root only (BookmarkFilter.ROOT).
            MistGlyphRow(title: BookmarkFilterOption.noFolder.displayName,
                         systemImage: "folder.badge.questionmark",
                         glyphColor: s.tertiary,
                         glyphSize: 22,
                         isSelected: viewModel.activeFilter == .noFolder,
                         selectionColor: accent,
                         showsTopSeparator: false,
                         action: {
                             viewModel.selectFilter(.noFolder)
                             onNavigate()
                         }) {
                if let count = viewModel.folderCounts[-1], count > 0 {
                    Text("\(count)")
                        .font(.system(size: 15))
                        .foregroundStyle(s.tertiary)
                }
                MistDisclosure()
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
        }
    }

    private var tagsGroup: some View {
        let s = MistScheme.current(colorScheme)
        let filteredTags = tagSearchQuery.isEmpty
            ? viewModel.tags
            : viewModel.tags.filter { $0.localizedCaseInsensitiveContains(tagSearchQuery) }
        return MistGroup {
            if viewModel.tags.count > 5 {
                sidebarTagSearchField
                    .padding(.horizontal, 18)
                    .padding(.vertical, 12)
            }
            ForEach(Array(filteredTags.enumerated()), id: \.element) { index, tag in
                BookmarksSidebarTagRow(
                    tag: tag,
                    isSelected: viewModel.selectedTags.contains(tag),
                    count: viewModel.tagCounts[tag],
                    showsTopSeparator: index > 0 || viewModel.tags.count > 5,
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
        }
        .id(s.isDark)
    }

    /// Bulk-selection action bar (Android parity) — appears while folders are selected.
    private var bulkSelectionBar: some View {
        MistGroup(radius: MistScheme.smallRadius) {
            HStack(spacing: 0) {
                Text("\(viewModel.selectedFolderIds.count) selected")
                    .font(.system(size: 15, weight: .medium))
                    .padding(.leading, 18)
                Spacer()
                // Icon buttons (Android parity: DriveFileMove / Delete / Close), 44pt targets.
                Button { onBulkMoveFolders() } label: {
                    Image(systemName: "folder")
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Move")
                .accessibilityIdentifier("bm_bulk_move")
                Button(role: .destructive) { showBulkDeleteConfirm = true } label: {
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
            .padding(.trailing, 4)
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
    /// Does this list draw its own "+"?
    ///
    /// On **iPhone** yes: the list is the whole screen and nothing else offers to create.
    /// On **iPad** no: both panes are visible at once and the sidebar already has its "+"
    /// (with a "New bookmark" / "New folder" menu), so two identical ones would show on the same
    /// screen.
    var showsAddButton: Bool = true
    /// Large title? Yes on iPhone; no in the iPad detail pane.
    var usesLargeTitle: Bool = true

    /// Going back goes up one folder, and not out of the list. All the folders share this screen, so the system Back
    /// would leave them all at once.
    ///
    /// On iPad the views with folder cards are one tap away in the sidebar, so only a parent folder counts.
    private var canGoUp: Bool {
        viewModel.hasParentFolder || (usesLargeTitle && viewModel.enteredFolderFromFilter)
    }

    var body: some View {
        ZStack {
            MistBackground(spansSplitView: true)

            VStack(spacing: 0) {
                if usesLargeTitle {
                    // The "6 of 46 · by recently added" line. It goes in the content: with
                    // `.navigationSubtitle` the bar switches to an inline title and the large one is lost.
                    MistMetaLine(parts: summaryParts)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, MistScheme.pad + 4)
                    .padding(.top, 4)
                }

                tagChips

                // "Shared with You", Trash and the inside of a folder have folders that live in
                // `currentFolderChildren`, not `bookmarks`. Render them as cards above the list; for
                // other views this is empty.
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
        // Large title on iPhone. On iPad this same view is the detail pane of a split, where a large title
        // does not belong: there the parent passes `false`.
        .navigationBarTitleDisplayMode(usesLargeTitle ? .large : .inline)
        .navigationBarBackButtonHidden(canGoUp)
        .toolbar { toolbarContent }
        .overlay(alignment: .leading) {
            if canGoUp { backSwipeArea }
        }
    }

    /// Hiding the system Back also turns off its swipe, which is the usual way back on iPhone. A strip on the edge and
    /// not a gesture on the whole list, which would compete with its scroll.
    private var backSwipeArea: some View {
        Color.clear
            .frame(width: 16)
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 20).onEnded { drag in
                    if drag.translation.width > 60 { viewModel.navigateUp() }
                }
            )
            .accessibilityHidden(true)
    }

    /// The summary under the large title. Inside a folder it counts what is IN it
    /// ("3 folders · 1 link"): "1 of 46" would mix the folder's contents with the total for the whole
    /// account. The same in the trash and in what is shared, which are not part of that total.
    private var summaryParts: [String] {
        let links = viewModel.bookmarks.count
        if viewModel.selectedFolder != nil || [.trash, .sharedWithYou].contains(viewModel.activeFilter) {
            let folders = folderCardsForActiveFilter.count
            return [
                String(localized: "\(folders) folders"),
                String(localized: "\(links) links")
            ]
        }
        return [String(localized: "\(links) of \(viewModel.totalBookmarkCount)")] + [viewModel.effectiveOrderLabel].compactMap { $0 }
    }

    /// Folders to render as cards in the content pane:
    /// - "Shared with You" (folders shared with me) and Trash (deleted folders), whose folders
    ///   only exist in `currentFolderChildren`.
    /// - Browsing INSIDE a folder (`selectedFolder != nil`, filter is ALL): its subfolders, to go
    ///   down without going back to the sidebar's tree (same as Android's in-folder folder cards).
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
                title: String(localized: "No broken links"),
                description: String(localized: "All your bookmarks are healthy")
            )
        case .sharedWithYou:
            AppEmptyStateView(
                icon: "person.2",
                title: String(localized: "Nothing shared yet"),
                description: String(localized: "No bookmarks have been shared with you")
            )
        case .archived:
            AppEmptyStateView(
                icon: "archivebox",
                title: String(localized: "No archived bookmarks"),
                description: String(localized: "Bookmarks with a saved page archive show up here")
            )
        case .duplicated:
            AppEmptyStateView(
                icon: "doc.on.doc",
                title: String(localized: "No duplicated bookmarks"),
                description: String(localized: "No bookmarks are in multiple folders")
            )
        case .untagged:
            // No add button, like the other views computed by the server: creating a bookmark here would not
            // necessarily make it appear.
            AppEmptyStateView(
                icon: "tag.slash",
                title: String(localized: "No untagged bookmarks"),
                description: String(localized: "Every bookmark has at least one tag")
            )
        case .trash:
            AppEmptyStateView(
                icon: "trash",
                title: String(localized: "Trash is empty"),
                description: String(localized: "Deleted bookmarks land here for two months before being purged.")
            )
        default:
            if !viewModel.searchQuery.isEmpty {
                AppEmptyStateView(
                    icon: "magnifyingglass",
                    title: String(localized: "No results found"),
                    description: String(localized: "Try a different search term")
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
        if let folder = viewModel.selectedFolder, viewModel.canManageFolder(folder) {
            onAddInFolder(folder)
        } else if viewModel.activeFilter == .noFolder {
            onAddInRoot()
        } else {
            onAddGeneral()
        }
    }

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        if canGoUp {
            ToolbarItem(placement: .topBarLeading) {
                Button {
                    viewModel.navigateUp()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 17, weight: .semibold))
                }
                .accessibilityLabel("Back")
            }
        }
        ToolbarItemGroup(placement: .primaryAction) {
            // ONE "+", present in every list except the trash: `addBookmark()` decides the destination (the open
            // folder, the root for the "No folder" list, or the general sheet). Do not condition it on
            // `viewModel.selectedFolder` / `activeFilter`: a tag's list would be left without it, and since
            // `selectedFolder` arrives from the Kotlin flow after the transition, the button would pop into a
            // toolbar that has already settled.
            // Nothing is created inside the trash: the bookmark would go to the root and vanish from the screen
            // at once. Same as Android.
            if showsAddButton && !viewModel.isTrashFilter {
                Button {
                    addBookmark()
                } label: {
                    Image(systemName: "plus")
                }
                .accessibilityLabel("New bookmark")
            }

            if viewModel.isTrashFilter
                && !(viewModel.bookmarks.isEmpty && viewModel.currentFolderChildren.isEmpty) {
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

            // No sort picker where the list ignores it (same as Android).
            if viewModel.activeFilterAdmitsSort {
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
}
