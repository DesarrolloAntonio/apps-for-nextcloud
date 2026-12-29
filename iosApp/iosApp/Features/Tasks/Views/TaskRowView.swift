import SwiftUI
import ComposeApp

/// A task of a list.
struct TaskRowView: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let row: TaskRow
    let now: TaskDate
    var isSelected = false
    let model: TasksModel
    @Binding var sheet: TasksSheet?
    let onOpen: () -> Void

    private var task: NextcloudTask { row.task }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 0) {
            TaskMark(task: task, onSetDone: row.canChange ? setDone : nil)
            Button(action: onOpen) {
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(task.shownTitle)
                            .font(.system(size: 17, weight: task.isClosed ? .regular : .medium))
                            .strikethrough(task.isClosed)
                            .foregroundStyle(task.isClosed ? s.secondary : s.label)
                            .lineLimit(3)
                        TaskFacts(row: row, now: now)
                    }
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(.vertical, 11)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(isSelected ? .isSelected : [])
            .accessibilityIdentifier("task_\(task.id)")
            if !task.isClosed { star }
            if row.subtasks > row.hiddenDone {
                Button(action: toggleSubtasks) {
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
        .padding(.trailing, 4)
        .frame(minHeight: 54)
        .contentShape(.contextMenuPreview, Rectangle())
        .contextMenu {
            TaskMenuItems(
                task: task, subtasksDone: Int(row.subtasksDone), isInside: task.parentUid != nil,
                canChange: row.canChange, model: model, sheet: $sheet
            )
        }
    }

    /// One touch makes it important, or not important any more.
    @ViewBuilder
    private var star: some View {
        let isImportant = task.isImportant
        if row.canChange || isImportant {
            let s = MistScheme.current(colorScheme)
            Button { model.perform { $0.setImportant(taskId: task.id, isImportant: !isImportant) } } label: {
                Image(systemName: isImportant ? "star.fill" : "star")
                    .font(.system(size: 16))
                    .foregroundStyle(isImportant ? s.accent(.gold).fg : s.secondary.opacity(0.7))
                    .frame(width: 40, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(!row.canChange)
            .accessibilityLabel(
                isImportant ? String(localized: "Not important: \(task.shownTitle)")
                            : String(localized: "Mark as important: \(task.shownTitle)")
            )
            .accessibilityIdentifier("task_star_\(task.id)")
        }
    }

    private func setDone(_ isDone: Bool) {
        withAnimation { model.perform { $0.setDone(taskId: task.id, isDone: isDone) } }
    }

    private func toggleSubtasks() {
        withAnimation(.snappy) { model.perform { $0.setExpanded(taskId: task.id, isExpanded: !row.isExpanded) } }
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
        let isDone = task.status == .completed
        if let onSetDone {
            Button { onSetDone(!isDone) } label: { mark(isDone) }
                .buttonStyle(.plain)
                .sensoryFeedback(.success, trigger: isDone) { _, isDone in isDone }
                .accessibilityLabel(String(localized: "Done: \(task.shownTitle)"))
                .accessibilityValue(task.status == .cancelled ? task.status.shownName : Self.name(isDone))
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
                let ink = MistScheme.current(colorScheme).secondary
                Circle().strokeBorder(ink, lineWidth: 1.6)
                // It is over, but nobody did it.
                if task.status == .cancelled {
                    Image(systemName: "xmark").font(.system(size: 11, weight: .bold)).foregroundStyle(ink)
                }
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

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let task = row.task
        let isLate = !task.isClosed && task.due?.isBefore(now: now) == true
        let date = dateText
        // It cannot be begun yet, and when it is due does not tell that.
        let start = task.isClosed ? nil : task.start.flatMap { $0.epochDay > now.epochDay ? $0 : nil }
        if row.list != nil || date != nil || row.subtasks > 0 || task.repeat != nil || !task.tags.isEmpty
            || !task.notes.isBlank || task.sync != .saved || task.pinned || !task.reminders.isEmpty
            || task.percent > 0 || task.priority > 0 || task.completedAt != nil {
            FlowLayout(spacing: 11, lineSpacing: 3) {
                if task.pinned { small("pin.fill", String(localized: "Pinned")) }
                if let list = row.list { TaskListName(list: list) }
                if let start { TaskFact(String(localized: "Starts: \(start.fullText(now: now))"), icon: "play") }
                if let date, start == nil || task.due != nil {
                    TaskFact(date, icon: row.showsDay || isLate ? "calendar" : nil, color: isLate ? s.error : nil)
                }
                if task.status == .completed, let doneAt = task.completedAt {
                    TaskFact(doneAt.fullText(now: now), icon: "calendar.badge.checkmark")
                }
                // The ones before it have a star.
                if task.priority >= 5, !task.isClosed {
                    TaskFact(TaskPriority(of: task.priority).name, icon: "flag")
                }
                if task.percent > 0, task.percent < 100, !task.isClosed {
                    TaskFact((Double(task.percent) / 100).formatted(.percent), icon: "chart.line.uptrend.xyaxis")
                }
                if row.subtasks > 0 {
                    TaskFact(
                        String(localized: "\(Int(row.subtasksDone)) of \(Int(row.subtasks))"),
                        icon: "arrow.turn.down.right"
                    )
                }
                if let repeats = task.repeat, !task.isClosed { TaskFact(repeats.shortText, icon: "repeat") }
                if !task.reminders.isEmpty, !task.isClosed { small("bell", String(localized: "Reminders")) }
                ForEach(task.tags, id: \.self) { TaskFact($0, icon: "tag") }
                if !task.notes.isBlank {
                    small("text.alignleft", String(localized: "task.notes", defaultValue: "Notes"))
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

    private func small(_ icon: String, _ name: String) -> some View {
        Image(systemName: icon)
            .font(.system(size: 11))
            .foregroundStyle(MistScheme.current(colorScheme).secondary)
            .accessibilityLabel(name)
    }

    private var dateText: String? {
        let task = row.task
        guard !task.isClosed, let date = task.due ?? task.start else { return nil }
        return row.showsDay ? date.fullText(now: now) : date.timeText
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
