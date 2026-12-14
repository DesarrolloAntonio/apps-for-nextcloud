import SwiftUI
// `CardChecklistKt` / `ChecklistLine` live in `core/model`, that is, in the Kotlin framework: without
// this import they are not visible.
import ComposeApp

/// The card description: the block that is actually read and written.
///
/// Design notes:
///
/// - **Editing starts by tapping the description**, not only with a 20 pt pencil in the corner. The
///   empty text said "Tap edit to add a description…", which invites a tap and then nothing happened.
/// - **Save and discard are buttons with a name**, not a loose ✓ and ✕.
/// - The editor is the same `MarkdownTextView` Notes uses, so the markdown bar inserts
///   **at the cursor** and wraps the selection. The old one did `text += "**bold text**"`:
///   wherever you typed, the result landed at the end of the text.
struct DescriptionSection: View {
    let cardId: Int32
    let description: String
    let isArchived: Bool
    let onDescriptionChange: (String) -> Void
    /// Bubbles up to the detail screen if there is unsaved text, so "back" can warn.
    @Binding var hasUnsavedChanges: Bool

    /// The draft lives outside (in `DetailsTab`) because Cancel/Save sit in a bar pinned to the
    /// bottom of the screen, outside the `ScrollView`: see `DescriptionEditBar`.
    @ObservedObject var draft: DescriptionDraft
    @StateObject private var editorController = MarkdownEditorController()

    private var isEditing: Bool { draft.isEditing }
    private var isDirty: Bool { draft.isDirty(comparedTo: description) }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            header

            if isEditing && !isArchived {
                editor
            } else {
                reader
            }
        }
        .onChange(of: isDirty) { _, dirty in
            hasUnsavedChanges = dirty
        }
        .onDisappear { hasUnsavedChanges = false }
        .confirmationDialog(
            "Discard changes?",
            isPresented: $draft.showDiscardDialog,
            titleVisibility: .visible
        ) {
            Button("Discard", role: .destructive) { draft.stop(restoring: description) }
            Button("Keep editing", role: .cancel) { }
        } message: {
            Text("The description has changes that haven't been saved.")
        }
    }

    // MARK: - Header

    private var header: some View {
        HStack {
            SwiftUI.Label("Description", systemImage: "text.alignleft")
                .font(.subheadline.bold())
                .foregroundStyle(.primary)

            Spacer()

            if !isArchived && !isEditing {
                Button {
                    startEditing()
                } label: {
                    SwiftUI.Label("Edit", systemImage: "pencil")
                        .font(.subheadline)
                        .labelStyle(.titleAndIcon)
                }
            }
        }
    }

    // MARK: - Reading

    private var reader: some View {
        CardSection {
            if !description.isEmpty {
                // The checkboxes are drawn here, not in `MarkdownText`: that component is shared with
                // Notes and has no business knowing about Deck tasks.
                TaskListMarkdownText(
                    content: description,
                    onToggle: isArchived ? nil : { newContent in
                        onDescriptionChange(newContent)
                    }
                )
                .frame(maxWidth: .infinity, alignment: .leading)
                // The description is read far more than it is edited: it must be copyable.
                .textSelection(.enabled)
            } else {
                HStack(spacing: 8) {
                    if !isArchived {
                        Image(systemName: "plus.circle")
                            .foregroundStyle(.tint)
                    }
                    Text(isArchived ? "No description" : "Add a description…")
                        .foregroundStyle(.secondary)
                    Spacer()
                }
                .font(.body)
            }
        }
        // Tapping the text starts editing; task checkboxes still take priority over this gesture
        // because they are buttons and get the tap first.
        .contentShape(Rectangle())
        .onTapGesture {
            guard !isArchived, !isEditing else { return }
            startEditing()
        }
    }

    // MARK: - Editing

    private var editor: some View {
        VStack(spacing: 0) {
            MarkdownFormattingToolbar(controller: editorController)

            Divider()

            MarkdownTextView(
                text: $draft.text,
                documentId: "deck-card-\(cardId)",
                controller: editorController,
                // Inside the detail `ScrollView`: the page scrolls, not the editor.
                scrollsInternally: false,
                minHeight: 220
            )
        }
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    // MARK: - Actions

    private func startEditing() {
        draft.start(from: description)
    }
}

// MARK: - Draft and Cancel/Save bar

/// The text being edited, shared between `DescriptionSection` (the editor) and
/// `DescriptionEditBar` (the buttons).
final class DescriptionDraft: ObservableObject {
    @Published var isEditing = false
    @Published var text = ""
    @Published var showDiscardDialog = false

    /// There is something to lose: it is being edited and the text is no longer the saved one.
    func isDirty(comparedTo saved: String) -> Bool { isEditing && text != saved }

    func start(from saved: String) {
        text = saved
        isEditing = true
    }

    func stop(restoring saved: String) {
        text = saved
        isEditing = false
    }
}

