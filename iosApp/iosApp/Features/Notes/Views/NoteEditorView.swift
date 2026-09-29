import SwiftUI
import ComposeApp

/// Editor / viewer for a single note. Toggles between markdown preview and plain editor
/// via the "eye / pencil" toolbar button (mirrors Android's NoteEditor.kt).
///
/// Designed for both iPhone (push from list) and iPad (detail pane in NavigationSplitView).
struct NoteEditorView: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var viewModel: NotesViewModelWrapper
    @Environment(\.dismiss) private var dismiss

    /// Whether to render the body as markdown preview or as raw source.
    /// Defaults to `true`: a *viewer* should show formatted text (bold, lists, links),
    /// not raw markdown like `**bold**` / `- item`. The eye/pencil toggle still lets the
    /// user peek at the raw source.
    @State private var showPreview: Bool = true
    @State private var showCategorySheet: Bool = false

    /// Drives the markdown toolbar's insert-at-caret behavior over the UITextView body.
    @StateObject private var mdController = MarkdownEditorController()

    /// El cursor arranca en el Título cuando la nota es nueva. Android hacía lo mismo y aquí no:
    /// creabas una nota y te quedabas sin cursor y sin teclado, con «Title» de marca de agua.
    @FocusState private var tituloEnfocado: Bool

    /// Whether this is a brand new note (vs editing an existing one).
    private var isNew: Bool {
        viewModel.selectedNote == nil
    }

    var body: some View {
        Group {
            if viewModel.isEditing {
                editorContent
            } else if let note = viewModel.selectedNote {
                viewerContent(for: note)
            } else {
                emptyState
            }
        }
        .background { MistBackground(spansSplitView: true) }
        .navigationTitle(viewModel.isEditing ? (isNew ? "New note" : "Edit") : viewModel.selectedNote?.title ?? "Note")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { toolbarContent }
        .sheet(isPresented: $showCategorySheet) {
            CategoryPickerSheet(
                categories: viewModel.categories,
                initialCategory: viewModel.editCategory
            ) { newCategory in
                viewModel.updateEditCategory(newCategory)
            }
        }
        .alert("Delete note?", isPresented: Binding(
            get: { viewModel.showDeleteDialog },
            set: { viewModel.showDeleteDialog($0) }
        )) {
            Button("Cancel", role: .cancel) {
                viewModel.showDeleteDialog(false)
            }
            Button("Delete", role: .destructive) {
                viewModel.deleteSelectedNote()
            }
        } message: {
            // No es "permanente": Nextcloud manda la nota a la papelera de Archivos, y de ahí
            // se puede recuperar. Decir lo contrario asusta de más y encima es falso.
            Text("This note will be moved to the server's trash.")
        }
    }

    // MARK: - Editor (isEditing == true)

    private var editorContent: some View {
        VStack(spacing: 0) {
            // Title
            TextField("Title", text: Binding(
                get: { viewModel.editTitle },
                set: { viewModel.updateEditTitle($0) }
            ))
            .font(.system(size: 26, weight: .bold))
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .focused($tituloEnfocado)
            .onAppear {
                // Sólo en la nota nueva: al abrir una existente el teclado no debe saltar solo
                // (es el mismo criterio que AND-749 en Android).
                if isNew { tituloEnfocado = true }
            }

            // Category chip — tap to change
            HStack {
                Button {
                    showCategorySheet = true
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: viewModel.editCategory.isEmpty ? "tag" : "tag.fill")
                        Text(viewModel.editCategory.isEmpty ? "No category" : viewModel.editCategory)
                            .font(.caption)
                    }
                    .padding(.horizontal, 11)
                    .padding(.vertical, 5)
                    .background(Capsule().fill(MistScheme.current(colorScheme).accent(.lilac).bg))
                    .foregroundStyle(MistScheme.current(colorScheme).accent(.lilac).fg)
                }
                .buttonStyle(.plain)
                Spacer()
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)

            Divider()

            // Markdown formatting toolbar (parity with Android's NoteEditor.kt MarkdownToolbar)
            MarkdownFormattingToolbar(controller: mdController)

            Divider()

            // Body editor — UITextView-backed so the toolbar can insert markdown at the
            // caret / wrap the current selection (SwiftUI's TextEditor can't expose that).
            MarkdownTextView(
                text: Binding(
                    get: { viewModel.editContent },
                    set: { viewModel.updateEditContent($0) }
                ),
                // IOS-30: mientras sea la misma nota el UITextView manda; al cambiar de nota se
                // resincroniza.
                documentId: viewModel.editingNoteId.map(String.init) ?? "new",
                controller: mdController
            )
        }
    }

    // MARK: - Viewer (selected, not editing)

    /// `12 — Notes · Editor` del lienzo en modo lectura: titular grande, «Modified …» con la
    /// categoría en chip, y el cuerpo dentro de la tarjeta de cristal.
    ///
    /// El lienzo pinta el cuerpo en monoespaciada porque su nota de ejemplo es código; aquí se
    /// sigue renderizando el markdown, que es lo que hace la app.
    private func viewerContent(for note: Note) -> some View {
        let mist = MistScheme.current(colorScheme)
        return ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(note.title.isEmpty ? "Untitled" : note.title)
                    .font(.system(size: 30, weight: .bold))
                    .tracking(-1)
                    .foregroundStyle(mist.label)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, MistScheme.pad + 6)

                HStack(spacing: 9) {
                    Text("Modified \(NoteContentUtils.formatTimestamp(note.modified))")
                        .font(.system(size: 13))
                        .foregroundStyle(mist.secondary)
                    if !note.category.isEmpty {
                        MistChip(note.category, accent: .lilac)
                    }
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, MistScheme.pad + 6)
                .padding(.top, 9)

                Group {
                    if showPreview {
                        HTMLContentView(html: note.content.markdownToHTML())
                            .frame(maxWidth: .infinity, alignment: .leading)
                    } else {
                        Text(note.content.isEmpty ? "(empty)" : note.content)
                            .font(.system(size: 15, design: .monospaced))
                            .foregroundStyle(mist.label)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            // Sin esto el cuerpo de la nota en lectura no se puede copiar.
                            .textSelection(.enabled)
                    }
                }
                .padding(18)
                .mistCard(radius: MistScheme.cardRadius)
                .padding(.horizontal, MistScheme.pad)
                .padding(.top, 18)
            }
            .padding(.top, 4)
            .padding(.bottom, 40)
        }
    }

    private var emptyState: some View {
        ContentUnavailableView {
            SwiftUI.Label("No note selected", systemImage: "note.text")
        } description: {
            Text("Select a note from the list or create a new one.")
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        if viewModel.isEditing {
            // Aquí había un botón «Cancel», y era mentira: el editor autoguarda con 2 s de rebote,
            // así que cuando llegas a pulsarlo lo escrito YA está en Room y **ya se ha subido al
            // servidor**. Medido el 2026-09-02: escribir ` CANCELADO`, pulsar Cancel, y el
            // `GET /notes/{id}` del NAS devolvía ese texto. `cancelEditing()` sólo vaciaba el búfer
            // de pantalla, que es lo peor de los dos mundos — parece que descarta y no descarta.
            //
            // Con autoguardado no hay "cancelar", hay deshacer: es lo que hacen Apple Notes y la
            // web de Nextcloud, ninguna de las dos tiene ese botón. Salir con `<` guarda (IOS-33) y
            // Android hace ya lo mismo desde 2026-09-02.
            ToolbarItem(placement: .confirmationAction) {
                // Guardar puede tardar: el servidor bloquea el fichero de la nota y se han medido
                // esperas de 20-30 s. Sin señal, pulsas «Save» y no sabes si ha pasado algo — que
                // es justo lo que reportó el usuario en la hoja de conflictos (2026-08-21).
                if viewModel.isSavingNote {
                    HStack(spacing: 6) {
                        ProgressView()
                        Text("Saving…").foregroundStyle(.secondary)
                    }
                } else {
                Button("Save") {
                    viewModel.saveNote()
                }
                // IOS-33: Nextcloud Notes deriva el título de la primera línea, así que exigirlo
                // aparte bloqueaba guardar una nota en la que sólo habías escrito el cuerpo — con
                // el botón muerto y sin explicar por qué. Sólo se bloquea si NO hay nada que
                // guardar, que es además lo que el servidor rechaza.
                .disabled(
                    viewModel.editTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
                    viewModel.editContent.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                )
                }
            }
        } else if let note = viewModel.selectedNote {
            ToolbarItemGroup(placement: .primaryAction) {
                Button {
                    viewModel.toggleFavorite(note)
                } label: {
                    Image(systemName: note.favorite ? "star.fill" : "star")
                        .foregroundStyle(note.favorite ? .yellow : .primary)
                }

                // Edit — enters edit mode (markdown toolbar + typing), matching Android.
                Button {
                    viewModel.startEditing(note)
                } label: {
                    Image(systemName: "square.and.pencil")
                }
                .accessibilityLabel("Edit note")

                Menu {
                    // Peek at the raw markdown vs the formatted preview (both read-only).
                    Button {
                        showPreview.toggle()
                    } label: {
                        SwiftUI.Label(
                            showPreview ? "View source" : "View formatted",
                            systemImage: showPreview ? "chevron.left.forwardslash.chevron.right" : "doc.richtext"
                        )
                    }
                    Button(role: .destructive) {
                        viewModel.showDeleteDialog(true)
                    } label: {
                        SwiftUI.Label("Delete", systemImage: "trash")
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                }
            }
        }
    }
}

// MARK: - Markdown helper

private extension String {
    /// Minimal markdown → HTML conversion good enough for inline preview.
    ///
    /// Cubre lo mismo que el renderizador de Android (`com.mikepenz.markdown`) para que **la misma
    /// nota no se vea rota en una plataforma y bien en la otra**: hasta el 2026-09-02 aquí faltaban
    /// las **tablas** y las **citas**, que salían en crudo (`| a | b |`, `> cita`) mientras Android
    /// las pintaba.
    func markdownToHTML() -> String {
        // Escape HTML primero: a partir de aquí el `>` de las citas viaja como `&gt;`.
        var html = self
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")

        // Tablas. Se hacen en una pasada por líneas (una tabla es un BLOQUE, no una línea suelta)
        // y el resultado se aparca tras un testigo: si no, el `\n → <br/>` del final metería saltos
        // dentro del `<table>` y lo rompería.
        var tablas: [String] = []
        html = html.extractingTables(into: &tablas)

        // Headings
        html = html.replacingOccurrences(of: "(?m)^###### (.+)$", with: "<h6>$1</h6>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^##### (.+)$",  with: "<h5>$1</h5>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^#### (.+)$",   with: "<h4>$1</h4>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^### (.+)$",    with: "<h3>$1</h3>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^## (.+)$",     with: "<h2>$1</h2>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^# (.+)$",      with: "<h1>$1</h1>", options: .regularExpression)
        // Citas. El `>` ya está escapado, así que se busca `&gt;`.
        html = html.replacingOccurrences(
            of: "(?m)^&gt;\\s?(.*)$",
            with: "<blockquote>$1</blockquote>",
            options: .regularExpression
        )
        // Bold + italic
        html = html.replacingOccurrences(of: "\\*\\*([^*]+)\\*\\*", with: "<strong>$1</strong>", options: .regularExpression)
        html = html.replacingOccurrences(of: "\\*([^*]+)\\*",       with: "<em>$1</em>",         options: .regularExpression)
        // Inline code
        html = html.replacingOccurrences(of: "`([^`]+)`", with: "<code>$1</code>", options: .regularExpression)
        // Task list items (must run before the generic bullet rule — they also start with "-")
        html = html.replacingOccurrences(of: "(?m)^[-*] \\[[xX]\\] (.+)$", with: "☑︎ $1", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^[-*] \\[ \\] (.+)$", with: "☐ $1", options: .regularExpression)
        // Unordered list items → bullet glyph (good enough for an inline preview)
        html = html.replacingOccurrences(of: "(?m)^[-*] (.+)$", with: "• $1", options: .regularExpression)
        // Links
        html = html.replacingOccurrences(of: "\\[([^\\]]+)\\]\\(([^)]+)\\)", with: "<a href=\"$2\">$1</a>", options: .regularExpression)
        // Newlines → <br>
        html = html.replacingOccurrences(of: "\n", with: "<br/>")

        // Y ahora sí, las tablas de vuelta en su sitio.
        for (indice, tabla) in tablas.enumerated() {
            html = html.replacingOccurrences(of: "\u{0}TABLA\(indice)\u{0}", with: tabla)
        }
        return html
    }

    /// Sustituye cada bloque de tabla markdown por un testigo y guarda su HTML en [tablas].
    ///
    /// Una tabla es una fila `| … |`, una fila separadora `|---|---|` y las filas de datos. La
    /// separadora sólo dice cómo se alinea: no se pinta.
    func extractingTables(into tablas: inout [String]) -> String {
        let lineas = self.components(separatedBy: "\n")
        var salida: [String] = []
        var i = 0

        func esFila(_ l: String) -> Bool {
            let t = l.trimmingCharacters(in: .whitespaces)
            return t.hasPrefix("|") && t.count > 1
        }
        func esSeparadora(_ l: String) -> Bool {
            let t = l.trimmingCharacters(in: .whitespaces)
            return esFila(t) && t.range(of: "^\\|[\\s:|-]*-[\\s:|-]*\\|?$", options: .regularExpression) != nil
        }
        func celdas(_ l: String) -> [String] {
            var t = l.trimmingCharacters(in: .whitespaces)
            if t.hasPrefix("|") { t.removeFirst() }
            if t.hasSuffix("|") { t.removeLast() }
            return t.components(separatedBy: "|").map { $0.trimmingCharacters(in: .whitespaces) }
        }

        while i < lineas.count {
            // Hace falta cabecera + separadora para que sea una tabla y no un texto con tuberías.
            if i + 1 < lineas.count, esFila(lineas[i]), esSeparadora(lineas[i + 1]) {
                let cabecera = celdas(lineas[i])
                var filas: [[String]] = []
                var j = i + 2
                while j < lineas.count, esFila(lineas[j]) {
                    filas.append(celdas(lineas[j]))
                    j += 1
                }
                // NO se emite un `<table>`: `NativeHTMLText` va por `NSAttributedString`, cuyo
                // importador de HTML no maqueta tablas — probado en el simulador el 2026-09-02, y
                // lo que salía era **una celda por línea** (a / b / 1 / 2), que pierde las filas y
                // encima parece una lista. Se emite cada fila en UNA línea, con la cabecera en
                // negrita: no es la tabla que pinta Android, pero conserva lo que importa —qué va
                // con qué— y no enseña `| a | b |` en crudo, que es de donde veníamos.
                let separador = " &nbsp;·&nbsp; "
                var tabla = "<p>" + cabecera.map { "<strong>\($0)</strong>" }
                    .joined(separator: separador) + "</p>"
                for fila in filas {
                    tabla += "<p>" + fila.joined(separator: separador) + "</p>"
                }
                salida.append("\u{0}TABLA\(tablas.count)\u{0}")
                tablas.append(tabla)
                i = j
            } else {
                salida.append(lineas[i])
                i += 1
            }
        }
        return salida.joined(separator: "\n")
    }
}
