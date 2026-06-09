import SwiftUI
import ComposeApp

/// Shared notes list (loading / empty / grid-or-list), used by both the iPhone
/// `NotesListView` and the iPad `NotesSplitView` middle column. This is the part
/// that used to be duplicated in both files.
struct NotesListPane: View {
    @ObservedObject var viewModel: NotesViewModelWrapper
    /// iPad highlights the selected note; iPhone pushes instead, so no highlight.
    var showsSelection: Bool = false
    /// Invoked by the empty-state "create note" action.
    var onCreateNote: () -> Void

    var body: some View {
        if viewModel.isLoading && viewModel.allNotes.isEmpty {
            VStack {
                Spacer()
                AppLoadingView(message: AppStrings.loadingNotes)
                Spacer()
            }
        } else if viewModel.notes.isEmpty {
            emptyState
        } else {
            list
        }
    }

    /// Empty state wrapped in a scrollable ScrollView so pull-to-refresh works even
    /// when there are no notes. A plain VStack is not scrollable, so `.refreshable`
    /// never fires. GeometryReader + minHeight keeps the content vertically centered.
    private var emptyState: some View {
        GeometryReader { proxy in
            ScrollView {
                VStack {
                    Spacer(minLength: 0)
                    if viewModel.searchQuery.isEmpty {
                        AppEmptyStateView.noNotes { onCreateNote() }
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

    private var list: some View {
        ScrollView {
            if viewModel.isGridView {
                LazyVGrid(columns: [
                    GridItem(.flexible(), spacing: 12),
                    GridItem(.flexible(), spacing: 12)
                ], spacing: 12) {
                    ForEach(viewModel.notes, id: \.id) { note in
                        NoteGridCard(
                            note: note,
                            isSelected: showsSelection && viewModel.selectedNote?.id == note.id,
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
                            isSelected: showsSelection && viewModel.selectedNote?.id == note.id,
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