/// Cancel and Save, pinned to the bottom edge while the description is edited.
///
/// They used to sit below the editor, inside the `ScrollView`. With a long description they ended up
/// several screens away and it was not clear how to save. Now `DetailsTab` puts them in a
/// `safeAreaInset`: always visible and, with the keyboard open, right above it.
struct DescriptionEditBar: View {
    @ObservedObject var draft: DescriptionDraft
    let description: String
    let onDescriptionChange: (String) -> Void

    private var isDirty: Bool { draft.isDirty(comparedTo: description) }

    var body: some View {
        HStack(spacing: 12) {
            Button(role: .cancel) {
                if isDirty {
                    draft.showDiscardDialog = true
                } else {
                    draft.stop(restoring: description)
                }
            } label: {
                Text("Cancel")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.bordered)

            Button {
                if draft.text != description {
                    onDescriptionChange(draft.text)
                }
                draft.stop(restoring: description)
            } label: {
                Text("Save")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.borderedProminent)
            .disabled(!isDirty)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .frame(maxWidth: 720)
        .frame(maxWidth: .infinity)
        .background(.bar)
    }
}

// MARK: - Description with real checkboxes

/// Reading markdown with **tappable** task checkboxes, the twin of Android's `TaskListMarkdown`.
///
/// This used to draw plain `MarkdownText(description)`. That component already drew
/// the checkboxes (`square` / `checkmark.square.fill`), so they **looked** like buttons and did
/// nothing. Worse than not drawing them: they invite a tap and nothing happens. Android and
/// the Deck web app already let you tick them.
///
/// The split is the same as on Android: this view draws the task lines, and the runs
/// that are not tasks pile up and are sent in one go to `MarkdownText`. One `MarkdownText` per line
/// would split paragraphs, tables and code blocks.
///
/// - Parameter onToggle: `nil` = read only (archived card), same as Android.
/// - Parameter onToggle: `nil` = read only (archived card), same as Android.
struct TaskListMarkdownText: View {
    let content: String
    var onToggle: ((String) -> Void)?

    var body: some View {
        let segments = Self.segments(of: content)

        if segments.contains(where: \.isTask) {
            VStack(alignment: .leading, spacing: 4) {
                ForEach(segments) { segment in
                    switch segment.kind {
                    case .markdown(let text):
                        MarkdownText(text)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    case .task(let lineIndex, let checked, let label, let indent):
                        taskRow(lineIndex: lineIndex, checked: checked, label: label, indent: indent)
                    }
                }
            }
        } else {
            // Without checkboxes there is nothing to intercept: plain markdown as usual.
            MarkdownText(content)
        }
    }

    @ViewBuilder
    private func taskRow(lineIndex: Int, checked: Bool, label: String, indent: Int) -> some View {
        let row = HStack(alignment: .top, spacing: 8) {
            if indent > 0 {
                Spacer().frame(width: CGFloat(indent) * 8)
            }
            Image(systemName: checked ? "checkmark.square.fill" : "square")
                .font(.body)
                .foregroundStyle(checked ? Color.accentColor : .secondary)
            Text(label)
                .font(.body)
                .strikethrough(checked, color: .secondary)
                .foregroundStyle(checked ? .secondary : .primary)
                .frame(maxWidth: .infinity, alignment: .leading)
        }

        if let onToggle {
            Button {
                onToggle(CardChecklistKt.toggleTaskAt(content: content, lineIndex: Int32(lineIndex)))
            } label: {
                row
            }
            // `.plain` and not `.borderless`: the latter tints the label with the accent colour and the
            // task text would come out blue, instead of the primary/secondary it should be.
            .buttonStyle(.plain)
        } else {
            row
        }
    }

    // MARK: Splitting

    fileprivate struct Segment: Identifiable {
        enum Kind {
            case markdown(String)
            case task(lineIndex: Int, checked: Bool, label: String, indent: Int)
        }
        let id: Int
        let kind: Kind

        var isTask: Bool {
            if case .task = kind { return true }
            return false
        }
    }

    /// Splits the text into markdown runs and task lines, keeping the order.
    ///
    /// Which line is a checkbox is decided by `checklistLinesOf` (Kotlin, `core/model`), the same
    /// function Android uses, so there are no two parsers that could disagree.
    fileprivate static func segments(of content: String) -> [Segment] {
        let lines = content.components(separatedBy: "\n")
        var tasksByLine: [Int: ChecklistLine] = [:]
        for task in CardChecklistKt.checklistLinesOf(content: content) {
            tasksByLine[Int(task.lineIndex)] = task
        }

        var result: [Segment] = []
        var pending: [String] = []

        func flush() {
            let text = pending.joined(separator: "\n").trimmingCharacters(in: .newlines)
            pending.removeAll()
            if !text.isEmpty {
                result.append(Segment(id: result.count, kind: .markdown(text)))
            }
        }

        for (index, line) in lines.enumerated() {
            guard let task = tasksByLine[index] else {
                pending.append(line)
                continue
            }
            flush()
            let indent = line.prefix { $0 == " " || $0 == "\t" }.count
            result.append(
                Segment(
                    id: result.count,
                    kind: .task(
                        lineIndex: index,
                        checked: task.checked,
                        label: task.label,
                        indent: indent
                    )
                )
            )
        }
        flush()
        return result
    }
}
