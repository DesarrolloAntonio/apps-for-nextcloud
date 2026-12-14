import SwiftUI
import ComposeApp

/// iPad split view for Notes.
/// Sidebar: Quick Access filters (All, Favorites) + Categories
/// Detail: the notes list, with the editor **pushed** on top when one is picked.
///
/// **Why there are TWO columns and not three.** Notes was the only section with three
/// (sidebar + list + detail), and that caused two problems: on a **portrait** iPad three columns
/// do not fit in 820 pt, so iPadOS hid the sidebar on its own (it had to be pulled out with the
/// button) and it could only come back **overlaid** on the list. `columnVisibility
/// = .all` does not fix it: it is a request that the system rewrites when there is no room.
///
/// With two columns the problem goes away at the root and Notes behaves like Deck, News and Bookmarks,
/// which were always two. The editor is pushed over the list just like on iPhone; in fact
/// `NotesListView` is reused, which already has that navigation worked out, including save-on-back.
struct NotesSplitView: View {
    @Environment(\.appAccent) private var accent
    var onDismiss: (() -> Void)?

    @EnvironmentObject private var themeManager: ThemeManager
    @StateObject private var viewModel = NotesViewModelWrapper()
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var showConflicts: Bool = false

    /// See the note in `NotesSidebarListView`: the sidebar had the same gap.
    private var isInitialLoad: Bool { viewModel.isLoading && viewModel.allNotes.isEmpty }

    var body: some View {
        // The shared view models only report writes through `snackbarMessage` and no
        // view read it. See `AppSnackbar`.
        snackbarContent
            .appSnackbar(message: viewModel.snackbarMessage) { viewModel.clearSnackbar() }
    }

    @ViewBuilder
    private var snackbarContent: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            sidebarContent
        } detail: {
            // `NotesListView` is the same list as on iPhone: it already has the editor push,
            // save-on-back and reopening the same note sorted out. No chips, because the
            // categories are already in the sidebar.
            NavigationStack {
                NotesListView(
                    viewModel: viewModel,
                    showChips: false,
                    rootTitle: "All notes",
                    // The ⚠️ is already in the sidebar; here it would be the second one.
                    showConflictsButton: false,
                    usesLargeTitle: false
                )
            }
        }
        .navigationSplitViewStyle(.balanced)
        // A single background for all panes: with one per pane there was a cut at the divider.
        .mistSharedCanvas(tint: nil)
        .errorAlert(error: $viewModel.error)
        .sheet(isPresented: $showConflicts) {
            NoteConflictSheetView(viewModel: viewModel, isPresented: $showConflicts)
        }
    }

    // MARK: - Sidebar

    /// Same structure as the Bookmarks sidebar (hero, "Quick access", glass groups) instead of
    /// a `List(.sidebar)`: the native list added double the margin and drew the header and the
    /// rows its own way, and Notes was the only sidebar that did not look like the other three.
    private var sidebarContent: some View {
        ScrollView {
            VStack(spacing: 0) {
                MistHeroCard(
                    kicker: "All notes",
                    count: isInitialLoad ? 0 : Int(viewModel.allNotesCount),
                    subtitle: "everything you've written",
                    systemImage: "note.text",
                    tint: accent,
                    isSelected: !viewModel.showFavoritesOnly && viewModel.selectedCategory == nil
                ) {
                    viewModel.selectCategory(nil)
                }
                .padding(.horizontal, MistScheme.pad)
                .padding(.top, 8)
                .padding(.bottom, 26)

                MistGroupLabel("Quick access")
                MistQuickCard(
                    title: "Favorites",
                    systemImage: "star.fill",
                    tint: .orange,
                    count: isInitialLoad ? nil : Int(viewModel.favoritesCount),
                    isSelected: viewModel.showFavoritesOnly
                ) {
                    viewModel.toggleFavoritesFilter()
                }
                .padding(.horizontal, MistScheme.pad)
                .padding(.bottom, 26)

                if isInitialLoad {
                    HStack(spacing: 10) {
                        ProgressView()
                        Text(AppStrings.loadingNotes)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .center)
                    .padding(.vertical, 12)
                    .padding(.bottom, 14)
                }

                // The guard ALSO looks at loose notes: with no categories but with uncategorised notes the
                // whole section used to disappear and those notes could only be reached through
                // "All notes" (the same bug Android fixed earlier).
                if !viewModel.categories.isEmpty || viewModel.uncategorizedCount > 0 {
                    MistGroupLabel("Categories")
                    MistGroup {
                        ForEach(Array(viewModel.categories.enumerated()), id: \.element) { index, category in
                            NotesSidebarCategoryRow(
                                category: category,
                                isSelected: viewModel.selectedCategory == category,
                                count: viewModel.countForCategory(category),
                                showsTopSeparator: index > 0,
                                onSelect: { viewModel.selectCategory(category) }
                            )
                        }
                        if viewModel.uncategorizedCount > 0 {
                            NotesSidebarCategoryRow(
                                category: "Uncategorized",
                                // "" is the sentinel for "no category"; nil would be "all".
                                isSelected: viewModel.selectedCategory == "",
                                count: viewModel.uncategorizedCount,
                                icon: "tag.slash.fill",
                                showsTopSeparator: !viewModel.categories.isEmpty,
                                onSelect: { viewModel.selectCategory("") }
                            )
                        }
                    }
                }
            }
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
        // No background of its own (like Deck). The system sidebar is glass and what is behind it
        // shows through; an opaque background here covered it.
        .navigationTitle("Notes")
        // In the bar, like "Boards", "Bookmarks" and "News": the large title was only on Notes.
        .navigationBarTitleDisplayMode(.inline)
        // NO `.searchable` here. On iPad both columns are visible at once and `NotesListView`
        // (the iPhone one, reused as the right pane) already has its own bound to
        // `$viewModel.searchQuery`. With both on the same state there were two mirrored
        // bars: you typed in one and the other filled itself in.
        //
        // The one in the right pane stays because that is where the notes are: you type and the results
        // appear in that same column. This sidebar lists categories, and a "Search" above
        // categories suggests it searches categories.
        .toolbar { sidebarToolbarContent }
        .refreshable {
            await viewModel.refresh()
        }
    }

    @ToolbarContentBuilder
    private var sidebarToolbarContent: some ToolbarContent {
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
        // Offline-first: sync + conflict indicators on the iPad sidebar (home) toolbar.
        if viewModel.pendingSyncCount > 0 {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    viewModel.syncNow()
                } label: {
                    Image(systemName: "arrow.triangle.2.circlepath")
                }
                .accessibilityLabel("Sync pending changes")
            }
        }
        if viewModel.conflictCount > 0 {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    showConflicts = true
                } label: {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .foregroundStyle(.orange)
                }
                .accessibilityLabel("Sync conflicts")
            }
        }
        ToolbarItem(placement: .topBarTrailing) {
            Button {
                viewModel.startNewNote()
            } label: {
                Image(systemName: "square.and.pencil")
            }
            .accessibilityLabel("New note")
        }
    }

}
