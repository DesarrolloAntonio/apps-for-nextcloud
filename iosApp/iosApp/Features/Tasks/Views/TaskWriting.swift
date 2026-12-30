import SwiftUI
import ComposeApp

/// The title of an open task, which is written on itself. An empty one goes back to what it was.
struct TaskTitleField: View {
    static let font = Font.system(size: 28, weight: .bold)

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.scenePhase) private var scenePhase
    let title: String
    let onRename: (_ title: String, _ from: String) -> Void

    @State private var text: String
    /// What it said when it started to be written: there may be a newer version by now.
    @State private var from: String
    @FocusState private var isFocused: Bool

    init(title: String, onRename: @escaping (_ title: String, _ from: String) -> Void) {
        self.title = title
        self.onRename = onRename
        _text = State(initialValue: title)
        _from = State(initialValue: title)
    }

    var body: some View {
        TextField("Name of the task", text: $text, axis: .vertical)
            .font(Self.font)
            .foregroundStyle(MistScheme.current(colorScheme).label)
            .focused($isFocused)
            .submitLabel(.done)
            .onChange(of: text) { old, new in
                guard new.contains(where: \.isNewline) else { return }
                let isFinished = new.isFinished(from: old)
                text = isFinished ? old : new.inOneLine
                if isFinished { isFocused = false }
            }
            .onChange(of: isFocused) { if !isFocused { save() } }
            .onChange(of: scenePhase) { if scenePhase != .active { save() } }
            .onDisappear(perform: save)
            // While it is being written, what comes from outside waits.
            .onChange(of: title) {
                guard !isFocused || text == from else { return }
                text = title
                from = title
            }
            .accessibilityLabel("Name of the task")
            .accessibilityIdentifier("task_title")
    }

    private func save() {
        let written = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if written.isEmpty {
            text = title
        } else if written != from {
            onRename(written, from)
            from = written
        }
    }
}

/// The notes of an open task: read with their format, and written in Markdown as everywhere else in the app.
struct TaskNotes: View {
    @Environment(\.colorScheme) private var colorScheme
    let task: NextcloudTask
    let canChange: Bool
    let onNotes: (_ notes: String, _ from: String) -> Void

    @State private var isWriting = false
    /// With the last box that was ticked, until it comes back from the device: the next one goes on top of it.
    @State private var ticked: String?

    private var shown: String { ticked ?? task.notes }

    var body: some View {
        if !task.notes.isBlank || canChange {
            TaskDetailHeader(String(localized: "task.notes", defaultValue: "Notes")) {
                if canChange {
                    Button { withAnimation(.snappy) { isWriting.toggle() } } label: {
                        Text(isWriting ? "Done" : "Edit")
                            .font(.system(size: 15, weight: .semibold))
                            .fingerSized()
                    }
                    .accessibilityIdentifier("task_edit_notes")
                }
            }
            MistGroup(radius: MistScheme.smallRadius) {
                if isWriting && canChange {
                    TaskNotesField(notes: task.notes, onNotes: onNotes)
                } else if task.notes.isBlank {
                    Button { isWriting = true } label: {
                        Text("Write something…")
                            .foregroundStyle(MistScheme.current(colorScheme).secondary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(18)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("task_write_notes")
                } else {
                    TaskListMarkdownText(
                        content: shown,
                        onToggle: canChange ? { notes in
                            onNotes(notes, shown)
                            ticked = notes
                        } : nil
                    )
                    .textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(18)
                    .onChange(of: task.notes) { if task.notes == ticked { ticked = nil } }
                    .task(id: ticked) {
                        // If it does not come back, what there is is told.
                        try? await Task.sleep(for: .seconds(3))
                        if !Task.isCancelled { ticked = nil }
                    }
                }
            }
        }
    }
}

/// Where the notes are written. They are saved a moment after the last key, and whichever way one leaves.
private struct TaskNotesField: View {
    @Environment(\.scenePhase) private var scenePhase
    let notes: String
    let onNotes: (_ notes: String, _ from: String) -> Void

    @StateObject private var controller = MarkdownEditorController()
    @State private var text: String
    /// The last text of here, to tell its echo from what somebody else has written.
    @State private var saved: String
    /// Goes up when the text is changed from outside, and not by writing.
    @State private var version = 0

    /// How long after the last key: each time is a change that goes to the server.
    private static let saveAfter = Duration.milliseconds(1_500)

    init(notes: String, onNotes: @escaping (_ notes: String, _ from: String) -> Void) {
        self.notes = notes
        self.onNotes = onNotes
        _text = State(initialValue: notes)
        _saved = State(initialValue: notes)
    }

    var body: some View {
        VStack(spacing: 0) {
            MarkdownFormattingToolbar(controller: controller)
            MarkdownTextView(
                text: $text, documentId: "\(version)", controller: controller,
                // The page scrolls, not the editor.
                scrollsInternally: false, minHeight: 150
            )
            .accessibilityLabel(String(localized: "task.notes", defaultValue: "Notes"))
            .accessibilityIdentifier("task_notes")
        }
        .onAppear { controller.textView?.becomeFirstResponder() }
        .task(id: text) {
            try? await Task.sleep(for: Self.saveAfter)
            if !Task.isCancelled { save() }
        }
        .onChange(of: scenePhase) { if scenePhase != .active { save() } }
        .onDisappear(perform: save)
        .onChange(of: notes) {
            // Written somewhere else, with nothing of here to lose.
            if notes != saved.trimmingTrailingSpace && text == saved {
                text = notes
                version += 1
            }
            if text == notes { saved = notes }
        }
    }

    private func save() {
        guard text != saved else { return }
        let from = saved
        saved = text
        onNotes(text, from)
    }
}

private extension String {
    var trimmingTrailingSpace: String {
        var text = Substring(self)
        while text.last?.isWhitespace == true { text.removeLast() }
        return String(text)
    }
}
