import SwiftUI
import ComposeApp

/// iPad split view for Notes.
/// Sidebar: Quick Access filters (All, Favorites) + Categories
/// Detail: the notes list, with the editor **pushed** on top when one is picked.
///
/// Two columns and not three: three do not fit in the 820 pt of a portrait iPad, so iPadOS hides the
/// sidebar on its own and only brings it back overlaid on the list (`columnVisibility = .all` is a
/// request that the system rewrites when there is no room).
///
/// The editor is pushed over the list like on iPhone, by reusing `NotesListView`, which already has
/// that navigation worked out, including save-on-back.
struct NotesSplitView: View {
    @Environment(\.appAccent) private var accent
    var onDismiss: (() -> Void)?

    @StateObject private var viewModel = NotesViewModelWrapper()
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var showConflicts: Bool = false

    /// Same as in `NotesSidebarListView`: nothing cached to show yet.
    private var isInitialLoad: Bool { viewModel.isLoading && viewModel.allNotes.isEmpty }

    var body: some View {
        // The shared ViewModel only reports how writes went through `snackbarMessage`. See
        // `AppSnackbar`.
        snackbarContent
            .appSnackbar(message: viewModel.snackbarMessage) { viewModel.clearSnackbar() }
    }

    @ViewBuilder
    private var snackbarContent: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            sidebarContent
        } detail: {
            // The same list as on iPhone, with its editor push and save-on-back. No chips, because the
            // categories are already in the sidebar.
            NavigationStack {
                NotesListView(
                    viewModel: viewModel,
                    showChips: false,
                    rootTitle: String(localized: "All notes"),
                    // The ⚠️ is already in the sidebar; here it would be the second one.
                    showConflictsButton: false,
                    usesLargeTitle: false
                )
            }
        }
        .navigationSplitViewStyle(.balanced)
        // A single background for all panes: with one per pane there is a cut at the divider.
        .mistSharedCanvas(tint: nil)
        .errorAlert(viewModel.error) { viewModel.dismissError() }
        .sheet(isPresented: $showConflicts) {
            NoteConflictSheetView(viewModel: viewModel, isPresented: $showConflicts)
        }
    }

    // MARK: - Sidebar

    /// Choosing a filter goes back to the list, so with the editor open it is closed first, saving.
    private func show(_ filter: () -> Void) {
        if viewModel.isEditing { viewModel.closeEditorSaving() }
        filter()
    }

    /// Same structure as the Bookmarks sidebar (hero, "Quick access", glass groups) instead of
    /// a `List(.sidebar)`, which adds double the margin and draws the header and the rows its own way.
    private var sidebarContent: some View {
        ScrollView {
            VStack(spacing: 0) {
                MistHeroCard(
                    kicker: String(localized: "All notes"),
                    count: isInitialLoad ? 0 : Int(viewModel.allNotesCount),
                    subtitle: String(localized: "everything you've written"),
                    systemImage: "note.text",
                    tint: accent,
                    isSelected: !viewModel.showFavoritesOnly && viewModel.selectedCategory == nil
                ) {
                    show { viewModel.selectCategory(nil) }
                }
                .padding(.horizontal, MistScheme.pad)
                .padding(.top, 8)
                .padding(.bottom, 26)

                MistGroupLabel(String(localized: "Quick access"))
                MistQuickCard(
                    title: String(localized: "Favorites"),
                    systemImage: "star.fill",
                    tint: .orange,
                    count: isInitialLoad ? nil : Int(viewModel.favoritesCount),
                    isSelected: viewModel.showFavoritesOnly
                ) {
                    show { viewModel.showFavorites() }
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

                // The guard ALSO looks at uncategorised notes: with no categories the whole section would
                // disappear and those notes could only be reached through "All notes".
                if !viewModel.categories.isEmpty || viewModel.uncategorizedCount > 0 {
                    MistGroupLabel(String(localized: "Categories"))
                    MistGroup {
                        ForEach(Array(viewModel.categories.enumerated()), id: \.element) { index, category in
                            NotesSidebarCategoryRow(
                                category: category,
                                isSelected: viewModel.selectedCategory == category,
                                count: viewModel.countForCategory(category),
                                showsTopSeparator: index > 0,
                                onSelect: { show { viewModel.selectCategory(category) } }
                            )
                        }
                        if viewModel.uncategorizedCount > 0 {
                            NotesSidebarCategoryRow(
                                category: String(localized: "Uncategorized"),
                                // "" is the sentinel for "no category"; nil would be "all".
                                isSelected: viewModel.selectedCategory == "",
                                count: viewModel.uncategorizedCount,
                                icon: "tag.slash.fill",
                                showsTopSeparator: !viewModel.categories.isEmpty,
                                onSelect: { show { viewModel.selectCategory("") } }
                            )
                        }
                    }
                }
            }
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
        // No background of its own (like Deck). The system sidebar is glass and what is behind it
        // shows through; an opaque background here would cover it.
        .navigationTitle("Notes")
        .navigationBarTitleDisplayMode(.inline)
        // NO `.searchable` here: both columns are visible at once on iPad and `NotesListView` already has
        // its own, bound to `$viewModel.searchQuery`. Two of them on the same state would mirror each
        // other. The one next to the notes stays, because the results appear in that column.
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
