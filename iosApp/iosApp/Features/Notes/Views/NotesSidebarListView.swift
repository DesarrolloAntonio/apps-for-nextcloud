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

    /// Carga inicial: está pidiendo al servidor y todavía no hay nada en caché que enseñar.
    /// Mientras dure, los contadores se ocultan —un «0» ahí no es un dato, es una mentira— y se
    /// enseña una fila de progreso.
    private var isInitialLoad: Bool { viewModel.isLoading && viewModel.allNotes.isEmpty }

    var body: some View {
        ZStack {
            // El mismo degradado teñido que News: `AppBackgroundGradient()` en modo oscuro es casi
            // negro y las filas se perdían dentro.
            LinearGradient(
                colors: themeManager.gradientColors,
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            List {
                // Quick Access: All notes + Favorites (hero cards, like the iPad sidebar).
                Section {
                    AppHeroFilterCard(
                        title: "All notes",
                        subtitle: "Everything you've written",
                        icon: "note.text",
                        tint: accent,
                        count: isInitialLoad ? nil : viewModel.allNotesCount,
                        isSelected: false,
                        showChevron: true
                    ) {
                        viewModel.selectCategory(nil)
                        pushList = true
                    }

                    AppHeroFilterCard(
                        title: "Favorites",
                        subtitle: "Your starred notes",
                        icon: "star.fill",
                        tint: .orange,
                        count: isInitialLoad ? nil : viewModel.favoritesCount,
                        isSelected: false,
                        showChevron: true
                    ) {
                        viewModel.toggleFavoritesFilter()
                        pushList = true
                    }
                }
                .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
                .listRowBackground(Color.clear)
                .listRowSeparator(.hidden)


                // El usuario entra, el servidor tarda unos segundos, y hasta ahora esta pantalla no
                // decía NADA: sólo las dos tarjetas con un 0 y ninguna categoría. Parecía que la
                // cuenta estaba vacía, no que estuviera cargando. Reportado en un iPhone real.
                if isInitialLoad {
                    Section {
                        HStack(spacing: 10) {
                            ProgressView()
                            Text(AppStrings.loadingNotes)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding(.vertical, 12)
                    }
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
                }

                if !viewModel.categories.isEmpty {
                    Section {
                        ForEach(viewModel.categories, id: \.self) { category in
                            NotesSidebarCategoryRow(
                                category: category,
                                isSelected: false,
                                count: viewModel.countForCategory(category),
                                onSelect: {
                                    viewModel.selectCategory(category)
                                    pushList = true
                                }
                            )
                        }
                    } header: {
                        Text("Categories")
                    }
                }
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)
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
            // List-style toggle (Sidebar -> Compact).
            Button {
                onToggleStyle()
            } label: {
                Image(systemName: "rectangle.grid.1x2")
            }
            .accessibilityLabel("Switch to compact view")

            // Offline-first (F2): sync + conflict indicators on the home (sidebar) toolbar.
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
        }
    }
}
