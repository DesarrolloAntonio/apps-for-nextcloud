import SwiftUI
import ComposeApp

/// iPad split view for Notes using NavigationSplitView.
/// Sidebar: Quick Access filters (All, Favorites) + Categories
/// Middle: List of filtered notes
/// Detail: NoteEditorView (viewer / editor)
struct NotesSplitView: View {
    var onDismiss: (() -> Void)?

    @StateObject private var viewModel = NotesViewModelWrapper()
    @State private var columnVisibility: NavigationSplitViewVisibility = .all

    var body: some View {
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

            VStack(spacing: 0) {
                if viewModel.isLoading && viewModel.allNotes.isEmpty {
                    Spacer()
                    AppLoadingView(message: AppStrings.loadingNotes)
                    Spacer()
                } else if viewModel.notes.isEmpty {
                    emptyStateScrollable
                } else {
                    notesScrollView
                }
            }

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

    /// Empty state wrapped in a scrollable ScrollView so pull-to-refresh works even when
    /// there are no notes. A plain VStack is not scrollable, so `.refreshable` never fires
    /// (the user would otherwise have to relaunch the app to pick up notes created elsewhere).
    /// GeometryReader + minHeight keeps the empty content vertically centered.
    private var emptyStateScrollable: some View {
        GeometryReader { proxy in
            ScrollView {
                VStack {
                    Spacer(minLength: 0)
                    if viewModel.searchQuery.isEmpty {
                        AppEmptyStateView.noNotes { viewModel.startNewNote() }
                    } else {
                        AppEmptyStateView(
                            icon: "magnifyingglass",
                            title: "No results found",
                            description: "No notes match your search"
                        )
                    }
                    Spacer(minLength: 0)
                }
                .frame(minWidth: proxy.size.width, minHeight: proxy.size.height)
            }
            .refreshable {
                await viewModel.refresh()
            }
        }
    }

    private var notesScrollView: some View {
        ScrollView {
            if viewModel.isGridView {
                LazyVGrid(columns: [
                    GridItem(.flexible(), spacing: 12),
                    GridItem(.flexible(), spacing: 12)
                ], spacing: 12) {
                    ForEach(viewModel.notes, id: \.id) { note in
                        NoteGridCard(
                            note: note,
                            isSelected: viewModel.selectedNote?.id == note.id,
                            onTap: { viewModel.selectNote(note) },
                            onToggleFavorite: { viewModel.toggleFavorite(note) },
                            onEdit: { viewModel.startEditing(note) },
                            onDelete: { viewModel.deleteNote(note) },
                            onChangeCategory: {
                                viewModel.selectNote(note)
                                viewModel.startEditing(note)
                                viewModel.showCategoryDialog(true)
                            }
                        )
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(viewModel.notes, id: \.id) { note in
                        NoteListRow(
                            note: note,
                            isSelected: viewModel.selectedNote?.id == note.id,
                            onTap: { viewModel.selectNote(note) },
                            onToggleFavorite: { viewModel.toggleFavorite(note) },
                            onEdit: { viewModel.startEditing(note) },
                            onDelete: { viewModel.deleteNote(note) },
                            onChangeCategory: {
                                viewModel.selectNote(note)
                                viewModel.startEditing(note)
                                viewModel.showCategoryDialog(true)
                            }
                        )
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            }
        }
        .padding(.bottom, 80)
        .refreshable {
            await viewModel.refresh()
        }
    }
}
