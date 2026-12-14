import SwiftUI
import ComposeApp

/// Shared notes list (loading / empty / grid-or-list), used by both the iPhone
/// `NotesListView` and the iPad `NotesSplitView` middle column. This is the part
/// that used to be duplicated in both files.
struct NotesListPane<Header: View>: View {
    @ObservedObject var viewModel: NotesViewModelWrapper
    /// iPad highlights the selected note; iPhone pushes instead, so no highlight.
    var showsSelection: Bool = false
    /// Invoked by the empty-state "create note" action.
    var onCreateNote: () -> Void
    /// What goes above the notes (the iPhone category chips). It goes INSIDE the scroll, as
    /// in Bookmarks: outside it, only the notes scrolled and the large title did not move up into the bar.
    @ViewBuilder var header: () -> Header

    /// Deleting from the row did not ask for confirmation. The editor does confirm
    /// (`NoteEditorView`) and Android confirms in both entry points; here a brush against the last menu
    /// item deleted the note on the server at the next push, with no undo and no trash.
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
                // Not "permanently": Nextcloud sends the note to the Files trash, from
                // where it can be recovered. There are TWO of these dialogs in Notes on iOS: this one and the one in
                // `NoteEditorView`.
                Text("\"\(note.title)\" will be moved to the server's trash.")
            }
            // "Change category" from the row did not open anything.
            //
            // The row menu set `showCategoryDialog(true)` and that was it: no view consumed that
            // state, so the button existed, could be tapped, and did absolutely nothing. The category sheet
            // was already written and in use from the editor (`CategoryPickerSheet`); it only
            // needed to be presented here too.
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
                // ONE glass group with all the notes inside, separated by hairlines: the same as
                // the Bookmarks list. Each note used to be a loose card with space around it.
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
        // The gap for the floating button goes INSIDE the scroll. It used to be `.padding(.bottom, 80)`
        // on the `ScrollView` itself, which does not reserve space at the end: it **shrinks the scroll** and leaves
        // a dead band below, with the last item cut off halfway against that edge.
        // Same fault Bookmarks had.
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
