import SwiftUI
import ComposeApp

/// iPhone-sized Notes list. Category chips on top + the shared `NotesListPane`.
/// Tapping a note pushes a `NoteEditorView` onto the navigation stack.
struct NotesListView: View {
    @Environment(\.appAccent) private var accent
    @ObservedObject var viewModel: NotesViewModelWrapper
    @EnvironmentObject private var themeManager: ThemeManager
    /// Compact entry shows the category chips; the Sidebar drill-in hides them.
    var showChips: Bool = true
    /// Set on the Compact entry screen only → renders a "switch to Sidebar" toolbar button.
    var onToggleStyle: (() -> Void)? = nil
    /// Title when there is no filter. On iPhone the list **is** the section, so "Notes"; on iPad the
    /// sidebar is already called "Notes" and repeating it in the next pane looks odd.
    var rootTitle: String = "Notes"
    /// The iPad already shows the conflicts ⚠️ in the sidebar, and this list lives in the next pane:
    /// without this, two identical warnings appeared at once.
    var showConflictsButton: Bool = true
    /// Large title? Yes on iPhone; no in the iPad detail pane, same as Bookmarks.
    var usesLargeTitle: Bool = true
    @State private var pushEditor: Bool = false
    @State private var showConflicts: Bool = false

    var body: some View {
        // The chips go inside the list's scroll (`header`), not above it: this way the whole screen
        // scrolls and the large title moves up into the bar, as in Bookmarks.
        NotesListPane(
            viewModel: viewModel,
            showsSelection: false,
            onCreateNote: { startNew() }
        ) {
            if showChips && !viewModel.categories.isEmpty {
                categoryChips
                    .padding(.top, 12)
            }
        }
        // The same tinted gradient as News: `AppBackgroundGradient()` in dark mode is almost black and
        // the rows got lost in it.
        .background { MistBackground(spansSplitView: true) }
        .navigationTitle(navigationTitle)
        .navigationBarTitleDisplayMode(usesLargeTitle ? .large : .inline)
        .toolbar { toolbarContent }
        .searchable(text: $viewModel.searchQuery, prompt: "Search notes")
        .onChange(of: viewModel.searchQuery) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
        .navigationDestination(isPresented: $pushEditor) {
            NoteEditorView(viewModel: viewModel)
        }
        .onChange(of: viewModel.selectedNote?.id) { oldId, newId in
            // iPad: picking a category, "Favorites" or "All notes" in the sidebar while a note is open. The
            // ViewModel drops `selectedNote` but keeps `isEditing`, so the editor stayed on top with the
            // note's text and the title "New note". Changing filter means going back to the list: the editor
            // is popped and the `onChange(of: pushEditor)` below saves and cleans up. It also applies to the
            // viewer (not editing), which used to go blank. For a new note `selectedNote` was already `nil`,
            // so it doesn't enter.
            if oldId != nil && newId == nil && pushEditor
                && (!viewModel.isEditing || viewModel.editingNoteId != nil) {
                pushEditor = false
                return
            }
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
        .onChange(of: pushEditor) { _, isPushed in
            // N11/T0.1: when the editor is popped, clear the selection (and any
            // in-progress edit) so re-tapping the SAME note changes selectedNote.id
            // again and re-triggers the push. Without this, re-opening the same note
            // did nothing because the id never changed. Resetting isEditing first
            // avoids a re-push loop (selectNote(nil) would otherwise re-fire while
            // isEditing was still true).
            if !isPushed {
                // Going back SAVES. It used to call `cancelEditing()`, and the edge-drag gesture (the normal way
                // back on iPhone) threw away everything typed, without asking or warning.
                if viewModel.isEditing { viewModel.closeEditorSaving() }
                viewModel.selectNote(nil)
            }
        }
        .errorAlert(error: $viewModel.error)
        .sheet(isPresented: $showConflicts) {
            NoteConflictSheetView(viewModel: viewModel, isPresented: $showConflicts)
        }
    }

    private var navigationTitle: String {
        if viewModel.showFavoritesOnly { return "Favorites" }
        // "" is the sentinel for "no category": without this case the title was empty when coming
        // from the "Uncategorized" sidebar row. Android already told them apart.
        if let cat = viewModel.selectedCategory { return cat.isEmpty ? "Uncategorized" : cat }
        return rootTitle
    }

    private func startNew() {
        viewModel.startNewNote()
        pushEditor = true
    }

    // MARK: - Category chips

    private var categoryChips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                // Quick filters — tinted so they read as special, not as categories
                quickFilterChip(label: "All", icon: "note.text", tint: accent,
                                isSelected: !viewModel.showFavoritesOnly && viewModel.selectedCategory == nil) {
                    viewModel.selectCategory(nil)
                }
                quickFilterChip(label: "Favorites", icon: "star.fill", tint: .orange,
                                isSelected: viewModel.showFavoritesOnly) {
                    viewModel.toggleFavoritesFilter()
                }

                if !viewModel.categories.isEmpty || viewModel.uncategorizedCount > 0 {
                    Divider()
                        .frame(height: 20)
                        .padding(.horizontal, 2)
                }

                // Categories — neutral, with a tag icon
                ForEach(viewModel.categories, id: \.self) { cat in
                    categoryChip(label: cat, isSelected: viewModel.selectedCategory == cat) {
                        viewModel.selectCategory(cat)
                    }
                }

                // Uncategorized notes need their own filter here too: the sidebar already had its row, but the
                // Compact style is the phone's default and they were only reachable through "All".
                if viewModel.uncategorizedCount > 0 {
                    // "" is the sentinel for "no category"; nil means "all".
                    categoryChip(label: "Uncategorized", isSelected: viewModel.selectedCategory == "") {
                        viewModel.selectCategory("")
                    }
                }
            }
            .padding(.horizontal, 16)
        }
    }

    /// Quick filter (All / Favorites): its own accent colour so Favorites reads
    /// as a special filter rather than just another category.
    private func quickFilterChip(label: String, icon: String, tint: Color, isSelected: Bool, onTap: @escaping () -> Void) -> some View {
        Button(action: onTap) {
            HStack(spacing: 4) {
                Image(systemName: icon)
                    .font(.caption2)
                Text(label)
                    .font(.caption)
                    .fontWeight(.semibold)
            }
            .foregroundStyle(isSelected ? .white : tint)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(
                Capsule().fill(isSelected ? tint : tint.opacity(0.15))
            )
        }
    }

    /// Category chip: neutral styling with a tag icon.
    private func categoryChip(label: String, isSelected: Bool, onTap: @escaping () -> Void) -> some View {
        Button(action: onTap) {
            HStack(spacing: 4) {
                Image(systemName: "tag")
                    .font(.caption2)
                Text(label)
                    .font(.caption)
                    .fontWeight(.medium)
            }
            .foregroundStyle(isSelected ? .white : .primary)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(
                Capsule().fill(isSelected ? accent : Color(.systemGray5))
            )
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            // List-style toggle (Compact -> Sidebar). Only on the Compact entry screen.
            if let onToggleStyle {
                Button {
                    onToggleStyle()
                } label: {
                    Image(systemName: "sidebar.left")
                }
                .accessibilityLabel("Switch to sidebar view")
            }

            // Offline-first: global sync + conflict indicators on the home toolbar,
            // matching iOS News and the Android Notes home.
            if viewModel.pendingSyncCount > 0 {
                Button {
                    viewModel.syncNow()
                } label: {
                    Image(systemName: "arrow.triangle.2.circlepath")
                        .symbolEffect(.bounce, value: viewModel.pendingSyncCount)
                }
                .accessibilityLabel("Sync pending changes")
            }
            if showConflictsButton && viewModel.conflictCount > 0 {
                Button {
                    showConflicts = true
                } label: {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .foregroundStyle(.orange)
                        .symbolEffect(.bounce, value: viewModel.conflictCount)
                }
                .accessibilityLabel("Sync conflicts")
            }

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

/// Resolution tray for notes parked in a deferred 412 conflict (offline-first).
/// Each note was edited both on the server and on this device; the local edit is
/// preserved and the server's version stashed until the user picks per note.
/// "Keep both" is the safe, non-destructive default.
struct NoteConflictSheetView: View {
    @ObservedObject var viewModel: NotesViewModelWrapper
    @Binding var isPresented: Bool
    /// Note being resolved right now, to show the indicator and prevent a double tap.
    @State private var resolving: Int32? = nil
    /// "Keep mine" deletes the server's version and can't be undone; Android confirms first, so iOS
    /// does too.
    @State private var confirmKeepMine: Int32? = nil
    /// "Keep server" discards what you wrote on this device: it is confirmed too (as on Android).
    @State private var confirmKeepServer: Int32? = nil

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Text("These notes changed on the server and on this device. " +
                         "Choose which version to keep for each.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                // If resolving failed, the message went to the list's snackbar, which sits BELOW this sheet: the
                // user saw nothing.
                if let error = viewModel.resolveConflictError {
                    Section {
                        Label(error, systemImage: "exclamationmark.triangle.fill")
                            .foregroundStyle(.red)
                            .font(.subheadline)
                    }
                }
                ForEach(viewModel.conflicts, id: \.id) { conflict in
                    Section(conflict.title.isEmpty ? "Untitled note" : conflict.title) {
                        // BOTH versions. With only the title, choosing which one to keep was a blind choice in the only
                        // action of the app that can destroy text.
                        ConflictVersion(label: "Yours", body: conflict.localContent)
                        ConflictVersion(label: "Server", body: conflict.remoteContent)

                        // Resolving a conflict is a network call and can take a while. With no signal, the user taps
                        // "Keep mine" and can't tell whether anything happened: they stare at the screen for 20-30 s
                        // until a message shows up.
                        if resolving == conflict.id {
                            HStack(spacing: 8) {
                                ProgressView()
                                Text("Resolving…").foregroundStyle(.secondary)
                            }
                        } else {
                            Button("Keep mine") {
                                confirmKeepMine = conflict.id
                            }
                            Button("Keep server") {
                                confirmKeepServer = conflict.id
                            }
                            Button("Keep both") {
                                resolving = conflict.id
                                viewModel.resolveConflict(noteId: conflict.id, resolution: .keepBoth)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Sync conflicts")
            .navigationBarTitleDisplayMode(.inline)
            .confirmationDialog(
                "Keeping yours deletes the server version. This can't be undone.",
                isPresented: Binding(get: { confirmKeepMine != nil }, set: { if !$0 { confirmKeepMine = nil } }),
                titleVisibility: .visible
            ) {
                Button("Delete server version", role: .destructive) {
                    if let id = confirmKeepMine {
                        resolving = id
                        viewModel.resolveConflict(noteId: id, resolution: .keepLocal)
                    }
                    confirmKeepMine = nil
                }
                Button("Cancel", role: .cancel) { confirmKeepMine = nil }
            }
            .confirmationDialog(
                "Keeping the server version deletes yours. This can't be undone.",
                isPresented: Binding(get: { confirmKeepServer != nil }, set: { if !$0 { confirmKeepServer = nil } }),
                titleVisibility: .visible
            ) {
                Button("Delete mine", role: .destructive) {
                    if let id = confirmKeepServer {
                        resolving = id
                        viewModel.resolveConflict(noteId: id, resolution: .keepRemote)
                    }
                    confirmKeepServer = nil
                }
                Button("Cancel", role: .cancel) { confirmKeepServer = nil }
            }
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { isPresented = false }
                }
            }
            .onChange(of: viewModel.conflictCount) { _, count in
                if count == 0 { isPresented = false }
            }
            .onChange(of: viewModel.snackbarMessage) { _, message in
                // If the resolution failed, the message arrives through the snackbar and the note stays in the
                // list: the buttons must come back instead of leaving the spinner spinning.
                if message != nil { resolving = nil }
            }
        }
    }
}

/// A glimpse of one of the two conflicting versions. Truncated: it is for deciding, not reading.
private struct ConflictVersion: View {
    let label: String
    let body_: String

    init(label: String, body: String) {
        self.label = label
        self.body_ = body
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.caption)
                .foregroundStyle(Color.accentColor)
            Text(body_.isEmpty ? "(empty)" : body_)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(4)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
