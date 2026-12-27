import SwiftUI
import ComposeApp

/// Reader and editor for a single note. It opens for reading; the pencil in the toolbar switches to the editor and
/// *Save* goes back. A note shared without write permission stays in the reader.
///
/// Designed for both iPhone (push from list) and iPad (detail pane in NavigationSplitView).
struct NoteEditorView: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var viewModel: NotesViewModelWrapper

    /// Whether the reader renders the body as formatted markdown or shows its raw source.
    /// Defaults to `true`: reading should show formatted text (bold, lists, links), not raw
    /// markdown like `**bold**` / `- item`. *View source* in the menu shows the raw one.
    @State private var showPreview: Bool = true
    @State private var showCategorySheet: Bool = false

    /// What the title field shows. While typing the field wins and the one of the ViewModel is only its echo, which
    /// arrives late: bound to it directly, typing fast would lose letters. It is taken from there only when somebody
    /// else has changed the text (`editorTextVersion`), as the body does.
    @State private var title: String = ""

    /// Drives the markdown toolbar's insert-at-caret behavior over the UITextView body.
    @StateObject private var mdController = MarkdownEditorController()

    /// The cursor starts in the Title when the note is new, so the keyboard is already up.
    @FocusState private var titleFocused: Bool

    /// Whether this is a brand new note (vs editing an existing one).
    private var isNew: Bool {
        viewModel.editingNoteId == nil
    }

    private var showsEditor: Bool {
        viewModel.isEditing && !viewModel.isEditedNoteReadOnly
    }

    var body: some View {
        Group {
            if showsEditor {
                editorContent
            } else if let note = viewModel.selectedNote {
                viewerContent(for: note)
            } else {
                emptyState
            }
        }
        .background { MistBackground(spansSplitView: true) }
        .navigationTitle(showsEditor ? (isNew ? String(localized: "New note") : String(localized: "Edit")) : viewModel.selectedNote?.title ?? String(localized: "Note"))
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
            // Not "permanent": Nextcloud moves the note to the Files trash, and it can be recovered from
            // there.
            Text("This note will be moved to the server's trash.")
        }
    }

    // MARK: - Editor

    private var editorContent: some View {
        VStack(spacing: 0) {
            // Title
            TextField("Title", text: Binding(
                get: { title },
                set: {
                    title = $0
                    viewModel.updateEditTitle($0)
                }
            ))
            .onChange(of: viewModel.editorTextVersion, initial: true) { _, _ in
                title = viewModel.editTitle
            }
            .font(.system(size: 26, weight: .bold))
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .focused($titleFocused)
            .onAppear {
                // Only on a new note: opening an existing one must not pop the keyboard up by itself
                // (same criterion as on Android).
                if isNew { titleFocused = true }
            }

            // Category chip — tap to change
            HStack {
                Button {
                    showCategorySheet = true
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: viewModel.editCategory.isEmpty ? "tag" : "tag.fill")
                        Text(viewModel.editCategory.isEmpty ? String(localized: "No category") : viewModel.editCategory)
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
                // While typing the UITextView is the source of truth. It takes the text only when somebody else
                // has changed it.
                documentId: String(viewModel.editorTextVersion),
                controller: mdController
            )
        }
    }

    // MARK: - Viewer

    /// The note in reading mode: large headline, "Modified …" with the category as a chip, and the body,
    /// rendered from markdown, inside the glass card.
    private func viewerContent(for note: Note) -> some View {
        let mist = MistScheme.current(colorScheme)
        return ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(note.title.isEmpty ? String(localized: "Untitled") : note.title)
                    .font(.system(size: 30, weight: .bold))
                    .tracking(-1)
                    .foregroundStyle(mist.label)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, MistScheme.pad + 6)

                HStack(spacing: 9) {
                    Text("Modified \(NoteContentUtils.formatTimestamp(note.modified))")
                        .font(.system(size: 13))
                        .foregroundStyle(mist.secondary)
                    if note.readonly {
                        MistChip(String(localized: "Read-only"), accent: .sky)
                    }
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
                        Text(note.content.isEmpty ? String(localized: "(empty)") : note.content)
                            .font(.system(size: 15, design: .monospaced))
                            .foregroundStyle(mist.label)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            // Without this the body of the note cannot be copied in reading mode.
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
        if showsEditor {
            // There is no "Cancel" button on purpose: the editor autosaves with a 2 s debounce, so by the time it
            // is tapped the text is already in Room and on the server. It would look like it discards and it
            // would not. Leaving with `<` saves, as on Android.
            ToolbarItem(placement: .confirmationAction) {
                Button("Save") {
                    viewModel.saveNote()
                }
                // Nextcloud Notes derives the title from the first line, so a note with only a body can be saved. It
                // is only blocked if there is NOTHING to save, which is also what the server rejects.
                .disabled(
                    viewModel.editTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
                    viewModel.editContent.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                )
            }
        } else if let note = viewModel.selectedNote {
            ToolbarItemGroup(placement: .primaryAction) {
                Button {
                    viewModel.toggleFavorite(note)
                } label: {
                    Image(systemName: note.favorite ? "star.fill" : "star")
                        .foregroundStyle(note.favorite ? .yellow : .primary)
                }

                // Edit — enters edit mode (markdown toolbar + typing), matching Android. Not without write
                // permission: the server would reject what is typed. Neither can such a note be deleted.
                if !note.readonly {
                    Button {
                        viewModel.startEditing(note)
                    } label: {
                        Image(systemName: "square.and.pencil")
                    }
                    .accessibilityLabel("Edit note")
                }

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
                    if !note.readonly {
                        Button(role: .destructive) {
                            viewModel.showDeleteDialog(true)
                        } label: {
                            SwiftUI.Label("Delete", systemImage: "trash")
                        }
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
    /// Covers the same as Android's renderer (`com.mikepenz.markdown`), tables and quotes included, so
    /// that the same note looks right on both platforms.
    func markdownToHTML() -> String {
        // Escape HTML first: from here on the `>` of quotes travels as `&gt;`.
        var html = self
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")

        // Tables. Done in one pass over the lines (a table is a BLOCK, not a loose line) and the
        // result is parked behind a placeholder, so that the rules below do not touch it.
        var tables: [String] = []
        html = html.extractingTables(into: &tables)

        // Headings
        html = html.replacingOccurrences(of: "(?m)^###### (.+)$", with: "<h6>$1</h6>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^##### (.+)$",  with: "<h5>$1</h5>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^#### (.+)$",   with: "<h4>$1</h4>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^### (.+)$",    with: "<h3>$1</h3>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^## (.+)$",     with: "<h2>$1</h2>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^# (.+)$",      with: "<h1>$1</h1>", options: .regularExpression)
        // Quotes. The `>` is already escaped, so look for `&gt;`.
        html = html.replacingOccurrences(
            of: "(?m)^&gt;\\s?(.*)$",
            with: "<blockquote>$1</blockquote>",
            options: .regularExpression
        )
        // The lists go before bold and italic, which are also written with `*`: the italic rule would take the mark of
        // one item and the mark of the next for a pair.
        //
        // Task list items (must run before the generic bullet rule — they also start with "-")
        html = html.replacingOccurrences(of: "(?m)^[-*] \\[[xX]\\] (.+)$", with: "☑︎ $1", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^[-*] \\[ \\] (.+)$", with: "☐ $1", options: .regularExpression)
        // Unordered list items → bullet glyph (good enough for an inline preview)
        html = html.replacingOccurrences(of: "(?m)^[-*] (.+)$", with: "• $1", options: .regularExpression)
        // Bold + italic + strikethrough. The last two stay in their line.
        html = html.replacingOccurrences(of: "\\*\\*([^*]+)\\*\\*", with: "<strong>$1</strong>", options: .regularExpression)
        html = html.replacingOccurrences(of: "\\*([^*\\n]+)\\*",     with: "<em>$1</em>",         options: .regularExpression)
        html = html.replacingOccurrences(of: "~~([^~\\n]+)~~",       with: "<s>$1</s>",           options: .regularExpression)
        // Inline code
        html = html.replacingOccurrences(of: "`([^`]+)`", with: "<code>$1</code>", options: .regularExpression)
        // Links
        html = html.replacingOccurrences(of: "\\[([^\\]]+)\\]\\(([^)]+)\\)", with: "<a href=\"$2\">$1</a>", options: .regularExpression)
        // Newlines → <br>
        html = html.replacingOccurrences(of: "\n", with: "<br/>")

        // And now the tables go back in place.
        for (index, table) in tables.enumerated() {
            html = html.replacingOccurrences(of: "\u{0}TABLE\(index)\u{0}", with: table)
        }
        return html
    }

    /// Replaces each markdown table block with a placeholder and stores its HTML in [tables].
    ///
    /// A table is a `| … |` row, a `|---|---|` separator row and the data rows. The separator
    /// only says how to align: it is not drawn.
    func extractingTables(into tables: inout [String]) -> String {
        let lines = self.components(separatedBy: "\n")
        var output: [String] = []
        var i = 0

        func isRow(_ l: String) -> Bool {
            let t = l.trimmingCharacters(in: .whitespaces)
            return t.hasPrefix("|") && t.count > 1
        }
        func isSeparator(_ l: String) -> Bool {
            let t = l.trimmingCharacters(in: .whitespaces)
            return isRow(t) && t.range(of: "^\\|[\\s:|-]*-[\\s:|-]*\\|?$", options: .regularExpression) != nil
        }
        func cells(_ l: String) -> [String] {
            var t = l.trimmingCharacters(in: .whitespaces)
            if t.hasPrefix("|") { t.removeFirst() }
            if t.hasSuffix("|") { t.removeLast() }
            return t.components(separatedBy: "|").map { $0.trimmingCharacters(in: .whitespaces) }
        }

        while i < lines.count {
            // A header plus a separator are needed for it to be a table and not text with pipes.
            if i + 1 < lines.count, isRow(lines[i]), isSeparator(lines[i + 1]) {
                let header = cells(lines[i])
                var rows: [[String]] = []
                var j = i + 2
                while j < lines.count, isRow(lines[j]) {
                    rows.append(cells(lines[j]))
                    j += 1
                }
                // No `<table>` is emitted: `NativeHTMLText` goes through `NSAttributedString`, whose HTML
                // importer does not lay out tables and puts each cell on its own line. Instead each row is
                // emitted on ONE line, with the header in bold, which keeps what goes with what.
                let separator = " &nbsp;·&nbsp; "
                var table = "<p>" + header.map { "<strong>\($0)</strong>" }
                    .joined(separator: separator) + "</p>"
                for row in rows {
                    table += "<p>" + row.joined(separator: separator) + "</p>"
                }
                output.append("\u{0}TABLE\(tables.count)\u{0}")
                tables.append(table)
                i = j
            } else {
                output.append(lines[i])
                i += 1
            }
        }
        return output.joined(separator: "\n")
    }
}
