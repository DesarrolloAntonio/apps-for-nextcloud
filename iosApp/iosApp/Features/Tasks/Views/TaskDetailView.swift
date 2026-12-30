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
                since
            }
            .padding(.top, 4)
            .padding(.bottom, 40)
        }
        .scrollDismissesKeyboard(.interactively)
        // What is being written in one task must not end up in the next one that is opened.
        .id(task.id)
        .accessibilityIdentifier("task_detail")
    }

    /// When it was created and changed for the last time.
    private var since: some View {
        VStack(alignment: .leading, spacing: 2) {
            if let created = task.createdAt { Text("Created: \(created.fullText(now: now))") }
            if let modified = task.modifiedAt { Text("Modified: \(modified.fullText(now: now))") }
        }
        .font(.system(size: 13))
        .foregroundStyle(MistScheme.current(colorScheme).secondary)
        .padding(.horizontal, MistScheme.pad + 6)
        .padding(.top, 20)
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
            // Where it is written, they cannot be touched.
            ForEach(task.title.links, id: \.self) { link in
                Link(destination: link) {
                    SwiftUI.Label((link.host() ?? "") + link.path(), systemImage: "link")
                        .font(.system(size: 15, weight: .medium))
                        .lineLimit(1)
                }
                .accessibilityIdentifier("task_title_link")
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
        // One that was cancelled can still be done.
        let isDone = task.status == .completed
        let ink = isDone ? accent.mistInk(dark: colorScheme == .dark) : accent.mistOnColor
        return Button {
            withAnimation { model.perform { $0.setDone(taskId: task.id, isDone: !isDone) } }
        } label: {
            SwiftUI.Label(
                isDone ? "Mark as not done" : "Mark as done",
                systemImage: isDone ? "arrow.uturn.backward" : "checkmark"
            )
            .font(.system(size: 17, weight: .semibold))
            .foregroundStyle(ink)
            .frame(maxWidth: .infinity, minHeight: 50)
            .background(Capsule().fill(isDone ? accent.opacity(0.16) : accent))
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

    /// Only what has a value gets a line.
    @ViewBuilder
    private var attributes: some View {
        if canChange || hasAttributes {
            MistGroup(radius: MistScheme.smallRadius) {
                SeparatedRows {
                    if task.status != .needsAction {
                        statusMenu {
                            TaskAttribute(
                                icon: "circle.dotted.circle", label: String(localized: "Status"), value: task.status.shownName,
                                isEditable: canChange
                            )
                        }
                        .accessibilityIdentifier("task_status")
                    }
                    if task.status == .completed, let completedAt = task.completedAt {
                        editable {
                            TaskAttribute(
                                icon: "calendar.badge.checkmark",
                                label: String(localized: "task.done", defaultValue: "Done"),
                                value: completedAt.fullText(now: now), isEditable: canChange
                            )
                        } action: { sheet = .completedAt(task) }
                            .accessibilityIdentifier("task_completed_at")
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
        task.status != .needsAction || task.access != .public_ || task.due != nil || task.start != nil || task.priority > 0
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
            editable {
                TaskAttribute(
                    icon: "chart.line.uptrend.xyaxis", label: String(localized: "Progress"),
                    value: (Double(task.percent) / 100).formatted(.percent), isEditable: canChange
                )
            } action: { sheet = .progress(task) }
                .accessibilityIdentifier("task_progress")
        }
        if let repeats = task.repeat {
            editable {
                TaskAttribute(
                    icon: "repeat", label: String(localized: "Repeats"), value: repeats.text, isEditable: canChange
                )
            } action: { sheet = .repetition(task) }
                .accessibilityIdentifier("task_repeat")
        }
        if !task.reminders.isEmpty {
            let dates = TaskDates(start: task.start, due: task.due)
            editable {
                TaskAttribute(
                    icon: "bell", label: String(localized: "Reminders"),
                    value: task.reminders.map { $0.text(now: now, dates: dates) }.joined(separator: "\n"),
                    isEditable: canChange
                )
            } action: { sheet = .reminders(task) }
                .accessibilityIdentifier("task_reminders")
        }
        if !task.location.isBlank {
            opened(
                "mappin.and.ellipse", String(localized: "task.location", defaultValue: "Location"), task.location,
                // A page, or something to look for in a map.
                to: task.location.links.first ?? Self.map(of: task.location)
            ) { sheet = .location(task) }
                .accessibilityIdentifier("task_location")
        }
        if !task.url.isBlank {
            opened("link", String(localized: "Link"), task.url, to: page) { sheet = .url(task) }
                .accessibilityIdentifier("task_url")
        }
        if task.access != .public_ {
            accessMenu {
                TaskAttribute(
                    icon: "lock", label: String(localized: "When the list is shared"), value: task.access.shownName,
                    isEditable: isOwn
                )
            }
            .accessibilityIdentifier("task_access")
        }
    }

    /// The row opens what it says somewhere else, so changing it has its own button.
    private func opened(
        _ icon: String, _ label: String, _ value: String, to url: URL?, onEdit: @escaping () -> Void
    ) -> some View {
        HStack(spacing: 0) {
            let row = TaskAttribute(icon: icon, label: label, value: value, isLink: url != nil)
            if let url { Link(destination: url) { row }.buttonStyle(.plain) } else { row }
            if canChange {
                Button(action: onEdit) {
                    Image(systemName: "pencil")
                        .font(.system(size: 16, weight: .medium))
                        .foregroundStyle(MistScheme.current(colorScheme).secondary)
                        .frame(width: 48, height: 48)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(String(localized: "Edit \(label)"))
            }
        }
        .accessibilityElement(children: .contain)
    }

    private static func map(of place: String) -> URL? {
        var components = URLComponents(string: "https://maps.apple.com/")
        components?.queryItems = [URLQueryItem(name: "q", value: place)]
        return components?.url
    }

    /// Only a page is opened: another app may have written any other thing there. Many are written without how they
    /// begin.
    private var page: URL? {
        let found = task.url.links.first
        return found?.absoluteString.contains(task.url) == true ? found : nil
    }

    /// Who sees it is for the owner of the list to say.
    private var isOwn: Bool { canChange && detail.list?.isShared == false }

    private var lacksSomething: Bool {
        let lacksDates = task.due == nil || task.start == nil || task.repeat == nil || task.reminders.isEmpty
        let lacksPlace = task.location.isBlank || task.url.isBlank || task.tags.isEmpty || task.priority == 0
        let lacksProgress = task.status == .needsAction || (task.percent == 0 && !task.isClosed)
        return lacksDates || lacksPlace || lacksProgress || (task.access == .public_ && isOwn)
    }

    /// What the task does not have, as buttons to put it.
    @ViewBuilder
    private var missing: some View {
        if canChange && lacksSomething {
            // Without a title they look like tags of the task.
            VStack(alignment: .leading, spacing: 10) {
                Text("Add to the task")
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
                    .accessibilityAddTraits(.isHeader)
                missingButtons
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 14)
            .padding(.vertical, 13)
        }
    }

    private var missingButtons: some View {
        FlowLayout {
            if task.due == nil { add("Due date", "task_add_due") { sheet = .dates(task, startsWithStart: false) } }
            if task.start == nil { add("Start date", "task_add_start") { sheet = .dates(task, startsWithStart: true) } }
            if task.priority == 0 {
                priorityMenu { MistAddPill(String(localized: "Priority")) }
                    .accessibilityIdentifier("task_add_priority")
            }
            if task.tags.isEmpty { add("Tags", "task_add_tags") { sheet = .tags(task) } }
            if task.status == .needsAction {
                statusMenu { MistAddPill(String(localized: "Status")) }.accessibilityIdentifier("task_add_status")
            }
            if task.percent == 0 && !task.isClosed { add("Progress", "task_add_progress") { sheet = .progress(task) } }
            // It is counted from one of its dates.
            if task.repeat == nil && (task.due ?? task.start) != nil {
                add("Repeat", "task_add_repeat") { sheet = .repetition(task) }
            }
            if task.reminders.isEmpty { add("Reminder", "task_add_reminder") { sheet = .reminders(task) } }
            if task.location.isBlank {
                Button { sheet = .location(task) } label: {
                    MistAddPill(String(localized: "task.location", defaultValue: "Location"))
                }
                .accessibilityIdentifier("task_add_location")
            }
            if task.url.isBlank { add("Link", "task_add_url") { sheet = .url(task) } }
            if task.access == .public_ && isOwn {
                accessMenu { MistAddPill(String(localized: "When the list is shared")) }
                    .accessibilityIdentifier("task_add_access")
            }
        }
        .buttonStyle(.plain)
    }

    private func add(
        _ name: String.LocalizationValue, _ identifier: String, action: @escaping () -> Void
    ) -> some View {
        Button(action: action) { MistAddPill(String(localized: name)) }.accessibilityIdentifier(identifier)
    }

    @ViewBuilder
    private func statusMenu(@ViewBuilder label: () -> some View) -> some View {
        choice(
            "Status", canChange, TaskStatus.entries, \.shownName, chosen: task.status,
            choose: { status in withAnimation { model.perform { $0.setStatus(taskId: task.id, status: status) } } },
            label: label
        )
    }

    @ViewBuilder
    private func accessMenu(@ViewBuilder label: () -> some View) -> some View {
        choice(
            "When the list is shared", isOwn, TaskAccess.entries, \.shownName, chosen: task.access,
            choose: { access in model.perform { $0.setAccess(taskId: task.id, access: access) } }, label: label
        )
    }

    @ViewBuilder
    private func choice<Option: Hashable>(
        _ title: LocalizedStringKey, _ isOn: Bool, _ options: [Option], _ name: KeyPath<Option, String>, chosen: Option,
        choose: @escaping (Option) -> Void, @ViewBuilder label: () -> some View
    ) -> some View {
        if isOn {
            Menu {
                Picker(title, selection: Binding(get: { chosen }, set: { if $0 != chosen { choose($0) } })) {
                    ForEach(options, id: \.self) { Text($0[keyPath: name]).tag($0) }
                }
            } label: {
                label()
            }
            .buttonStyle(.plain)
        } else {
            label()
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
            TaskDetailHeader(
                String(localized: "Subtasks"),
                aside: detail.subtasksCount == 0
                    ? nil : String(localized: "\(Int(detail.subtasksDone)) of \(Int(detail.subtasksCount))")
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
                                row: item.row, now: now, model: model, sheet: $sheet, onOpen: { onOpenTask(item.id) }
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
