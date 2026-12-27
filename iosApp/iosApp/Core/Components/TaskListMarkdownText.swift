import SwiftUI
// `CardChecklistKt` / `ChecklistLine` live in `core/model`, that is, in the Kotlin framework: without
// this import they are not visible.
import ComposeApp

/// Reading markdown with **tappable** task checkboxes, the twin of Android's `TaskListMarkdown`.
///
/// `MarkdownText` on its own draws the checkboxes but does not react to taps.
///
/// The split is the same as on Android: this view draws the task lines, and the runs
/// that are not tasks pile up and are sent in one go to `MarkdownText`. One `MarkdownText` per line
/// would split paragraphs and code blocks.
///
/// - Parameter onToggle: `nil` = read only, same as Android.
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
        let text = MarkdownText.inline(label)
        let toggle = onToggle.map { onToggle in
            { onToggle(CardChecklistKt.toggleTaskAt(content: content, lineIndex: Int32(lineIndex))) }
        }
        let box = Image(systemName: checked ? "checkmark.square.fill" : "square")
            .font(.body)
            .foregroundStyle(checked ? Color.accentColor : .secondary)
        let words = Text(text)
            .font(.body)
            .strikethrough(checked, color: .secondary)
            .foregroundStyle(checked ? .secondary : .primary)
            .frame(maxWidth: .infinity, alignment: .leading)

        HStack(alignment: .top, spacing: 8) {
            if indent > 0 {
                Spacer().frame(width: CGFloat(indent) * 8)
            }
            if let toggle, text.runs.contains(where: { $0.link != nil }) {
                // Inside a button a link cannot be opened: touching it would tick the task. Here only the box ticks it.
                Button(action: toggle) { box.contentShape(Rectangle().inset(by: -10)) }
                    .buttonStyle(.plain)
                    .accessibilityLabel(String(text.characters))
                    .accessibilityAddTraits(checked ? .isSelected : [])
                words
            } else if let toggle {
                Button(action: toggle) {
                    HStack(alignment: .top, spacing: 8) {
                        box
                        words
                    }
                    .contentShape(Rectangle())
                }
                // `.plain` and not `.borderless`: the latter tints the label with the accent colour and the
                // task text would come out blue, instead of the primary/secondary it should be.
                .buttonStyle(.plain)
            } else {
                box
                words
            }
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
