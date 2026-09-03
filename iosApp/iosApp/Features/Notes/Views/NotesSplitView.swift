import SwiftUI
import ComposeApp

/// iPad split view for Notes.
/// Sidebar: Quick Access filters (All, Favorites) + Categories
/// Detail: la lista de notas, y el editor **empujado** encima al elegir una.
///
/// **IOS-64 / IOS-65 — por qué son DOS columnas y no tres.** Notes era la única sección con tres
/// (barra lateral + lista + detalle), y de ahí venían los dos fallos: en el iPad **vertical** no
/// caben tres columnas en 820 pt, así que iPadOS escondía la barra lateral por su cuenta —había que
/// sacarla con el botón— y sólo podía volver **superpuesta** encima de la lista. `columnVisibility
/// = .all` no lo arregla: es una petición que el sistema reescribe cuando no hay sitio.
///
/// Con dos columnas el problema desaparece de raíz y Notes se comporta como Deck, News y Bookmarks,
/// que siempre fueron de dos. El editor se empuja sobre la lista igual que en el iPhone —de hecho
/// se reutiliza `NotesListView`, que ya trae esa navegación depurada, incluido el guardar-al-volver
/// de `IOS-33`.
struct NotesSplitView: View {
    @Environment(\.appAccent) private var accent
    var onDismiss: (() -> Void)?

    @EnvironmentObject private var themeManager: ThemeManager
    @StateObject private var viewModel = NotesViewModelWrapper()
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var showConflicts: Bool = false

    /// Ver la nota en `NotesSidebarListView`: la barra lateral tenía el mismo hueco.
    private var isInitialLoad: Bool { viewModel.isLoading && viewModel.allNotes.isEmpty }

    var body: some View {
        // IOS-4: los VM compartidos solo reportan las escrituras por `snackbarMessage` y ninguna
        // vista lo leía. Ver `AppSnackbar`.
        snackbarContent
            .appSnackbar(message: viewModel.snackbarMessage) { viewModel.clearSnackbar() }
    }

    @ViewBuilder
    private var snackbarContent: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            sidebarContent
        } detail: {
            // `NotesListView` es la misma lista del iPhone: trae el push del editor, el
            // guardar-al-volver y el reabrir-la-misma-nota ya resueltos. Sin chips, porque las
            // categorías ya están en la barra lateral.
            NavigationStack {
                NotesListView(
                    viewModel: viewModel,
                    showChips: false,
                    rootTitle: "All notes",
                    // El ⚠️ ya está en la barra lateral; aquí sería el segundo.
                    showConflictsButton: false
                )
            }
        }
        .navigationSplitViewStyle(.balanced)
        .errorAlert(error: $viewModel.error)
        .sheet(isPresented: $showConflicts) {
            NoteConflictSheetView(viewModel: viewModel, isPresented: $showConflicts)
        }
    }

    // MARK: - Sidebar

    private var sidebarContent: some View {
        List {
            // Hero filter cards (matches News/Deck pattern)
            Section {
                AppHeroFilterCard(
                    title: "All notes",
                    subtitle: "Everything you've written",
                    icon: "note.text",
                    tint: accent,
                    count: isInitialLoad ? nil : viewModel.allNotesCount,
                    isSelected: !viewModel.showFavoritesOnly && viewModel.selectedCategory == nil,
                    showChevron: false
                ) {
                    viewModel.selectCategory(nil)
                }

                AppHeroFilterCard(
                    title: "Favorites",
                    subtitle: "Your starred notes",
                    icon: "star.fill",
                    tint: .orange,
                    count: isInitialLoad ? nil : viewModel.favoritesCount,
                    isSelected: viewModel.showFavoritesOnly,
                    showChevron: false
                ) {
                    viewModel.toggleFavoritesFilter()
                }
            }
            .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)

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

            // El guard mira TAMBIÉN las notas sueltas: sin categorías pero con notas sin
            // clasificar la sección desaparecía entera y esas notas sólo se alcanzaban por
            // «All notes» (el mismo fallo que Android arregló en su día).
            if !viewModel.categories.isEmpty || viewModel.uncategorizedCount > 0 {
                Section {
                    ForEach(viewModel.categories, id: \.self) { category in
                        NotesSidebarCategoryRow(
                            category: category,
                            isSelected: viewModel.selectedCategory == category,
                            count: viewModel.countForCategory(category),
                            onSelect: { viewModel.selectCategory(category) }
                        )
                    }
                    if viewModel.uncategorizedCount > 0 {
                        NotesSidebarCategoryRow(
                            category: "Uncategorized",
                            // "" es el centinela de «sin categoría»; nil sería «todas».
                            isSelected: viewModel.selectedCategory == "",
                            count: viewModel.uncategorizedCount,
                            icon: "tag.slash.fill",
                            onSelect: { viewModel.selectCategory("") }
                        )
                    }
                } header: {
                    Text("Categories")
                }
            }
        }
        .listStyle(.sidebar)
        .scrollContentBackground(.hidden)
        // El mismo degradado teñido que usa News en su barra lateral. Antes los dos paneles
        // llevaban `AppBackgroundGradient()` y quedaban idénticos: no se distinguía dónde acababa
        // uno y empezaba el otro.
        .background(
            LinearGradient(
                colors: themeManager.gradientColors,
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()
        )
        .navigationTitle("Notes")
        .navigationBarTitleDisplayMode(.large)
        // Aquí NO va `.searchable`. En el iPad las dos columnas se ven a la vez y `NotesListView`
        // —que es la del iPhone, reutilizada como panel derecho desde IOS-64/65— ya trae la suya
        // atada a `$viewModel.searchQuery`. Al estar las dos sobre el mismo estado salían dos
        // barras espejo: escribías en una y la otra se rellenaba sola.
        //
        // Se queda la del panel derecho porque es donde están las notas: escribes y los resultados
        // salen en esa misma columna. Esta barra lateral lista categorías, y un «Search» encima de
        // categorías da a entender que busca categorías.
        .toolbar { sidebarToolbarContent }
        .refreshable {
            await viewModel.refresh()
        }
    }

    @ToolbarContentBuilder
    private var sidebarToolbarContent: some ToolbarContent {
        if let onDismiss = onDismiss {
            ToolbarItem(placement: .topBarLeading) {
                Button {
                    onDismiss()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 17, weight: .semibold))
                }
            }
        }
        // Offline-first (F2): sync + conflict indicators on the iPad sidebar (home) toolbar.
        if viewModel.pendingSyncCount > 0 {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    viewModel.syncNow()
                } label: {
                    Image(systemName: "arrow.triangle.2.circlepath")
                }
                .accessibilityLabel("Sync pending changes")
            }
        }
        if viewModel.conflictCount > 0 {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    showConflicts = true
                } label: {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .foregroundStyle(.orange)
                }
                .accessibilityLabel("Sync conflicts")
            }
        }
        ToolbarItem(placement: .topBarTrailing) {
            Button {
                viewModel.startNewNote()
            } label: {
                Image(systemName: "square.and.pencil")
            }
            .accessibilityLabel("New note")
        }
    }

}
