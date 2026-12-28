import SwiftUI
import ComposeApp

/// A task of a list.
struct TaskRowView: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let row: TaskRow
    let now: TaskDate
    /// `false` where the section already says it, so that only the time is told.
    let showsDay: Bool
    var isSelected = false
    let onOpen: () -> Void
    let onSetDone: (Bool) -> Void
    let onToggleSubtasks: () -> Void

    private var task: NextcloudTask { row.task }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 0) {
            TaskMark(task: task, onSetDone: row.canChange ? onSetDone : nil)
            Button(action: onOpen) {
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(task.shownTitle)
                            .font(.system(size: 17, weight: task.isClosed ? .regular : .medium))
                            .strikethrough(task.isClosed)
                            .foregroundStyle(task.isClosed ? s.secondary : s.label)
                            .lineLimit(3)
                        TaskFacts(row: row, now: now, showsDay: showsDay)
                    }
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    if task.isImportant && !task.isClosed {
                        Image(systemName: "star.fill")
                            .font(.system(size: 15))
                            .foregroundStyle(s.accent(.gold).fg)
                            .accessibilityLabel("Important")
                    }
                }
                .padding(.vertical, 11)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(isSelected ? .isSelected : [])
            .accessibilityIdentifier("task_\(task.id)")
            if row.subtasks > 0 {
                Button(action: onToggleSubtasks) {
                    Image(systemName: "chevron.down")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(s.secondary)
                        .rotationEffect(.degrees(row.isExpanded ? 180 : 0))
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(
                    row.isExpanded ? String(localized: "Hide the subtasks of \(task.shownTitle)")
                                   : String(localized: "Show the subtasks of \(task.shownTitle)")
                )
            }
        }
        .padding(.leading, 6 + 28 * CGFloat(row.depth))
        .padding(.trailing, row.subtasks > 0 ? 4 : 16)
        .frame(minHeight: 54)
    }
}

/// Whether the task is done. It is a ring while it is not.
private struct TaskMark: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let task: NextcloudTask
    /// `nil` if it cannot be changed.
    let onSetDone: ((Bool) -> Void)?

    var body: some View {
        let isDone = task.isClosed
        if let onSetDone {
            Button { onSetDone(!isDone) } label: { mark(isDone) }
                .buttonStyle(.plain)
                .sensoryFeedback(.success, trigger: isDone) { _, isDone in isDone }
                .accessibilityLabel(String(localized: "Done: \(task.shownTitle)"))
                .accessibilityValue(Self.name(isDone))
                .accessibilityAddTraits(.isToggle)
                .accessibilityIdentifier("task_mark_\(task.id)")
        } else {
            mark(isDone)
                .opacity(0.4)
                .accessibilityElement()
                .accessibilityLabel(Self.name(isDone))
        }
    }

    private func mark(_ isDone: Bool) -> some View {
        ZStack {
            if isDone {
                Circle().fill(accent)
                Image(systemName: "checkmark")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundStyle(accent.mistOnColor)
            } else {
                Circle().strokeBorder(MistScheme.current(colorScheme).secondary, lineWidth: 1.6)
            }
        }
        .frame(width: 25, height: 25)
        .frame(width: 46, height: 46)
        .contentShape(Rectangle())
    }

    static func name(_ isDone: Bool) -> String {
        isDone ? String(localized: "task.done", defaultValue: "Done") : String(localized: "Not done")
    }
}

/// What there is to know of a task without opening it.
private struct TaskFacts: View {
    @Environment(\.colorScheme) private var colorScheme
    let row: TaskRow
    let now: TaskDate
    let showsDay: Bool

    private static let maxTags = 3

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let task = row.task
        let isLate = !task.isClosed && task.due?.isBefore(now: now) == true
        let date = dateText
        let tags = Array(task.tags.prefix(Self.maxTags))
        if row.list != nil || date != nil || row.subtasks > 0 || task.repeat != nil || !tags.isEmpty
            || !task.notes.isBlank || task.sync != .saved {
            FlowLayout(spacing: 11, lineSpacing: 3) {
                if let list = row.list { TaskListName(list: list) }
                if let date {
                    TaskFact(date, icon: showsDay || isLate ? "calendar" : nil, color: isLate ? s.error : nil)
                }
                if row.subtasks > 0 {
                    TaskFact(
                        String(localized: "\(Int(row.subtasksDone)) of \(Int(row.subtasks))"),
                        icon: "arrow.turn.down.right"
                    )
                }
                if let repeats = task.repeat, !task.isClosed { TaskFact(repeats.text, icon: "repeat") }
                ForEach(tags, id: \.self) { TaskFact($0, icon: "tag") }
                if !task.notes.isBlank {
                    Image(systemName: "text.alignleft")
                        .font(.system(size: 11))
                        .foregroundStyle(s.secondary)
                        .accessibilityLabel(String(localized: "task.notes", defaultValue: "Notes"))
                }
                switch task.sync {
                case .waiting: TaskFact(String(localized: "Not uploaded yet"), icon: "icloud.slash")
                case .needsYou:
                    TaskFact(String(localized: "Needs you"), icon: "exclamationmark.circle", color: s.error)
                default: EmptyView()
                }
            }
        }
    }

    private var dateText: String? {
        let task = row.task
        guard !task.isClosed, let date = task.due ?? task.start else { return nil }
        // A day that is behind is always told: under "Today" it would look like it is for today.
        return showsDay || date.epochDay < now.epochDay ? date.fullText(now: now) : date.timeText
    }
}

private struct TaskFact: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    let icon: String?
    let color: Color?

    init(_ text: String, icon: String?, color: Color? = nil) {
        self.text = text
        self.icon = icon
        self.color = color
    }

    var body: some View {
        HStack(spacing: 4) {
            if let icon { Image(systemName: icon).font(.system(size: 11)).accessibilityHidden(true) }
            Text(text).lineLimit(1)
        }
        .font(.system(size: 13, weight: color == nil ? .regular : .semibold))
        .foregroundStyle(color ?? MistScheme.current(colorScheme).secondary)
    }
}

/// The name goes with its color: the color alone would say nothing to who does not tell it apart.
struct TaskListName: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let list: TaskList

    var body: some View {
        HStack(spacing: 6) {
            Circle()
                .fill(list.ownColor ?? accent)
                .frame(width: 9, height: 9)
            Text(list.name)
                .font(.system(size: 13))
                .foregroundStyle(MistScheme.current(colorScheme).secondary)
                .lineLimit(1)
        }
    }
}
