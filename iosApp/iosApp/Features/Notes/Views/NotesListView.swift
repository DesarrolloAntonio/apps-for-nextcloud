import SwiftUI
import ComposeApp

/// iPhone-sized Notes list. Category chips on top + the shared `NotesListPane`.
/// Tapping a note pushes a `NoteEditorView` onto the navigation stack.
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

                NotesListPane(
                    viewModel: viewModel,
                    showsSelection: false,
                    onCreateNote: { startNew() }
                )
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
