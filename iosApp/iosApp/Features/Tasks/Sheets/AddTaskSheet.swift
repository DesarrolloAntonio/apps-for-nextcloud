import SwiftUI
import ComposeApp

/// Writes a task down in one go. Everything but its title has something already, which is seen and changed here.
struct AddTaskSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    /// The task it goes inside of, whose list is the only one it can be in.
    let parentTitle: String?
    let lists: [TaskList]
    let now: TaskDate
    /// With `opens`, to go on with what is not here.
    let onAdd: (_ draft: TaskDraft, _ opens: Bool) -> Void
    /// One for each line, when several are pasted.
    let onAddEach: (_ draft: TaskDraft) -> Void

    @State private var draft: TaskDraft
    @State private var isEach = true
    @State private var isPickingDay = false
    /// While the sheet goes, its buttons still take a second touch.
    @State private var isAdded = false
    @FocusState private var isFocused: Bool

    init(
        draft: TaskDraft, parentTitle: String?, lists: [TaskList], now: TaskDate,
        onAdd: @escaping (_ draft: TaskDraft, _ opens: Bool) -> Void,
        onAddEach: @escaping (_ draft: TaskDraft) -> Void
    ) {
        _draft = State(initialValue: draft)
        self.parentTitle = parentTitle
        self.lists = lists
        self.now = now
        self.onAdd = onAdd
        self.onAddEach = onAddEach
    }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    TextField("What is there to do?", text: text, axis: .vertical)
                        .font(.system(size: 22, weight: .semibold))
                        .lineLimit(1...8)
                        .focused($isFocused)
                        .submitLabel(.done)
                        .accessibilityIdentifier("tasks_new_task_title")
                    let tags = draft.tags
                    HStack(spacing: 7) {
                        Image(systemName: "tag").font(.system(size: 13)).accessibilityHidden(true)
                        Text(tags.isEmpty ? String(localized: "Write # to add a tag") : tags.joined(separator: ", "))
                            .fontWeight(tags.isEmpty ? .regular : .semibold)
                    }
                    .font(.system(size: 15))
                    .foregroundStyle(s.secondary)
                    FlowLayout {
                        dateMenu
                        if parentTitle == nil { listMenu }
                        priorityMenu
                    }
                    if isSeveral {
                        Toggle("One task for each line", isOn: $isEach)
                            .accessibilityIdentifier("tasks_each_line")
                    }
                    if !isSeveral || !isEach {
                        Button("More details") { add(opens: true) }
                            .font(.system(size: 15, weight: .medium))
                            .disabled(!draft.isReady)
                            .accessibilityIdentifier("tasks_more_details")
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
            }
            .background { MistBackground() }
            .navigationTitle(
                parentTitle.map { String(localized: "New task inside “\($0)”") } ?? String(localized: "New task")
            )
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(isSeveral && isEach ? "Add \(draft.lines.count) tasks" : "Add") { add(opens: false) }
                        .disabled(!draft.isReady)
                        .accessibilityIdentifier("tasks_add")
                }
            }
            .navigationDestination(isPresented: $isPickingDay) {
                DayCalendar(day: draft.dates.due, now: now) { day in
                    set(dates: draft.dates.withDue(date: day))
                    isPickingDay = false
                }
                .padding(.horizontal, 12)
                .frame(maxHeight: .infinity, alignment: .top)
                .background { MistBackground() }
                .navigationTitle("Pick a date")
                .navigationBarTitleDisplayMode(.inline)
            }
        }
        .presentationDetents([.medium, .large])
        // Once there is something to lose, a swipe down does not throw it away.
        .interactiveDismissDisabled(!draft.text.isBlank)
        .onAppear { isFocused = true }
    }

    private var text: Binding<String> {
        Binding(
            get: { draft.text },
            set: { new in
                if new.isFinished(from: draft.text) {
                    // What was selected when the key was pressed is still part of it.
                    set(text: draft.text)
                    add(opens: false)
                } else {
                    set(text: new)
                }
            }
        )
    }

    private func add(opens: Bool) {
        guard draft.isReady, !isAdded else { return }
        isAdded = true
        dismiss()
        if isSeveral && isEach {
            onAddEach(draft)
        } else {
            set(text: draft.text.inOneLine)
            onAdd(draft, opens)
        }
    }

    private var isSeveral: Bool { draft.lines.count > 1 }

    // MARK: - What it has already

    private var dateMenu: some View {
        let due = draft.dates.due
        let name = due?.fullText(now: now) ?? String(localized: "No date")
        return Menu {
            ForEach(QuickDay.allCases) { quick in
                let day = now.adding(days: quick.rawValue)
                CheckButton(quick.name, isOn: due == day) { set(dates: draft.dates.withDue(date: day)) }
            }
            CheckButton(String(localized: "No date"), isOn: due == nil) { set(dates: draft.dates.withDue(date: nil)) }
            Divider()
            Button("Pick a date") { isPickingDay = true }
        } label: {
            MenuPill(text: name, systemImage: "calendar", isSet: due != nil)
        }
        .accessibilityLabel(String(localized: "Date: \(name)"))
        .accessibilityIdentifier("tasks_new_task_date")
    }

    private var listMenu: some View {
        let list = lists.first { $0.id == draft.listId?.int64Value }
        let name = list?.name ?? String(localized: "Lists")
        return Menu {
            ForEach(lists, id: \.id) { option in
                CheckButton(
                    option.ownerName.map { "\(option.name) · \($0)" } ?? option.name, isOn: option.id == list?.id
                ) { set(listId: option.id) }
            }
        } label: {
            MenuPill(text: name, color: list?.ownColor)
        }
        .accessibilityLabel(String(localized: "List: \(name)"))
        .accessibilityIdentifier("tasks_new_task_list")
    }

    private var priorityMenu: some View {
        let priority = TaskPriority(of: draft.priority)
        return Menu {
            ForEach(TaskPriority.allCases) { option in
                CheckButton(option.name, isOn: option == priority) { set(priority: option.rawValue) }
            }
        } label: {
            MenuPill(
                text: priority == .none ? String(localized: "Priority") : priority.name, systemImage: "flag",
                isSet: priority != .none
            )
        }
        .accessibilityLabel(String(localized: "Priority: \(priority.name)"))
        .accessibilityIdentifier("tasks_new_task_priority")
    }

    private func set(text: String? = nil, listId: Int64? = nil, dates: TaskDates? = nil, priority: Int32? = nil) {
        draft = draft.doCopy(
            text: text ?? draft.text, listId: listId.map(KotlinLong.init(value:)) ?? draft.listId,
            dates: dates ?? draft.dates, priority: priority ?? draft.priority, parentId: draft.parentId
        )
    }
}

