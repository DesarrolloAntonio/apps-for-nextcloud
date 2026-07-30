import SwiftUI
import ComposeApp

// MARK: - ViewModel Wrapper

/// Thin wrapper that observes Kotlin `NotesViewModel` state and exposes it to SwiftUI.
/// Mirrors the BookmarksViewModelWrapper / NewsViewModelWrapper pattern.
@MainActor
class NotesViewModelWrapper: ObservableObject {
    @Published private(set) var uiState: NotesUiState
    @Published var searchQuery: String = ""
    /// IOS-30: lo último que este campo mandó hacia arriba, para no tragarse su propio eco.
    private var lastSentSearchQuery: String = ""

    private let viewModel: NotesViewModel
    private var uiStateCancellable: Cancellable?

    // MARK: - Computed properties

    var notes: [Note] { Array(uiState.notes) }
    var allNotes: [Note] { Array(uiState.allNotes) }
    var categories: [String] { Array(uiState.categories) }
    var selectedNote: Note? { uiState.selectedNote }
    var selectedCategory: String? { uiState.selectedCategory }
    var showFavoritesOnly: Bool { uiState.showFavoritesOnly }
    var isLoading: Bool { uiState.isLoading }
    var isEditing: Bool { uiState.isEditing }
    var editTitle: String { uiState.editTitle }
    var editContent: String { uiState.editContent }
    /// IOS-30: identidad de lo que se está editando; el editor se resincroniza cuando cambia.
    var editingNoteId: Int32? { uiState.editingNoteId?.int32Value }
    var editCategory: String { uiState.editCategory }
    // A12/N14: settable + @Published so a view can bind `.errorAlert(error:)` and
    // the framework can clear it on dismiss (mirrors News/Bookmarks). A computed
    // get-only property could not back a Binding, so Notes errors were swallowed.
    @Published var error: String?
    var snackbarMessage: String? { uiState.snackbarMessage }
    var showDeleteDialog: Bool { uiState.showDeleteDialog }
    var showCategoryDialog: Bool { uiState.showCategoryDialog }
    var isGridView: Bool { uiState.viewMode == .grid }

    var sortBy: NoteSortOption {
        switch uiState.sortBy {
        case .lastModified: return .lastModified
        case .titleAsc: return .titleAsc
        case .titleDesc: return .titleDesc
        default: return .lastModified
        }
    }

    /// Total counts for sidebar badges.
    var allNotesCount: Int { allNotes.count }
    var favoritesCount: Int { allNotes.filter { $0.favorite }.count }
    func countForCategory(_ category: String) -> Int {
        allNotes.filter { $0.category == category }.count
    }

    /// Offline-first (F2): queued pending sync changes + deferred-412 conflicts.
    var pendingSyncCount: Int { Int(uiState.pendingSyncCount) }
    var conflictCount: Int { Int(uiState.conflictCount) }
    var conflicts: [Note] { Array(uiState.conflicts) }

    /// Phone list style (Compact chips vs Sidebar categories), persisted in the shared VM.
    var listStyle: NotesListStyle { uiState.listStyle }

    // MARK: - Init

    init() {
        let initialState = NotesUiState(
            notes: [],
            allNotes: [],
            categories: [],
            selectedNote: nil,
            selectedCategory: nil,
            searchQuery: "",
            isLoading: true,
            isRefreshing: false,
            error: nil,
            showFavoritesOnly: false,
            sortBy: .lastModified,
            viewMode: .list,
            isEditing: false,
            // COMMON-6: id de la nota en edición, independiente de selectedNote. Los valores por
            // defecto de Kotlin no cruzan a Obj-C, así que este init hay que mantenerlo a mano
            // cada vez que NotesUiState gana un campo.
            editingNoteId: nil,
            editTitle: "",
            editContent: "",
            editCategory: "",
            showDeleteDialog: false,
            showCategoryDialog: false,
            snackbarMessage: nil,
            pendingSyncCount: 0,
            conflictCount: 0,
            conflicts: [],
            // iOS only ships the Compact style today (F3 = iOS Sidebar is pending); the
            // field exists because it's shared state, but iOS ignores it.
            listStyle: NotesListStyle.compact
        )
        self.uiState = initialState
        self.viewModel = KoinHelper.shared.getNotesViewModel()
        observeState()
    }

