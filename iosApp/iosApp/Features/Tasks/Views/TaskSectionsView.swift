import SwiftUI
import ComposeApp

/// The tasks of the place that is being looked at, or of a search, section by section.
struct TaskSectionsView: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TasksModel
    /// The one that is open beside the list, on an iPad.
    var selectedTaskId: Int64?
    @Binding var sheet: TasksSheet?
    let onOpenTask: (Int64) -> Void
    /// Where the week goes for the tasks of today, which it only counts.
    let onOpenToday: () -> Void

    @State private var showsDone = false

    private var state: TasksUiState { model.state }
    private var isSearch: Bool { !state.searchQuery.isBlank }
    /// The list that is being looked at, if it cannot be changed.
    private var lockedList: TaskList? {
        guard state.view == .list, let list = state.list, !list.canWrite else { return nil }
        return list
    }

    var body: some View {
        ScrollViewReader { scroll in
            List {
                if !state.problems.isEmpty || lockedList != nil || !state.tagFilter.isEmpty {
                    SwiftUI.Section { notices }
                }
                ForEach(model.sections) { section in
                    if section.kind == .done {
                        done(section)
                    } else if section.kind == .today && state.view == .week && !isSearch {
                        SwiftUI.Section { todayOfWeek(section) } header: { header(section) }
                    } else {
                        SwiftUI.Section { rows(section) } header: { header(section) }
                    }
                }
            }
            .listStyle(.insetGrouped)
            .listSectionSpacing(14)
            .scrollContentBackground(.hidden)
            .environment(\.defaultMinListRowHeight, 1)
            .environment(\.defaultMinListHeaderHeight, 1)
            // Another place begins at its top.
            .id("\(model.place) \(isSearch)")
            // The results of a search begin again with each letter.
            .onChange(of: state.searchQuery) {
                if isSearch, let first = model.sections.first?.rows.first { scroll.scrollTo(first.id, anchor: .top) }
            }
        }
        .overlay { if model.sections.isEmpty { nothing } }
        .refreshable { await model.refresh() }
        .onChange(of: state.view) { showsDone = false }
        .animation(.snappy, value: model.sections.map(\.id))
    }

    // MARK: - Rows

    private func rows(_ section: TasksModel.Section) -> some View {
        ForEach(section.rows) { item in
            let isDone = item.row.task.status == .completed
            TaskRowView(
                row: item.row, now: state.now, isSelected: item.id == selectedTaskId, model: model, sheet: $sheet,
                onOpen: { onOpenTask(item.id) }
            )
            .swipeActions(edge: .leading, allowsFullSwipe: true) {
                if item.row.canChange {
                    Button {
                        model.perform { $0.setDone(taskId: item.id, isDone: !isDone) }
                    } label: {
                        SwiftUI.Label(
                            isDone ? "Mark as not done" : "Mark as done",
                            systemImage: isDone ? "arrow.uturn.backward" : "checkmark"
                        )
                    }
                    .tint(MistScheme.current(colorScheme).ok)
                }
            }
            .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                if item.row.canChange {
                    Button(role: .destructive) {
                        model.perform { $0.delete(taskId: item.id) }
                    } label: {
                        SwiftUI.Label("Delete", systemImage: "trash")
                    }
                }
            }
            .taskListRow(isSelected: item.id == selectedTaskId)
            .moveDisabled(!state.canArrange || section.kind == .done || !item.row.canChange)
        }
        .onMove { from, to in move(section, from: from, to: to) }
    }

    /// A task stays among the ones it goes with: inside the same one.
    private func move(_ section: TasksModel.Section, from: IndexSet, to: Int) {
        guard let at = from.first else { return }
        let rows = section.rows.map(\.row)
        let depth = rows[at].depth
        let start = (rows[..<at].lastIndex { $0.depth < depth } ?? -1) + 1
        let end = rows[at...].firstIndex { $0.depth < depth } ?? rows.count
        var siblings: [Int64] = []
        var place = 0
        for index in start..<end where rows[index].depth == depth {
            if index == at { continue }
            // Left in the middle of what another one has inside, it goes after that one.
            if index < to { place = siblings.count + 1 }
            siblings.append(rows[index].task.id)
        }
        let id = rows[at].task.id
        siblings.insert(id, at: place)
        model.perform { $0.putInPlace(taskId: id, taskIds: siblings.map(KotlinLong.init(value:))) }
    }

    @ViewBuilder
    private func header(_ section: TasksModel.Section) -> some View {
        switch section.kind {
        case .overdue:
            TaskSectionHeader(
                String(localized: "Overdue"), aside: "\(section.count)",
                color: MistScheme.current(colorScheme).error
            )
        case .today: TaskSectionHeader(String(localized: "Today"), aside: "\(section.count)")
        case .day:
            if let day = section.day {
                if day.epochDay == state.now.epochDay + 1 {
                    TaskSectionHeader(
                        String(localized: "Tomorrow"),
                        aside: day.text(.dateTime.weekday(.abbreviated).month(.abbreviated).day())
                    )
                } else {
                    TaskSectionHeader(
                        day.text(.dateTime.weekday(.wide)), aside: day.text(.dateTime.month(.abbreviated).day())
                    )
                }
            }
        default: EmptyView()
        }
    }

    private func todayOfWeek(_ section: TasksModel.Section) -> some View {
        Button(action: onOpenToday) {
            HStack(spacing: 12) {
                MistIconTile(systemImage: "calendar.badge.checkmark", accent: .sky)
                Text("\(section.count) tasks")
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(MistScheme.current(colorScheme).label)
                Spacer(minLength: 8)
                MistDisclosure()
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 11)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("tasks_week_today")
        .taskListRow()
    }

    /// The closed tasks, which are there but do not get in the way.
    private func done(_ section: TasksModel.Section) -> some View {
        SwiftUI.Section {
            Button { withAnimation(.snappy) { showsDone.toggle() } } label: {
                let s = MistScheme.current(colorScheme)
                HStack(spacing: 12) {
                    Image(systemName: "checkmark.circle.fill").accessibilityHidden(true)
                    Text(
                        state.view == .today && !isSearch
                            ? String(localized: "Done today") : TasksPlace.completed.name ?? ""
                    )
                    Spacer(minLength: 8)
                    Text("\(section.count)").fontWeight(.semibold)
                    Image(systemName: "chevron.down")
                        .font(.system(size: 13, weight: .semibold))
                        .rotationEffect(.degrees(showsDone ? 180 : 0))
                        .accessibilityHidden(true)
                }
                .font(.system(size: 16))
                .foregroundStyle(s.secondary)
                .padding(.horizontal, 18)
                .padding(.vertical, 14)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityValue(showsDone ? String(localized: "Expanded") : String(localized: "Collapsed"))
            .accessibilityIdentifier("tasks_done")
            .taskListRow()
            if showsDone { rows(section) }
        }
    }

    // MARK: - Around them

    @ViewBuilder
    private var notices: some View {
        if !state.tagFilter.isEmpty {
            FlowLayout {
                ForEach(state.tagFilter.sorted(), id: \.self) { tag in
                    Button {
                        withAnimation(.snappy) { model.perform { $0.filterBy(tags: state.tagFilter.subtracting([tag])) } }
                    } label: {
                        HStack(spacing: 7) {
                            Text(tag).lineLimit(1)
                            Image(systemName: "xmark").font(.system(size: 11, weight: .bold))
                        }
                        .font(.system(size: 15, weight: .medium))
                        .fingerSized()
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(String(localized: "Remove the tag \(tag)"))
                }
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .taskListRow()
        }
        if !state.problems.isEmpty {
            Button { sheet = .problems } label: {
                NoticeRow(
                    text: String(localized: "\(state.problems.count) tasks need you"), icon: "icloud.slash",
                    accent: .rose
                ) { MistDisclosure() }
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("tasks_problems")
            .taskListRow(MistScheme.current(colorScheme).accent(.rose).bg)
        }
        if let lockedList {
            ReadOnlyNotice(list: lockedList)
                .taskListRow(MistScheme.current(colorScheme).accent(.gold).bg)
        }
    }

    private var nothing: some View {
        Group {
            if state.isLoading && !isSearch && state.counts[.all] == 0 {
                ProgressView()
            } else {
                Text(nothingText)
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 40)
            }
        }
        // What is behind can still be pulled to refresh.
        .allowsHitTesting(false)
    }

    private var nothingText: String {
        if isSearch { return String(localized: "No task has that") }
        if !state.tagFilter.isEmpty { return String(localized: "No task here has those tags") }
        switch state.view {
        case .today: return String(localized: "Nothing for today")
        case .week: return String(localized: "Nothing for the next 7 days")
        case .important: return String(localized: "Nothing important")
        case .current: return String(localized: "Nothing to do right now")
        case .completed: return String(localized: "Nothing completed yet")
        default: return String(localized: "No tasks here")
        }
    }
}

// MARK: - Pieces

private struct TaskListRowStyle: ViewModifier {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let isSelected: Bool
    let color: Color?

    func body(content: Content) -> some View {
        let s = MistScheme.current(colorScheme)
        content
            .listRowInsets(EdgeInsets())
            .listRowSeparatorTint(s.separator)
            .listRowBackground(
                // Without the material of the cards: there may be thousands of them, and in a list it is lost.
                Rectangle()
                    .fill(color ?? s.fieldBg)
                    .overlay(isSelected ? accent.opacity(0.14) : .clear)
            )
    }
}

extension View {
    /// A row of a `List` with the glass of the cards of the app.
    func taskListRow(_ color: Color? = nil, isSelected: Bool = false) -> some View {
        modifier(TaskListRowStyle(isSelected: isSelected, color: color))
    }
}

struct TaskSectionHeader: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    let aside: String?
    let color: Color?

    init(_ text: String, aside: String?, color: Color? = nil) {
        self.text = text
        self.aside = aside
        self.color = color
    }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            Text(text)
                .font(.system(size: 17, weight: .bold))
                .foregroundStyle(color ?? s.label)
            if let aside {
                Text(aside)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(s.secondary)
            }
        }
        .textCase(nil)
        .padding(.horizontal, 6)
        .padding(.vertical, 8)
        .listRowInsets(EdgeInsets())
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

private struct NoticeRow<Trailing: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    let icon: String
    let accent: MistAccent
    @ViewBuilder var trailing: () -> Trailing

    var body: some View {
        HStack(spacing: 13) {
            Image(systemName: icon).accessibilityHidden(true)
            Text(text)
                .font(.system(size: 16, weight: .medium))
                .frame(maxWidth: .infinity, alignment: .leading)
            trailing()
        }
        .foregroundStyle(MistScheme.current(colorScheme).accent(accent).fg)
        .padding(.horizontal, 18)
        .padding(.vertical, 14)
        .contentShape(Rectangle())
    }
}

/// Why nothing can be changed: the list is only to read, or the task is private and of somebody else.
struct ReadOnlyNotice: View {
    let list: TaskList?

    var body: some View {
        NoticeRow(text: text, icon: "lock", accent: .gold) { EmptyView() }
    }

    private var text: String {
        guard let owner = list?.ownerName, !owner.isEmpty else {
            return String(localized: "This list can only be read.")
        }
        return list?.canWrite == true
            ? String(localized: "This task is private, and only \(owner) can change it.")
            : String(localized: "\(owner) shares this list with you to read. You can't change its tasks.")
    }
}