/// An option of a menu, with its tick.
private struct CheckButton: View {
    let text: String
    let isOn: Bool
    let action: () -> Void

    init(_ text: String, isOn: Bool, action: @escaping () -> Void) {
        self.text = text
        self.isOn = isOn
        self.action = action
    }

    var body: some View {
        Toggle(text, isOn: Binding(get: { isOn }, set: { _ in action() }))
    }
}

private struct MenuPill: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let text: String
    var systemImage: String?
    var color: Color?
    /// Whether it has something that a task does not have by itself.
    var isSet = false

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 7) {
            if let systemImage {
                Image(systemName: systemImage).font(.system(size: 13, weight: .medium))
            } else {
                Circle().fill(color ?? accent).frame(width: 11, height: 11)
            }
            Text(text).lineLimit(1)
        }
        .font(.system(size: 15, weight: .medium))
        .foregroundStyle(isSet ? accent.mistInk(dark: s.isDark) : s.label)
        .padding(.horizontal, 14)
        .frame(minHeight: 38)
        .background(Capsule().fill(isSet ? accent.opacity(s.isDark ? 0.24 : 0.14) : s.fieldBg))
        .overlay { Capsule().strokeBorder(s.cardRim, lineWidth: 0.5) }
        .contentShape(Capsule())
    }
}