    private func observeState() {
        let wrapper = KoinIOSHelperKt.koinHelper.observeNotesUiState()
        uiStateCancellable = wrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.uiState = state
                // IOS-30: NO reescribir el campo de búsqueda con el eco de lo que acabamos de
                // mandar. Subía al ViewModel de Kotlin y volvía con retardo: escribiendo rápido,
                // el eco de "abc" llegaba cuando ya habías tecleado "abcd" y te comía la letra.
                // Sólo se adopta si de verdad viene un valor distinto del que este campo envió.
                if state.searchQuery != self?.lastSentSearchQuery {
                    self?.searchQuery = state.searchQuery
                    self?.lastSentSearchQuery = state.searchQuery
                }
                self?.error = state.error
            }
        }
    }

    deinit {
        uiStateCancellable?.cancel()
    }

    // MARK: - Actions

    func refresh() async {
        viewModel.loadNotes()
        // IOS-19: esperar a que termine de verdad, no medio segundo a ciegas.
        await awaitLoadingFinished { [weak self] in self?.isLoading ?? false }
    }

    /// Drain queued offline changes now (tapped from the sync badge).
    func syncNow() {
        viewModel.loadNotes()
    }

    /// Resolve a deferred-412 conflict on a note with the user's chosen strategy.
    func resolveConflict(noteId: Int32, resolution: NoteConflictResolution) {
        viewModel.resolveConflict(noteId: noteId, resolution: resolution)
    }

    func selectNote(_ note: Note?) {
        viewModel.selectNote(note: note)
    }

    func selectCategory(_ category: String?) {
        viewModel.selectCategory(category: category)
    }

    func toggleFavoritesFilter() {
        viewModel.toggleFavoritesFilter()
    }

    func updateSearchQuery(_ query: String) {
        // IOS-30: se apunta lo que se manda para reconocer el eco cuando vuelva.
        lastSentSearchQuery = query
        viewModel.updateSearchQuery(query: query)
    }

    func toggleViewMode() {
        let next: NoteViewMode = isGridView ? .list : .grid
        viewModel.updateViewMode(viewMode: next)
    }

    func updateSortBy(_ sort: NoteSortOption) {
        let kotlinSort: NoteSortBy
        switch sort {
        case .lastModified: kotlinSort = .lastModified
        case .titleAsc: kotlinSort = .titleAsc
        case .titleDesc: kotlinSort = .titleDesc
        }
        viewModel.updateSortBy(sortBy: kotlinSort)
    }

    func toggleFavorite(_ note: Note) {
        viewModel.toggleFavorite(note: note)
    }

    /// Flip the persisted phone list style (Compact <-> Sidebar). The state observer
    /// updates `listStyle`, which re-routes NotesPhoneRootView.
    func toggleListStyle() {
        let next: NotesListStyle = (uiState.listStyle == .compact) ? .sidebar : .compact
        viewModel.setNotesListStyle(style: next)
    }

    // MARK: - Editing

    func startNewNote() {
        viewModel.startNewNote()
    }

    func startEditing(_ note: Note) {
        viewModel.startEditing(note: note)
    }

    func updateEditTitle(_ title: String) {
        viewModel.updateEditTitle(title: title)
    }

    func updateEditContent(_ content: String) {
        viewModel.updateEditContent(content: content)
    }

    func updateEditCategory(_ category: String) {
        viewModel.updateEditCategory(category: category)
    }

    func saveNote() {
        viewModel.saveNote()
    }

    func cancelEditing() {
        viewModel.cancelEditing()
    }

    /// IOS-33: salir del editor guardando. Es lo que hace el gesto de volver atrás; `cancelEditing`
    /// se reserva para el botón «Cancel», que sí es tirar el borrador a propósito.
    func closeEditorSaving() {
        viewModel.closeEditorSaving()
    }

    // MARK: - Delete + Category dialogs

    func showDeleteDialog(_ show: Bool) {
        viewModel.showDeleteDialog(show: show)
    }

    func deleteSelectedNote() {
        guard let id = selectedNote?.id else { return }
        viewModel.deleteNote(noteId: id)
    }

    func deleteNote(_ note: Note) {
        viewModel.deleteNote(noteId: note.id)
    }

    func showCategoryDialog(_ show: Bool) {
        viewModel.showCategoryDialog(show: show)
    }

    func clearSnackbar() {
        viewModel.clearSnackbar()
    }
}
