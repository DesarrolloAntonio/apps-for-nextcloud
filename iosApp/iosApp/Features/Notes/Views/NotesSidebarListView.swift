import SwiftUI
import ComposeApp

/// iPhone "Sidebar" style for Notes: a categories screen (Quick Access + categories)
/// that drills into the shared notes list. Parity with the Android Sidebar style; the
/// user flips between this and the Compact chips view from the toolbar. On iPad the
/// NavigationSplitView is used instead, so this is phone-only.
struct NotesSidebarListView: View {
    @Environment(\.appAccent) private var accent
    @EnvironmentObject private var themeManager: ThemeManager
    @ObservedObject var viewModel: NotesViewModelWrapper
    /// Renders the "switch to Compact" toolbar button.
    var onToggleStyle: () -> Void

    @State private var pushList: Bool = false
    @State private var showConflicts: Bool = false

    /// Initial load: it is asking the server and there is nothing cached to show yet. While it
    /// lasts, the counters are hidden (a "0" there is not data, it is a lie) and a progress row is
    /// shown.
    private var isInitialLoad: Bool { viewModel.isLoading && viewModel.allNotes.isEmpty }

    var body: some View {
        ZStack {
            // The same tinted gradient as News: `AppBackgroundGradient()` in dark mode is almost
            // black and the rows got lost in it.
            MistBackground()

            ScrollView {
                VStack(spacing: 0) {
                    // Same header as the iPad sidebar and the Bookmarks root on iPhone: an "All notes"
                    // hero and "Quick access" with Favorites. It used to be two loose rows, and it was
                    // the only iPhone root without a hero.
                    // No selected outline: on iPhone the hero is the entry point, not a state (same
                    // rule as Bookmarks).
                    MistHeroCard(
                        kicker: "All notes",
                        count: isInitialLoad ? 0 : Int(viewModel.allNotesCount),
                        subtitle: "everything you've written",
                        systemImage: "note.text",
                        tint: accent,
                        isSelected: false
                    ) {
                        viewModel.selectCategory(nil)
                        pushList = true
                    }
                    .padding(.horizontal, MistScheme.pad)
                    .padding(.bottom, 26)

                    MistGroupLabel("Quick access")
                    MistQuickCard(
                        title: "Favorites",
                        systemImage: "star.fill",
                        tint: .orange,
                        count: isInitialLoad ? nil : Int(viewModel.favoritesCount),
                        isSelected: false
                    ) {
                        // `toggle`: if it was already set (coming back from the favorites list), it
                        // would turn it off. It is forced to "set" by clearing first.
                        if viewModel.showFavoritesOnly { viewModel.selectCategory(nil) }
                        viewModel.toggleFavoritesFilter()
                        pushList = true
                    }
                    .padding(.horizontal, MistScheme.pad)
                    .padding(.bottom, 26)

                    // The user enters, the server takes a few seconds, and this screen used to say
                    // NOTHING: only the two cards with a 0 and no category. It looked like the account
                    // was empty, not like it was loading.
                    if isInitialLoad {
                        HStack(spacing: 10) {
                            ProgressView()
                            Text(AppStrings.loadingNotes)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding(.vertical, 12)
                        .padding(.bottom, 14)
                    }

                    // Same as on iPad: the guard also looks at notes without a category, or those notes
                    // get no entry of their own.
                    if !viewModel.categories.isEmpty || viewModel.uncategorizedCount > 0 {
                        MistGroupLabel("Categories")
                        MistGroup {
                            ForEach(Array(viewModel.categories.enumerated()), id: \.element) { index, category in
                                NotesSidebarCategoryRow(
                                    category: category,
                                    isSelected: false,
                                    count: viewModel.countForCategory(category),
                                    showsTopSeparator: index > 0,
                                    onSelect: {
                                        viewModel.selectCategory(category)
                                        pushList = true
                                    }
                                )
                            }
                            if viewModel.uncategorizedCount > 0 {
                                NotesSidebarCategoryRow(
                                    category: "Uncategorized",
                                    isSelected: false,
                                    count: viewModel.uncategorizedCount,
                                    icon: "tag.slash.fill",
                                    showsTopSeparator: !viewModel.categories.isEmpty,
                                    onSelect: {
                                        // "" is the sentinel for "no category".
                                        viewModel.selectCategory("")
                                        pushList = true
                                    }
                                )
                            }
                        }
                    }
                }
                .padding(.top, 8)
                .padding(.bottom, 40)
            }
            .scrollIndicators(.hidden)
        }
        .navigationTitle("Notes")
        .navigationBarTitleDisplayMode(.large)
        .toolbar { toolbarContent }
        .navigationDestination(isPresented: $pushList) {
            // Drill-in: the shared list without chips (the filter was picked here).
            NotesListView(viewModel: viewModel, showChips: false)
        }
        .errorAlert(error: $viewModel.error)
        .sheet(isPresented: $showConflicts) {
            NoteConflictSheetView(viewModel: viewModel, isPresented: $showConflicts)
        }
    }

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            // The view button goes FIRST, same as in `NotesListView`: it used to go after the pencil
            // and jumped around when the view changed. Same order in both: view, sync, conflicts,
            // new note.
            Button {
                onToggleStyle()
            } label: {
                Image(systemName: "rectangle.grid.1x2")
            }
            .accessibilityLabel("Switch to compact view")

            // Offline-first: sync + conflict indicators on the home (sidebar) toolbar.
            if viewModel.pendingSyncCount > 0 {
                Button {
                    viewModel.syncNow()
                } label: {
                    Image(systemName: "arrow.triangle.2.circlepath")
                }
                .accessibilityLabel("Sync pending changes")
            }
            if viewModel.conflictCount > 0 {
                Button {
                    showConflicts = true
                } label: {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .foregroundStyle(.orange)
                }
                .accessibilityLabel("Sync conflicts")
            }

            // Create a note from HERE. In the Sidebar style this is the phone's entry screen and it
            // had neither a "+" nor a FAB, so creating a note meant going into a category first.
            // Android has it (`AppCreateFab` in `NotesSidebarPaneContent`).
            //
            // It pushes the list: `NotesListView` already reacts to `isEditing` by opening the
            // editor, so after coming back from the editor you stay in the list, which is where you
            // want to be.
            Button {
                viewModel.startNewNote()
                pushList = true
            } label: {
                Image(systemName: "square.and.pencil")
            }
            .accessibilityLabel("New note")
        }
    }
}
