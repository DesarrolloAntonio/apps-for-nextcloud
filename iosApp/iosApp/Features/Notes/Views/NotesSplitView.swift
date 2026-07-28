import SwiftUI
import ComposeApp

/// iPad split view for Notes using NavigationSplitView.
/// Sidebar: Quick Access filters (All, Favorites) + Categories
/// Middle: List of filtered notes (shared `NotesListPane`)
/// Detail: NoteEditorView (viewer / editor)
struct NotesSplitView: View {
    var onDismiss: (() -> Void)?

    @StateObject private var viewModel = NotesViewModelWrapper()
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var showConflicts: Bool = false

    var body: some View {
        // IOS-4: los VM compartidos solo reportan las escrituras por `snackbarMessage` y ninguna
        // vista lo leía. Ver `AppSnackbar`.
        snackbarContent
            .appSnackbar(message: viewModel.snackbarMessage) { viewModel.clearSnackbar() }
    }

    @ViewBuilder
    private var snackbarContent: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            sidebarContent
        } content: {
            notesListContent
        } detail: {
            NavigationStack {
                NoteEditorView(viewModel: viewModel)
            }
            .id(viewModel.selectedNote?.id ?? Int32(0))
        }
        .navigationSplitViewStyle(.balanced)
        .errorAlert(error: $viewModel.error)
        .sheet(isPresented: $showConflicts) {
            NoteConflictSheetView(viewModel: viewModel, isPresented: $showConflicts)
        }
    }

    // MARK: - Sidebar

    private var sidebarContent: some View {
        List {
            // Hero filter cards (matches News/Deck pattern)
            Section {
                AppHeroFilterCard(
                    title: "All notes",
                    subtitle: "Everything you've written",
                    icon: "note.text",
                    tint: AppColors.nextcloudBlue,
                    count: viewModel.allNotesCount,
                    isSelected: !viewModel.showFavoritesOnly && viewModel.selectedCategory == nil,
                    showChevron: false
                ) {
                    viewModel.selectCategory(nil)
                }

                AppHeroFilterCard(
                    title: "Favorites",
                    subtitle: "Your starred notes",
                    icon: "star.fill",
                    tint: .orange,
                    count: viewModel.favoritesCount,
                    isSelected: viewModel.showFavoritesOnly,
                    showChevron: false
                ) {
                    viewModel.toggleFavoritesFilter()
                }
            }
            .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)

            if !viewModel.categories.isEmpty {
                Section {
                    ForEach(viewModel.categories, id: \.self) { category in
                        NotesSidebarCategoryRow(
                            category: category,
                            isSelected: viewModel.selectedCategory == category,
                            count: viewModel.countForCategory(category),
                            onSelect: { viewModel.selectCategory(category) }
                        )
                    }
                } header: {
                    Text("Categories")
                }
            }
        }
        .listStyle(.sidebar)
        .scrollContentBackground(.hidden)
        .background(AppBackgroundGradient())
        .navigationTitle("Notes")
        .navigationBarTitleDisplayMode(.large)
        .searchable(text: $viewModel.searchQuery, prompt: "Search")
        .onChange(of: viewModel.searchQuery) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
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
        // Offline-first (F2): sync + conflict indicators on the iPad sidebar (home) toolbar.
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

    // MARK: - Notes list (middle column)

    private var notesListContent: some View {
        ZStack {
            AppBackgroundGradient()

            NotesListPane(
                viewModel: viewModel,
                showsSelection: true,
                onCreateNote: { viewModel.startNewNote() }
            )
        }
        .navigationTitle(middleTitle)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Menu {
                    Button {
                        viewModel.toggleViewMode()
                    } label: {
                        SwiftUI.Label(viewModel.isGridView ? "List view" : "Grid view",
                              systemImage: viewModel.isGridView ? "list.bullet" : "square.grid.2x2")
                    }

                    Menu {
                        ForEach(NoteSortOption.allCases) { option in
                            Button {
                                viewModel.updateSortBy(option)
                            } label: {
                                HStack {
                                    Text(option.displayName)
                                    if viewModel.sortBy == option {
                                        Image(systemName: "checkmark")
                                    }
                                }
                            }
                        }
                    } label: {
                        SwiftUI.Label("Sort by", systemImage: "arrow.up.arrow.down")
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                }
                .accessibilityLabel("More options")
            }
        }
    }

    private var middleTitle: String {
        if viewModel.showFavoritesOnly { return "Favorites" }
        if let cat = viewModel.selectedCategory { return cat }
        return "All notes"
    }
}
