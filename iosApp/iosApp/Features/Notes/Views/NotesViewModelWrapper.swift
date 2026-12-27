import SwiftUI
import ComposeApp

// MARK: - ViewModel Wrapper

/// The state of the shared `NotesViewModel`, and what can be done with it.
@MainActor
class NotesViewModelWrapper: KotlinState<NotesUiState> {
    /// The text of the search field. It goes up at once, so it only differs from the ViewModel's when that one has
    /// changed it: see `take`.
    @Published var searchQuery: String {
        didSet {
            if searchQuery != oldValue { viewModel.updateSearchQuery(query: searchQuery) }
        }
    }
    @Published private var failure = FailureNotice()

    private let viewModel: NotesViewModel

    // MARK: - Computed properties

    var notes: [Note] { Array(uiState.notes) }
    var allNotes: [Note] { Array(uiState.allNotes) }
    var categories: [String] { Array(uiState.categories) }
    var selectedNote: Note? { uiState.selectedNote }
    /// Not uploaded yet: its row carries the "Pending" mark, like the Deck boards.
    func isPending(_ note: Note) -> Bool { uiState.pendingNoteIds.contains(KotlinInt(int: note.id)) }
    /// In conflict: its row carries "Conflict", as on Android.
    func hasConflict(_ note: Note) -> Bool { uiState.conflicts.contains { $0.note.id == note.id } }
    var selectedCategory: String? { uiState.selectedCategory }
    var showFavoritesOnly: Bool { uiState.showFavoritesOnly }
    var isLoading: Bool { uiState.isLoading }
    var isEditing: Bool { uiState.isEditing }
    var editTitle: String { uiState.editTitle }
    var editContent: String { uiState.editContent }
    var editingNoteId: Int32? { uiState.editingNoteId?.int32Value }
    /// Changes when the text of the editor is set from outside, and not by typing.
    var editorTextVersion: Int32 { uiState.editorTextVersion }
    var editCategory: String { uiState.editCategory }
    /// The note in the editor is shared with you without write permission. It is known a moment after opening it,
    /// when its detail arrives.
    var isEditedNoteReadOnly: Bool { uiState.editedNote?.readonly ?? false }
    /// There is nothing to save, which the server rejects.
    var isDraftBlank: Bool { uiState.isDraftBlank }
    var error: String? { failure.alert }

    /// A category with nothing in it is neither loading nor a failure: only not having any note at all is.
    var phase: ListPhase {
        let hasNone = uiState.allNotes.isEmpty
        return listPhase(
            hasContent: !uiState.notes.isEmpty,
            isLoading: isLoading && hasNone,
            hasFailed: uiState.error != nil && hasNone
        )
    }

    var snackbarMessage: String? { uiState.snackbarMessage?.localized }
    var showDeleteDialog: Bool { uiState.showDeleteDialog }
    var isGridView: Bool { uiState.viewMode == .grid }

    var sortBy: NoteSortOption {
        switch uiState.sortBy {
        case .lastModified: return .lastModified
        case .titleAsc: return .titleAsc
        case .titleDesc: return .titleDesc
        default: return .lastModified
        }
    }

    /// Whether the list is showing this category: `nil` is all the notes, and an empty name the ones without a category.
    func isShowing(_ category: String?) -> Bool { uiState.isShowing(category: category) }

    // The counts go through all the notes, and typing in the editor changes the state with each key. So they are counted
    // when somebody draws them, once per state.
    private var countsOfState: NoteCounts?
    private var counts: NoteCounts {
        if let countsOfState { return countsOfState }
        let counts = NoteCountsKt.countNotes(notes: uiState.allNotes)
        countsOfState = counts
        return counts
    }

    /// Total counts for sidebar badges.
    var allNotesCount: Int { Int(counts.all) }
    var favoritesCount: Int { Int(counts.favorites) }
    /// Notes without a category, which have their own "Uncategorized" row.
    var uncategorizedCount: Int { Int(counts.uncategorized) }
    func countForCategory(_ category: String) -> Int {
        // As an `NSDictionary`: see `BookmarksViewModelWrapper.count(ofTag:)`.
        let byCategory = counts.byCategory as NSDictionary
        return (byCategory[category] as? NSNumber)?.intValue ?? 0
    }

    /// Offline-first: queued pending sync changes + deferred-412 conflicts.
    var pendingSyncCount: Int { Int(uiState.pendingSyncCount) }
    var conflictCount: Int { Int(uiState.conflictCount) }
    /// With both versions of each note: the tray shows them so the user does not choose blind.
    var conflicts: [NoteConflict] { Array(uiState.conflicts) }
    /// Which note is being resolved right now.
    var resolvingConflictId: Int32? { uiState.resolvingConflictId?.int32Value }
    /// Error of the last resolution, to draw it INSIDE the sheet.
    var resolveConflictError: String? { uiState.resolveConflictError?.localized }

    /// Phone list style (Compact chips vs Sidebar categories), persisted in the shared VM.
    /// Kept apart from `uiState` ON PURPOSE: the change has to be synchronous so it can be wrapped in
    /// `withAnimation`. Through `uiState` the new value arrives later, outside the animation
    /// transaction, and the button bar jumps. See `toggleListStyle()`.
    @Published private(set) var listStyle: NotesListStyle

    // MARK: - Init

    init() {
        let helper = KoinIOSHelperKt.koinHelper
        viewModel = KoinHelper.shared.getNotesViewModel()
        // This object lives as long as the screen; the Kotlin ViewModel, as long as the session. It goes before reading
        // the state, which then already says that it is loading.
        viewModel.onScreenOpened()
        let opening = helper.openingNotesUiState()
        searchQuery = opening.searchQuery
        // The saved one from the first frame: it chooses the screen, and with the wrong one the button bar would stretch
        // and shrink on entering the section.
        listStyle = opening.listStyle
        super.init(helper.observeNotesUiState(), opening: opening)
    }

    override func take(_ new: NotesUiState) {
        countsOfState = nil
        super.take(new)
        failure.take(new.error, isLoad: true, phase: phase)
        // Compared with what the ViewModel has NOW and not with this state, which is already late: taking back the
        // echo of what was typed would eat letters.
        if now.searchQuery != searchQuery { searchQuery = now.searchQuery }
        // Normally it already matches, because `toggleListStyle()` changes it immediately. This only covers the style
        // changing through another path (another screen, or startup).
        if new.listStyle != listStyle { listStyle = new.listStyle }
    }

    // MARK: - Actions

    func dismissError() {
        failure = FailureNotice()
        viewModel.clearError()
    }

    func refresh() async {
        viewModel.loadNotes()
        // Wait for it to really finish.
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

    func showFavorites() {
        viewModel.showFavorites(only: true)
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

    /// From the list, without opening the note.
    func setCategory(_ note: Note, _ category: String) {
        viewModel.setCategory(note: note, category: category)
    }

    /// Flips the phone list style (Compact <-> Sidebar), which re-routes NotesPhoneRootView, and
    /// persists it.
    func toggleListStyle() {
        let next: NotesListStyle = (listStyle == .compact) ? .sidebar : .compact
        // Locally first and inside the animation, so the button bar animates the change from 1 to 3 (or
        // back) instead of jumping. Kotlin only persists; its echo arrives later and already matches, so the
        // observer does not touch it again.
        withAnimation(.snappy) { listStyle = next }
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

    /// Leave the editor, saving. This is what the back gesture does and the only way out: there is no
    /// "Cancel" button, since with autosave it would cancel nothing (the text is already on the server).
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

    func clearSnackbar() {
        viewModel.clearSnackbar()
    }
}
