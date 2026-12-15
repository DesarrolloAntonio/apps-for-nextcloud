import SwiftUI
import ComposeApp

/// The notes list (loading / empty / grid-or-list) that `NotesListView` shows on iPhone and in the
/// iPad detail pane.
struct NotesListPane<Header: View>: View {
    @ObservedObject var viewModel: NotesViewModelWrapper
    /// Highlights the selected note. Only useful where the list stays next to the open note.
    var showsSelection: Bool = false
    /// Invoked by the empty-state "create note" action.
    var onCreateNote: () -> Void
    /// What goes above the notes (the iPhone category chips). It goes INSIDE the scroll, as in Bookmarks:
    /// outside it, only the notes would scroll and the large title would not move up into the bar.
    @ViewBuilder var header: () -> Header

    /// Deleting from the row asks for confirmation, like the editor (`NoteEditorView`) and Android.
    @State private var noteToDelete: Note?

    var body: some View {
        content
            .alert(
                "Delete note",
                isPresented: Binding(
                    get: { noteToDelete != nil },
                    set: { if !$0 { noteToDelete = nil } }
                ),
                presenting: noteToDelete
            ) { note in
                Button("Cancel", role: .cancel) { noteToDelete = nil }
                Button("Delete", role: .destructive) {
                    viewModel.deleteNote(note)
                    noteToDelete = nil
                }
            } message: { note in
                // Not "permanently": Nextcloud sends the note to the Files trash, from where it can be recovered.
                // `NoteEditorView` has the same dialog.
                Text("\"\(note.title)\" will be moved to the server's trash.")
            }
            // "Change category" from the row opens the same sheet as the editor (`CategoryPickerSheet`).
            //
            // Choosing saves: whoever comes from the list expects it to be applied, not to have to
            // open the note and press save.
            .sheet(isPresented: Binding(
                get: { viewModel.showCategoryDialog },
                set: { viewModel.showCategoryDialog($0) }
            )) {
                CategoryPickerSheet(
                    categories: viewModel.categories,
                    initialCategory: viewModel.editCategory
                ) { newCategory in
                    viewModel.updateEditCategory(newCategory)
                    viewModel.saveNote()
                }
            }
    }

    @ViewBuilder
    private var content: some View {
        if viewModel.isLoading && viewModel.allNotes.isEmpty {
            VStack {
                header()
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
                    header()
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
            header()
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
                            onDelete: { noteToDelete = note },
                            onChangeCategory: {
                                viewModel.selectNote(note)
                                viewModel.startEditing(note)
                                viewModel.showCategoryDialog(true)
                            },
                            isPending: viewModel.isPending(note),
                            hasConflict: viewModel.hasConflict(note)
                        )
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            } else {
                // ONE glass group with all the notes inside, separated by hairlines, like the Bookmarks list.
                MistGroup {
                    LazyVStack(spacing: 0) {
                        ForEach(Array(viewModel.notes.enumerated()), id: \.element.id) { index, note in
                            NoteListRow(
                                note: note,
                                isSelected: showsSelection && viewModel.selectedNote?.id == note.id,
                                onTap: { viewModel.selectNote(note) },
                                onToggleFavorite: { viewModel.toggleFavorite(note) },
                                onEdit: { viewModel.startEditing(note) },
                                onDelete: { noteToDelete = note },
                                onChangeCategory: {
                                    viewModel.selectNote(note)
                                    viewModel.startEditing(note)
                                    viewModel.showCategoryDialog(true)
                                },
                                isPending: viewModel.isPending(note),
                                hasConflict: viewModel.hasConflict(note),
                                showsTopSeparator: index > 0
                            )
                        }
                    }
                }
                .padding(.vertical, 12)
            }
        }
        // The gap for the floating button goes INSIDE the scroll: a bottom padding on the `ScrollView` itself
        // does not reserve space at the end, it shrinks the scroll and cuts the last item against that edge.
        .safeAreaPadding(.bottom, 92)
        .refreshable {
            await viewModel.refresh()
        }
    }
}

extension NotesListPane where Header == EmptyView {
    init(viewModel: NotesViewModelWrapper, showsSelection: Bool = false, onCreateNote: @escaping () -> Void) {
        self.init(viewModel: viewModel, showsSelection: showsSelection, onCreateNote: onCreateNote) {
            EmptyView()
        }
    }
}
