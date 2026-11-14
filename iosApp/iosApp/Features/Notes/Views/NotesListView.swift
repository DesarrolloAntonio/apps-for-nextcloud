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
    /// Título cuando no hay filtro. En el iPhone la lista **es** la sección, así que «Notes»; en el
    /// iPad la barra lateral ya se llama «Notes» y repetirlo en el panel de al lado queda raro.
    var rootTitle: String = "Notes"
    /// El iPad ya pinta el ⚠️ de conflictos en la barra lateral, y esta lista vive en el panel de
    /// al lado: sin esto salían **dos** avisos idénticos a la vez (visto por el usuario 2026-08-21).
    var showConflictsButton: Bool = true
    /// ¿Título grande? Sí en el iPhone; no en el panel de detalle del iPad, igual que Bookmarks.
    var usesLargeTitle: Bool = true
    @State private var pushEditor: Bool = false
    @State private var showConflicts: Bool = false

    var body: some View {
        // Los chips van dentro del scroll de la lista (`header`), no encima: así scrollea toda la
        // pantalla y el título grande sube a la barra, como en Bookmarks.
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
        // El mismo degradado teñido que News: `AppBackgroundGradient()` en modo oscuro es casi
        // negro y las filas se perdían dentro.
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
            // iPad: elegir una categoría, «Favorites» o «All notes» en la barra lateral con una
            // nota abierta. El ViewModel suelta `selectedNote` pero deja `isEditing`, así que el
            // editor se quedaba encima con el texto de la nota y el título «New note» (iPad A16,
            // 2026-10-07). Cambiar de filtro es volver a la lista: se desapila el editor y el
            // `onChange(of: pushEditor)` de abajo guarda y limpia. Vale también para el visor
            // (sin editar), que se quedaba en blanco. En una nota nueva `selectedNote` ya era
            // `nil`, así que no entra.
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
                // IOS-33: volver atrás GUARDA. Antes llamaba a `cancelEditing()` y el gesto de
                // arrastrar desde el borde —la forma normal de volver en el iPhone— tiraba a la
                // basura todo lo escrito, sin preguntar y sin avisar.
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
        // "" es el centinela de «sin categoría»: sin este caso el título salía vacío al entrar
        // desde la fila «Uncategorized» de la barra lateral. Android ya lo distinguía.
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

                // Las notas sin categoría necesitan su propio filtro también aquí: la barra
                // lateral ya tenía su fila, pero el estilo Compact es el que trae el teléfono por
                // defecto y sólo se llegaba a ellas por «All».
                if viewModel.uncategorizedCount > 0 {
                    // "" es el centinela de «sin categoría»; nil es «todas».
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

            // Offline-first (F2): global sync + conflict indicators on the home toolbar,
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

/// Resolution tray for notes parked in a deferred 412 conflict (offline-first F2).
/// Each note was edited both on the server and on this device; the local edit is
/// preserved and the server's version stashed until the user picks per note.
/// "Keep both" is the safe, non-destructive default.
struct NoteConflictSheetView: View {
    @ObservedObject var viewModel: NotesViewModelWrapper
    @Binding var isPresented: Bool
    /// Nota que se está resolviendo ahora mismo, para enseñar el indicador y no dejar pulsar dos veces.
    @State private var resolviendo: Int32? = nil
    /// F40 (QA 2026-11-13): «Keep mine» borra la versión del servidor y no se puede deshacer; Android
    /// lo confirma antes, iOS lo hacía al primer toque.
    @State private var confirmarMia: Int32? = nil
    /// «Keep server» tira lo que escribiste en este dispositivo: también se confirma (como en Android).
    @State private var confirmarServidor: Int32? = nil

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Text("These notes changed on the server and on this device. " +
                         "Choose which version to keep for each.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                // F38 (QA 2026-11-13): si resolver fallaba, el aviso iba al snackbar de la lista, que
                // queda DEBAJO de esta hoja: el usuario no veía nada.
                if let error = viewModel.resolveConflictError {
                    Section {
                        Label(error, systemImage: "exclamationmark.triangle.fill")
                            .foregroundStyle(.red)
                            .font(.subheadline)
                    }
                }
                ForEach(viewModel.conflicts, id: \.id) { conflicto in
                    Section(conflicto.title.isEmpty ? "Untitled note" : conflicto.title) {
                        // Las DOS versiones. Antes sólo se veía el título, así que elegir cuál
                        // conservar era elegir a ciegas en la única acción de la app que puede
                        // destruir texto (2026-09-02).
                        ConflictVersion(label: "Yours", body: conflicto.localContent)
                        ConflictVersion(label: "Server", body: conflicto.remoteContent)

                        // Resolver un conflicto es una llamada de red y puede tardar. Sin señal
                        // alguna, el usuario pulsa «Keep mine» y no sabe si ha hecho algo: se
                        // queda mirando 20-30 s hasta que aparece un aviso (reportado 2026-08-21).
                        if resolviendo == conflicto.id {
                            HStack(spacing: 8) {
                                ProgressView()
                                Text("Resolving…").foregroundStyle(.secondary)
                            }
                        } else {
                            Button("Keep mine") {
                                confirmarMia = conflicto.id
                            }
                            Button("Keep server") {
                                confirmarServidor = conflicto.id
                            }
                            Button("Keep both") {
                                resolviendo = conflicto.id
                                viewModel.resolveConflict(noteId: conflicto.id, resolution: .keepBoth)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Sync conflicts")
            .navigationBarTitleDisplayMode(.inline)
            .confirmationDialog(
                "Keeping yours deletes the server version. This can't be undone.",
                isPresented: Binding(get: { confirmarMia != nil }, set: { if !$0 { confirmarMia = nil } }),
                titleVisibility: .visible
            ) {
                Button("Delete server version", role: .destructive) {
                    if let id = confirmarMia {
                        resolviendo = id
                        viewModel.resolveConflict(noteId: id, resolution: .keepLocal)
                    }
                    confirmarMia = nil
                }
                Button("Cancel", role: .cancel) { confirmarMia = nil }
            }
            .confirmationDialog(
                "Keeping the server version deletes yours. This can't be undone.",
                isPresented: Binding(get: { confirmarServidor != nil }, set: { if !$0 { confirmarServidor = nil } }),
                titleVisibility: .visible
            ) {
                Button("Delete mine", role: .destructive) {
                    if let id = confirmarServidor {
                        resolviendo = id
                        viewModel.resolveConflict(noteId: id, resolution: .keepRemote)
                    }
                    confirmarServidor = nil
                }
                Button("Cancel", role: .cancel) { confirmarServidor = nil }
            }
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { isPresented = false }
                }
            }
            .onChange(of: viewModel.conflictCount) { _, count in
                if count == 0 { isPresented = false }
            }
            .onChange(of: viewModel.snackbarMessage) { _, mensaje in
                // Si la resolución falló, el aviso llega por el snackbar y la nota sigue en la
                // lista: hay que devolver los botones en vez de dejar el spinner girando.
                if mensaje != nil { resolviendo = nil }
            }
        }
    }
}

/// Un vistazo a una de las dos versiones en conflicto. Recortado: aquí se decide, no se lee.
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
