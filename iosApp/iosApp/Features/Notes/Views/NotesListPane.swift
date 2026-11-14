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
    /// Lo que va encima de las notas (los chips de categoría del iPhone). Va DENTRO del scroll, como
    /// en Bookmarks: fuera, sólo scrolleaban las notas y el título grande no subía a la barra.
    @ViewBuilder var header: () -> Header

    /// IOS-5: borrar desde la fila no pedía confirmación. El propio editor sí confirma
    /// (`NoteEditorView`) y Android confirma en las dos entradas; aquí un roce en el último ítem
    /// del menú borraba la nota en el servidor al siguiente push, sin deshacer y sin papelera.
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
                // No es "permanently": Nextcloud manda la nota a la papelera de Archivos y de
                // ahí se recupera. Este diálogo se me escapó en la primera pasada del 2026-09-02
                // —hay DOS en Notes-iOS, éste y el de `NoteEditorView`—.
                Text("\"\(note.title)\" will be moved to the server's trash.")
            }
            // IOS-31: «Change category» desde la fila no abría nada.
            //
            // El menú de la fila ponía `showCategoryDialog(true)` y ahí se acababa todo: ninguna
            // vista consumía ese estado, así que el botón existía, se pulsaba, y no pasaba
            // absolutamente nada. La hoja de categorías ya estaba escrita y en uso desde el editor
            // (`CategoryPickerSheet`); sólo faltaba presentarla también aquí.
            //
            // Al elegir se guarda: quien viene desde la lista espera que quede aplicado, no que
            // tenga que abrir la nota y darle a guardar.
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
                // UN grupo de cristal con todas las notas dentro, separadas por hairlines: lo mismo
                // que la lista de Bookmarks. Antes cada nota era una tarjeta suelta con aire alrededor.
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
        // El hueco del botón flotante va DENTRO del scroll. Estaba como `.padding(.bottom, 80)`
        // sobre el propio `ScrollView`, que no reserva espacio al final: **encoge el scroll** y deja
        // una banda muerta debajo, con el último elemento cortado a media altura contra ese borde.
        // Mismo fallo que había en Bookmarks.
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
