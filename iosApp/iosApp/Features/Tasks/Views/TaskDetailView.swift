import SwiftUI
import ComposeApp

/// A task with everything it has. It is changed right where it is read.
struct TaskDetailView: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let detail: TaskDetail
    @ObservedObject var model: TasksModel
    @Binding var sheet: TasksSheet?
    let onOpenTask: (Int64) -> Void

    private var task: NextcloudTask { detail.task }
    private var now: TaskDate { model.state.now }
    private var canChange: Bool { detail.canChange }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                header
                Group {
                    if canChange { doneButton } else { readOnlyNotice }
                    attributes
                }
                .padding(.top, 16)
                subtasks
                TaskNotes(task: task, canChange: canChange) { notes, from in
                    model.perform { [id = task.id] in $0.setNotes(taskId: id, notes: notes, from: from) }
                }
            }
            .padding(.top, 4)
            .padding(.bottom, 40)
        }
        .scrollDismissesKeyboard(.interactively)
        // What is being written in one task must not end up in the next one that is opened.
        .id(task.id)
        .accessibilityIdentifier("task_detail")
    }

    // MARK: - Header

    private var header: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let list = detail.list { TaskListName(list: list) }
            if canChange {
                TaskTitleField(title: task.title) { [id = task.id] title, from in
                    model.perform { $0.rename(taskId: id, title: title, from: from) }
                }
            } else {
                Text(task.shownTitle)
                    .font(TaskTitleField.font)
                    .foregroundStyle(MistScheme.current(colorScheme).label)
                    .accessibilityAddTraits(.isHeader)
            }
            if let parent = detail.parent {
                Button { onOpenTask(parent.id) } label: {
                    SwiftUI.Label("Part of \(parent.shownTitle)", systemImage: "arrow.turn.left.up")
                        .font(.system(size: 15, weight: .medium))
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                }
            }
            if !task.tags.isEmpty {
                let tags = FlowLayout(spacing: 7) { ForEach(task.tags, id: \.self) { MistChip($0) } }
                if canChange {
                    Button { sheet = .tags(task) } label: { tags }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("task_tags")
                } else {
                    tags
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, MistScheme.pad + 6)
    }

    private var doneButton: some View {
        let ink = task.isClosed ? accent.mistInk(dark: colorScheme == .dark) : accent.mistOnColor
        return Button {
            withAnimation { model.perform { $0.setDone(taskId: task.id, isDone: !task.isClosed) } }
        } label: {
            SwiftUI.Label(
                task.isClosed ? "Mark as not done" : "Mark as done",
                systemImage: task.isClosed ? "arrow.uturn.backward" : "checkmark"
            )
            .font(.system(size: 17, weight: .semibold))
            .foregroundStyle(ink)
            .frame(maxWidth: .infinity, minHeight: 50)
            .background(Capsule().fill(task.isClosed ? accent.opacity(0.16) : accent))
            .contentShape(Capsule())
        }
        .buttonStyle(ScaleButtonStyle())
        .padding(.horizontal, MistScheme.pad)
        .accessibilityIdentifier("task_done")
    }

    private var readOnlyNotice: some View {
        ReadOnlyNotice(list: detail.list)
            .background(MistScheme.current(colorScheme).accent(.gold).bg)
            .clipShape(RoundedRectangle(cornerRadius: MistScheme.smallRadius, style: .continuous))
            .padding(.horizontal, MistScheme.pad)
    }

    // MARK: - What it has

    /// Only what has a value gets a line. What this app does not let change is told too: other apps set it, and it
    /// counts.
    @ViewBuilder
    private var attributes: some View {
        if canChange || hasAttributes {
            MistGroup(radius: MistScheme.smallRadius) {
                SeparatedRows {
                    if task.isClosed, let completedAt = task.completedAt {
                        TaskAttribute(
                            icon: "calendar.badge.checkmark",
                            label: String(localized: "task.done", defaultValue: "Done"),
                            value: completedAt.fullText(now: now)
                        )
                    }
                    dates
                    if task.priority > 0 {
                        priorityMenu {
                            TaskAttribute(
                                icon: "flag", label: String(localized: "Priority"),
                                value: TaskPriority(of: task.priority).name, isEditable: canChange
                            )
                        }
                        .accessibilityIdentifier("task_priority")
                    }
                    others
                    missing
                }
            }
        }
    }

    private var hasAttributes: Bool {
        task.isClosed && task.completedAt != nil || task.due != nil || task.start != nil || task.priority > 0
            || hasProgress || task.repeat != nil || !task.reminders.isEmpty
            || !task.location.isBlank || !task.url.isBlank
    }

    private var hasProgress: Bool { task.percent > 0 && task.percent < 100 && !task.isClosed }

    @ViewBuilder
    private var dates: some View {
        if let due = task.due {
            editable {
                TaskAttribute(
                    icon: "calendar", label: String(localized: "Due"), value: due.fullText(now: now),
                    isLate: !task.isClosed && due.isBefore(now: now), isEditable: canChange
                )
            } action: { sheet = .dates(task, startsWithStart: false) }
                .accessibilityIdentifier("task_due")
        }
        if let start = task.start {
            editable {
                TaskAttribute(
                    icon: "play", label: String(localized: "Start"), value: start.fullText(now: now),
                    isEditable: canChange
                )
            } action: { sheet = .dates(task, startsWithStart: true) }
                .accessibilityIdentifier("task_start")
        }
    }

    /// A button only if the task can be changed: one that is off is told in grey, and here it is to be read.
    @ViewBuilder
    private func editable(@ViewBuilder row: () -> some View, action: @escaping () -> Void) -> some View {
        if canChange {
            Button(action: action, label: row).buttonStyle(.plain)
        } else {
            row()
        }
    }

    @ViewBuilder
    private var others: some View {
        if hasProgress {
            TaskAttribute(
                icon: "chart.line.uptrend.xyaxis", label: String(localized: "Progress"),
                value: (Double(task.percent) / 100).formatted(.percent)
            )
        }
        if let repeats = task.repeat {
            TaskAttribute(icon: "repeat", label: String(localized: "Repeats"), value: repeats.text)
        }
        if !task.reminders.isEmpty {
            TaskAttribute(
                icon: "bell", label: String(localized: "Reminder · set in another app"),
                value: task.reminders.map { $0.text(now: now) }.joined(separator: "\n")
            )
        }
        if !task.location.isBlank {
            TaskAttribute(
                icon: "mappin.and.ellipse", label: String(localized: "task.location", defaultValue: "Location"),
                value: task.location
            )
        }
        if !task.url.isBlank {
            let row = TaskAttribute(
                icon: "link", label: String(localized: "Link"), value: task.url, isLink: page != nil
            )
            if let page {
                Link(destination: page) { row }.buttonStyle(.plain)
            } else {
                row
            }
        }
    }

    /// Only a page is opened: another app may have written any other thing there.
    private var page: URL? {
        guard let url = URL(string: task.url), ["http", "https"].contains(url.scheme?.lowercased()) else { return nil }
        return url
    }

    /// What the task does not have, as buttons to put it.
    @ViewBuilder
    private var missing: some View {
        if canChange && (task.due == nil || task.start == nil || task.priority == 0 || task.tags.isEmpty) {
            FlowLayout {
                if task.due == nil {
                    Button { sheet = .dates(task, startsWithStart: false) } label: {
                        MistAddPill(String(localized: "Due date"))
                    }
                    .accessibilityIdentifier("task_add_due")
                }
                if task.start == nil {
                    Button { sheet = .dates(task, startsWithStart: true) } label: {
                        MistAddPill(String(localized: "Start date"))
                    }
                    .accessibilityIdentifier("task_add_start")
                }
                if task.priority == 0 {
                    priorityMenu { MistAddPill(String(localized: "Priority")) }
                        .accessibilityIdentifier("task_add_priority")
                }
                if task.tags.isEmpty {
                    Button { sheet = .tags(task) } label: { MistAddPill(String(localized: "Tags")) }
                        .accessibilityIdentifier("task_add_tags")
                }
            }
            .buttonStyle(.plain)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 14)
            .padding(.vertical, 13)
        }
    }

    @ViewBuilder
    private func priorityMenu(@ViewBuilder label: () -> some View) -> some View {
        if canChange {
            Menu {
                Picker("Priority", selection: Binding(
                    get: { TaskPriority(of: task.priority) },
                    set: { priority in model.perform { $0.setPriority(taskId: task.id, priority: priority.rawValue) } }
                )) {
                    ForEach(TaskPriority.allCases) { Text($0.name).tag($0) }
                }
            } label: {
                label()
            }
            .buttonStyle(.plain)
        } else {
            label()
        }
    }

    // MARK: - Subtasks

    @ViewBuilder
    private var subtasks: some View {
        if !detail.subtasks.isEmpty || canChange {
            let own = detail.subtasks.filter { $0.depth == 0 }
            TaskDetailHeader(
                String(localized: "Subtasks"),
                aside: own.isEmpty ? nil : String(localized: "\(own.count { $0.task.isClosed }) of \(own.count)")
            ) {
                if canChange {
                    Button {
                        let id = KotlinLong(value: task.id)
                        sheet = .add(model.viewModel.doNewDraft(parentId: id), parentTitle: task.shownTitle)
                    } label: {
                        SwiftUI.Label("Add", systemImage: "plus")
                            .font(.system(size: 15, weight: .semibold))
                            .fingerSized()
                    }
                    .accessibilityIdentifier("task_add_subtask")
                }
            }
            if !detail.subtasks.isEmpty {
                MistGroup(radius: MistScheme.smallRadius) {
                    LazyVStack(spacing: 0) {
                        ForEach(detail.subtasks.map(TasksModel.Row.init)) { item in
                            if item.id != detail.subtasks.first?.task.id {
                                Rectangle()
                                    .fill(MistScheme.current(colorScheme).separator)
                                    .frame(height: 0.5)
                                    .padding(.leading, 52)
                            }
                            TaskRowView(
                                row: item.row, now: now, showsDay: true,
                                onOpen: { onOpenTask(item.id) },
                                onSetDone: { isDone in
                                    withAnimation { model.perform { $0.setDone(taskId: item.id, isDone: isDone) } }
                                },
                                onToggleSubtasks: {
                                    withAnimation(.snappy) {
                                        model.perform {
                                            $0.setExpanded(taskId: item.id, isExpanded: !item.row.isExpanded)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Pieces

extension View {
    /// As big as a finger, without taking more room than what is seen.
    func fingerSized() -> some View {
        frame(minWidth: 44, minHeight: 44)
            .contentShape(Rectangle())
            .padding(.vertical, -13)
    }
}

struct TaskDetailHeader<Action: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    let aside: String?
    @ViewBuilder var action: () -> Action

    init(_ text: String, aside: String? = nil, @ViewBuilder action: @escaping () -> Action) {
        self.text = text
        self.aside = aside
        self.action = action
    }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            Text(text)
                .font(.system(size: 17, weight: .bold))
                .foregroundStyle(s.label)
                .accessibilityAddTraits(.isHeader)
            if let aside {
                Text(aside)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(s.secondary)
            }
            Spacer(minLength: 8)
            action()
        }
        .padding(.horizontal, MistScheme.pad + 6)
        .padding(.top, 26)
        .padding(.bottom, 10)
    }
}

/// Rows with a line between each two, whichever there are.
private struct SeparatedRows<Rows: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    @ViewBuilder let rows: () -> Rows

    var body: some View {
        Group(subviews: rows()) { rows in
            ForEach(rows) { row in
                if row.id != rows.first?.id {
                    Rectangle()
                        .fill(MistScheme.current(colorScheme).separator)
                        .frame(height: 0.5)
                        .padding(.leading, 62)
                }
                row
            }
        }
    }
}

/// Something a task has.
private struct TaskAttribute: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let icon: String
    let label: String
    let value: String
    var isLate = false
    var isLink = false
    /// `false` for what this app only shows.
    var isEditable = false

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 13) {
            MistIconTile(systemImage: icon, accent: .sky)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 1) {
                Text(label)
                    .font(.system(size: 13))
                    .foregroundStyle(s.secondary)
                Text(value)
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(isLate ? s.error : isLink ? accent.mistInk(dark: s.isDark) : s.label)
                    .lineLimit(4)
            }
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            if isEditable { MistDisclosure().accessibilityHidden(true) }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
    }
}
