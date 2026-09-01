import SwiftUI
import ComposeApp

/// Editor / viewer for a single note. Toggles between markdown preview and plain editor
/// via the "eye / pencil" toolbar button (mirrors Android's NoteEditor.kt).
///
/// Designed for both iPhone (push from list) and iPad (detail pane in NavigationSplitView).
struct NoteEditorView: View {
    @Environment(\.appAccent) private var accent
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
        .background(AppBackgroundGradient())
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
            Text("This will permanently delete this note. This action cannot be undone.")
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
            .font(.title2)
            .fontWeight(.semibold)
            .padding(.horizontal, 16)
            .padding(.top, 12)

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
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(
                        Capsule().fill(accent.opacity(0.12))
                    )
                    .foregroundStyle(.tint)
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

    private func viewerContent(for note: Note) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text(note.title.isEmpty ? "Untitled" : note.title)
                    .font(.title2)
                    .fontWeight(.semibold)

                HStack(spacing: 8) {
                    if !note.category.isEmpty {
                        HStack(spacing: 4) {
                            Image(systemName: "tag.fill")
                                .font(.caption)
                            Text(note.category)
                                .font(.caption)
                                .fontWeight(.medium)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(
                            Capsule().fill(accent.opacity(0.12))
                        )
                        .foregroundStyle(.tint)
                    }

                    Text(NoteContentUtils.formatTimestamp(note.modified))
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    Spacer()
                }

                Divider()

                if showPreview {
                    HTMLContentView(html: note.content.markdownToHTML())
                        .frame(maxWidth: .infinity, alignment: .leading)
                } else {
                    Text(note.content.isEmpty ? "(empty)" : note.content)
                        .font(.body)
                        .foregroundStyle(.primary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        // Sin esto el cuerpo de la nota en lectura no se puede copiar.
                        .textSelection(.enabled)
                }
            }
            .padding(20)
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
            ToolbarItem(placement: .cancellationAction) {
                Button("Cancel") {
                    viewModel.cancelEditing()
                }
            }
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
    /// For richer rendering, the project's `MarkdownText` could be used directly.
    func markdownToHTML() -> String {
        var html = self
        // Escape HTML
        html = html
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")

        // Headings
        html = html.replacingOccurrences(of: "(?m)^###### (.+)$", with: "<h6>$1</h6>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^##### (.+)$",  with: "<h5>$1</h5>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^#### (.+)$",   with: "<h4>$1</h4>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^### (.+)$",    with: "<h3>$1</h3>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^## (.+)$",     with: "<h2>$1</h2>", options: .regularExpression)
        html = html.replacingOccurrences(of: "(?m)^# (.+)$",      with: "<h1>$1</h1>", options: .regularExpression)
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
        return html
    }
}
