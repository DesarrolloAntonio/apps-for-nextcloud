import SwiftUI
import ComposeApp

/// iPhone-sized Notes list. Category chips on top + the shared `NotesListPane`.
/// Tapping a note pushes a `NoteEditorView` onto the navigation stack.
struct NotesListView: View {
    @Environment(\.appAccent) private var accent
    @ObservedObject var viewModel: NotesViewModelWrapper
    /// Compact entry shows the category chips; the Sidebar drill-in hides them.
    var showChips: Bool = true
    /// Set on the Compact entry screen only → renders a "switch to Sidebar" toolbar button.
    var onToggleStyle: (() -> Void)? = nil
    /// Title when there is no filter. On iPhone the list **is** the section, so "Notes"; on iPad the
    /// sidebar is already called "Notes" and repeating it in the next pane looks odd.
    var rootTitle: String = String(localized: "Notes")
    /// The iPad already shows the conflicts ⚠️ in the sidebar, next to this list: without this, two
    /// identical warnings would show at once.
    var showConflictsButton: Bool = true
    /// Large title? Yes on iPhone; no in the iPad detail pane, same as Bookmarks.
    var usesLargeTitle: Bool = true
    @State private var pushEditor: Bool = false
    /// From the moment the editor starts to go until it is gone. Nothing pushes it meanwhile: SwiftUI holds the
    /// `onChange` of a covered list and delivers them when it comes back, so the note that was saved in the editor
    /// would be taken for one just selected, and the editor would be pushed while it leaves.
    @State private var isEditorLeaving = false
    @State private var showConflicts: Bool = false

    var body: some View {
        // The chips go inside the list's scroll (`header`), not above it: this way the whole screen
        // scrolls and the large title moves up into the bar, as in Bookmarks.
        NotesListPane(
            viewModel: viewModel,
            onCreateNote: { startNew() }
        ) {
            // Also without categories: "All" is the way out of a category that has just lost its last note.
            if showChips {
                categoryChips
                    .padding(.top, 12)
            }
        }
        .background { MistBackground(spansSplitView: true) }
        .navigationTitle(navigationTitle)
        .navigationBarTitleDisplayMode(usesLargeTitle ? .large : .inline)
        .toolbar { toolbarContent }
        .searchable(text: $viewModel.searchQuery, prompt: "Search notes")
        .navigationDestination(isPresented: $pushEditor) {
            NoteEditorView(viewModel: viewModel)
                // Once it has gone, and not as soon as the way back starts: if what it shows changes halfway, SwiftUI
                // also takes away this list and the user ends up in Home.
                .onDisappear {
                    guard !pushEditor else { return }
                    // Going back SAVES: the edge-drag gesture is the normal way back on iPhone, and it must not throw
                    // away what was typed.
                    if viewModel.isEditing { viewModel.closeEditorSaving() }
                    // Or tapping the SAME note again would not change `selectedNote.id`, which is what pushes it.
                    viewModel.selectNote(nil)
                    isEditorLeaving = false
                }
        }
        // Before the other two, which run in this order.
        .onChange(of: pushEditor) { _, isPushed in
            isEditorLeaving = !isPushed
        }
        .onChange(of: viewModel.selectedNote?.id) { oldId, newId in
            // iPad: picking a category, "Favorites" or "All notes" in the sidebar while a note is open drops
            // `selectedNote` but keeps `isEditing`. Changing filter means going back to the list, so the editor is
            // popped, also when only viewing, and its `onDisappear` saves and cleans up. With a new note
            // `selectedNote` is already `nil`: that one is closed by the sidebar, and it leaves through `isEditing`.
            if oldId != nil && newId == nil && pushEditor
                && (!viewModel.isEditing || viewModel.editingNoteId != nil) {
                pushEditor = false
                return
            }
            // When a note gets selected (or editing starts) push the editor onto the stack
            if (newId != nil || viewModel.isEditing) && !isEditorLeaving {
                pushEditor = true
            }
        }
        // `initial`: the "New note" of the categories screen pushes this list with the editor already open.
        .onChange(of: viewModel.isEditing, initial: true) { _, isEditing in
            if isEditing {
                if !isEditorLeaving { pushEditor = true }
            } else if viewModel.selectedNote == nil {
                // Closed without a note to read: a new one that was deleted elsewhere, or that a filter closed.
                pushEditor = false
            }
        }
        .sheet(isPresented: $showConflicts) {
            NoteConflictSheetView(viewModel: viewModel, isPresented: $showConflicts)
        }
    }

    private var navigationTitle: String {
        if viewModel.showFavoritesOnly { return String(localized: "Favorites") }
        // "" is the sentinel for "no category": without this case the title would be empty when coming
        // from the "Uncategorized" sidebar row.
        if let cat = viewModel.selectedCategory { return cat.isEmpty ? String(localized: "Uncategorized") : cat }
        return rootTitle
    }

    private func startNew() {
        // The editor is pushed when the edit starts: before that it would show "No note selected" for a moment.
        viewModel.startNewNote()
    }

    // MARK: - Category chips

    private var categoryChips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                // Quick filters — tinted so they read as special, not as categories
                quickFilterChip(label: String(localized: "notes.all", defaultValue: "All"), icon: "note.text", tint: accent,
                                isSelected: !viewModel.showFavoritesOnly && viewModel.selectedCategory == nil) {
                    viewModel.selectCategory(nil)
                }
                quickFilterChip(label: String(localized: "Favorites"), icon: "star.fill", tint: .orange,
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

                // Uncategorized notes need their own filter here too: the Compact style is the phone's default and
                // without it they are only reachable through "All".
                if viewModel.uncategorizedCount > 0 {
                    // "" is the sentinel for "no category"; nil means "all".
                    categoryChip(label: String(localized: "Uncategorized"), isSelected: viewModel.selectedCategory == "") {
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
    /// "Keep mine" deletes the server's version and can't be undone; Android confirms first, so iOS
    /// does too.
    @State private var confirmKeepMine: Int32? = nil
    /// "Keep server" discards what you wrote on this device: it is confirmed too (as on Android).
    @State private var confirmKeepServer: Int32? = nil

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Text(String(localized: """
                        These notes changed on the server and on this device. \
                        Choose which version to keep for each.
                        """))
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                // The error is drawn here because the list's snackbar sits BELOW this sheet and would not be seen.
                if let error = viewModel.resolveConflictError {
                    Section {
                        Label(error, systemImage: "exclamationmark.triangle.fill")
                            .foregroundStyle(.red)
                            .font(.subheadline)
                    }
                }
                ForEach(viewModel.conflicts, id: \.id) { conflict in
                    Section(conflict.title.isEmpty ? String(localized: "Untitled note") : conflict.title) {
                        // BOTH versions: choosing from the title alone would be blind, and this can destroy text.
                        ConflictVersion(label: String(localized: "Yours"), body: conflict.localContent)
                        ConflictVersion(label: String(localized: "Server"), body: conflict.remoteContent)

                        // Resolving a conflict is a network call and can take 20-30 s: without an indicator the user
                        // can't tell whether the tap did anything. The ViewModel says when it ends: seen from here, a
                        // resolution that fails changes nothing.
                        if viewModel.resolvingConflictId == conflict.id {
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
                .foregroundStyle(.tint)
            Text(body_.isEmpty ? String(localized: "(empty)") : body_)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(4)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
