import SwiftUI
import ComposeApp

/// The notes list (loading / empty / grid-or-list) that `NotesListView` shows on iPhone and in the
/// iPad detail pane.
struct NotesListPane<Header: View>: View {
    @ObservedObject var viewModel: NotesViewModelWrapper
    /// Invoked by the empty-state "create note" action.
    var onCreateNote: () -> Void
    /// What goes above the notes (the iPhone category chips). It goes INSIDE the scroll, as in Bookmarks:
    /// outside it, only the notes would scroll and the large title would not move up into the bar.
    @ViewBuilder var header: () -> Header

    /// Deleting from the row asks for confirmation, like the editor (`NoteEditorView`) and Android.
    @State private var noteToDelete: Note?
    @State private var noteToCategorize: Note?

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
            .sheet(isPresented: Binding(
                get: { noteToCategorize != nil },
                set: { if !$0 { noteToCategorize = nil } }
            )) {
                if let note = noteToCategorize {
                    CategoryPickerSheet(
                        categories: viewModel.categories,
                        initialCategory: note.category
                    ) { newCategory in
                        viewModel.setCategory(note, newCategory)
                    }
                }
            }
    }

    @ViewBuilder
    private var content: some View {
        if viewModel.phase == .loading {
            VStack {
                header()
                Spacer()
                AppLoadingView(message: AppStrings.loadingNotes)
                Spacer()
            }
        } else if viewModel.phase == .failed {
            centered {
                AppEmptyStateView.loadFailed(viewModel.uiState.error) { Task { await viewModel.refresh() } }
            }
        } else if viewModel.notes.isEmpty {
            centered { emptyState }
        } else {
            list
        }
    }

    /// Why there is nothing to show, which is not always that there are no notes.
    @ViewBuilder
    private var emptyState: some View {
        switch viewModel.uiState.emptyReason {
        case .noSearchResults:
            AppEmptyStateView(
                icon: "magnifyingglass",
                title: String(localized: "No results found"),
                description: String(localized: "No notes match your search")
            )
        case .noFavorites:
            AppEmptyStateView(
                icon: "star",
                title: String(localized: "No favorites yet"),
                description: String(localized: "Mark notes as favorite to see them here")
            )
        case .noCategoryNotes:
            AppEmptyStateView(
                icon: "tag",
                title: String(localized: "No notes in \"\(categoryName)\""),
                description: String(localized: "Notes in this category will appear here"),
                actionTitle: AppStrings.createNote,
                onAction: onCreateNote
            )
        // Swift asks for this case because the enum is Kotlin's: `.noNotes`.
        default:
            AppEmptyStateView.noNotes { onCreateNote() }
        }
    }

    /// The ones without a category have an empty name.
    private var categoryName: String {
        let name = viewModel.selectedCategory ?? ""
        return name.isEmpty ? String(localized: "Uncategorized") : name
    }

    /// What goes in the place of the notes, wrapped in a scrollable ScrollView so pull-to-refresh works even
    /// when there are no notes. A plain VStack is not scrollable, so `.refreshable`
    /// never fires. GeometryReader + minHeight keeps the content vertically centered.
    private func centered(@ViewBuilder _ message: () -> some View) -> some View {
        let message = message()
        return GeometryReader { proxy in
            ScrollView {
                VStack {
                    header()
                    Spacer(minLength: 0)
                    message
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
                            onTap: { viewModel.selectNote(note) },
                            onToggleFavorite: { viewModel.toggleFavorite(note) },
                            onEdit: { viewModel.startEditing(note) },
                            onDelete: { noteToDelete = note },
                            onChangeCategory: { noteToCategorize = note },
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
                                onTap: { viewModel.selectNote(note) },
                                onToggleFavorite: { viewModel.toggleFavorite(note) },
                                onEdit: { viewModel.startEditing(note) },
                                onDelete: { noteToDelete = note },
                                onChangeCategory: { noteToCategorize = note },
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
        .safeAreaPadding(.bottom, 40)
        .refreshable {
            await viewModel.refresh()
        }
    }
}
