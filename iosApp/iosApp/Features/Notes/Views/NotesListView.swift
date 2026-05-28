import SwiftUI
import ComposeApp

/// iPhone-sized Notes list. Shows the user's notes with search + sort + view-mode toggle.
/// Tapping a note pushes a `NoteEditorView` onto the navigation stack.
/// Editing/creating opens via the wrapper's editing state.
struct NotesListView: View {
    @StateObject private var viewModel = NotesViewModelWrapper()
    @State private var pushEditor: Bool = false

    var body: some View {
        ZStack {
            AppBackgroundGradient()

            VStack(spacing: 0) {
                if !viewModel.categories.isEmpty {
                    categoryChips
                        .padding(.top, 12)
                }

                if viewModel.isLoading && viewModel.allNotes.isEmpty {
                    Spacer()
                    AppLoadingView(message: AppStrings.loadingNotes)
                    Spacer()
                } else if viewModel.notes.isEmpty {
                    emptyStateScrollable
                } else {
                    notesContent
                }
            }

        }
        .navigationTitle(navigationTitle)
        .navigationBarTitleDisplayMode(.large)
        .toolbar { toolbarContent }
        .searchable(text: $viewModel.searchQuery, prompt: "Search notes")
        .onChange(of: viewModel.searchQuery) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
        .navigationDestination(isPresented: $pushEditor) {
            NoteEditorView(viewModel: viewModel)
        }
        .onChange(of: viewModel.selectedNote?.id) { _, newId in
            // When a note gets selected (or editing starts) push the editor onto the stack
            if newId != nil || viewModel.isEditing {
                pushEditor = true
            }
        }
        .onChange(of: viewModel.isEditing) { _, isEditing in
            if isEditing {
                pushEditor = true
            }
        }
        .refreshable {
            await viewModel.refresh()
        }
    }

    private var navigationTitle: String {
        if viewModel.showFavoritesOnly { return "Favorites" }
        if let cat = viewModel.selectedCategory { return cat }
        return "Notes"
    }

    private func startNew() {
        viewModel.startNewNote()
        pushEditor = true
    }

    // MARK: - Category chips

    private var categoryChips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                categoryChip(label: "All", isSelected: !viewModel.showFavoritesOnly && viewModel.selectedCategory == nil) {
                    viewModel.selectCategory(nil)
                }
                categoryChip(label: "★ Favorites", isSelected: viewModel.showFavoritesOnly) {
                    viewModel.toggleFavoritesFilter()
                }
                ForEach(viewModel.categories, id: \.self) { cat in
                    categoryChip(label: cat, isSelected: viewModel.selectedCategory == cat) {
                        viewModel.selectCategory(cat)
                    }
                }
            }
            .padding(.horizontal, 16)
        }
    }

    private func categoryChip(label: String, isSelected: Bool, onTap: @escaping () -> Void) -> some View {
        Button(action: onTap) {
            Text(label)
                .font(.caption)
                .fontWeight(.medium)
                .foregroundStyle(isSelected ? .white : .primary)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(
                    Capsule()
                        .fill(isSelected ? Color.nextcloudBlue : Color(.systemGray5))
                )
        }
    }

    // MARK: - Content

    /// Empty state wrapped in a scrollable ScrollView so pull-to-refresh works even when
    /// there are no notes. A plain VStack is not scrollable, so the outer `.refreshable`
    /// never has a scroll container to drive. GeometryReader + minHeight keeps it centered.
    private var emptyStateScrollable: some View {
        GeometryReader { proxy in
            ScrollView {
                VStack {
                    Spacer(minLength: 0)
                    if viewModel.searchQuery.isEmpty {
                        AppEmptyStateView.noNotes { startNew() }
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

    private var notesContent: some View {
        ScrollView {
            if viewModel.isGridView {
                LazyVGrid(columns: [
                    GridItem(.flexible(), spacing: 12),
                    GridItem(.flexible(), spacing: 12)
                ], spacing: 12) {
                    ForEach(viewModel.notes, id: \.id) { note in
                        NoteGridCard(
                            note: note,
                            isSelected: false,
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
                            isSelected: false,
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
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            Button {
                startNew()
            } label: {
                Image(systemName: "square.and.pencil")
            }
            .accessibilityLabel("New note")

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
