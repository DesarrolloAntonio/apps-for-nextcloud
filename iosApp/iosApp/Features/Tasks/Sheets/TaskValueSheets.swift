import SwiftUI
import ComposeApp

/// The frame of the sheets of a task that are a form.
struct TaskSheetFrame<Content: View>: View {
    @Environment(\.dismiss) private var dismiss
    let title: LocalizedStringKey
    var canSave = true
    /// It closes before saving, unless it has to wait to know how it went.
    var closesOnSave = true
    var saveIdentifier = "tasks_save"
    /// `nil` where everything is done at once, and it can only be closed.
    let onSave: (() -> Void)?
    @ViewBuilder let content: () -> Content

    var body: some View {
        NavigationStack {
            Form { content() }
                .scrollContentBackground(.hidden)
                .background { MistBackground() }
                .navigationTitle(title)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    if let onSave {
                        ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Save") {
                                if closesOnSave { dismiss() }
                                onSave()
                            }
                            .disabled(!canSave)
                            .accessibilityIdentifier(saveIdentifier)
                        }
                    } else {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Close") { dismiss() }.accessibilityIdentifier("tasks_close")
                        }
                    }
                }
        }
        .presentationDetents([.medium, .large])
    }
}

extension TaskDate {
    /// The day of a moment on this device, with its time or for the whole of it.
    convenience init(of date: Date, hasTime: Bool = false) {
        let components = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: date)
        let day = TaskDate(components)?.epochDay ?? 0
        self.init(epochDay: day, minuteOfDay: hasTime ? KotlinInt(value: Self.minuteOfDay(of: date)) : nil)
    }
}

/// How much of the task is done. With all of it, it is done.
struct TaskProgressSheet: View {
    @State var percent: Double
    let onSave: (Int32) -> Void

    var body: some View {
        TaskSheetFrame(title: "Progress", saveIdentifier: "tasks_progress_save", onSave: { onSave(Int32(percent)) }) {
            Section {
                Text((percent / 100).formatted(.percent.precision(.fractionLength(0))))
                    .font(.system(size: 28, weight: .bold))
                Slider(value: $percent, in: 0...100, step: 1) { Text("Progress") }
                    .accessibilityIdentifier("tasks_progress_slider")
            }
        }
    }
}

/// One line of the task: where it is, or its page. Empty takes it away.
struct TaskLineSheet: View {
    let title: LocalizedStringKey
    let hint: LocalizedStringKey
    let isAddress: Bool
    @State var text: String
    let onSave: (String) -> Void
    @FocusState private var isFocused: Bool

    var body: some View {
        TaskSheetFrame(title: title, saveIdentifier: "tasks_line_save", onSave: { onSave(text) }) {
            TextField(hint, text: $text)
                .focused($isFocused)
                .keyboardType(isAddress ? .URL : .default)
                .textInputAutocapitalization(isAddress ? .never : .sentences)
                .autocorrectionDisabled(isAddress)
                .accessibilityIdentifier("tasks_line")
        }
        .onAppear { isFocused = true }
    }
}

/// When a task was done.
struct TaskMomentSheet: View {
    @State var date: Date
    let onSave: (TaskDate) -> Void

    var body: some View {
        TaskSheetFrame(title: "task.done", onSave: { onSave(TaskDate(of: date, hasTime: true)) }) {
            DatePicker("Date and time", selection: $date).datePickerStyle(.graphical).labelsHidden()
        }
    }
}

/// Which task to put another one in.
struct TaskParentSheet: View {
    @Environment(\.dismiss) private var dismiss
    let options: [TasksModel.Row]
    let onPick: (Int64) -> Void
    @State private var query = ""

    var body: some View {
        let shown = query.isBlank
            ? options : options.filter { $0.row.task.title.localizedCaseInsensitiveContains(query) }
        NavigationStack {
            List(shown) { item in
                Button {
                    dismiss()
                    onPick(item.id)
                } label: {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(item.row.task.shownTitle).fontWeight(.medium)
                        if let list = item.row.list { TaskListName(list: list) }
                    }
                    // Looking for one, the ones it is inside of may not be there.
                    .padding(.leading, query.isBlank ? 20 * CGFloat(item.row.depth) : 0)
                }
                .accessibilityIdentifier("tasks_parent_\(item.id)")
            }
            .overlay { if options.isEmpty { Text("There is no other task to put it in").foregroundStyle(.secondary) } }
            .scrollContentBackground(.hidden)
            .background { MistBackground() }
            .searchable(text: $query, prompt: "Search tasks")
            .navigationTitle("Put inside another task")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }
        .presentationDetents([.large])
    }
}

/// The tasks that have all of them are the ones that are seen.
struct TaskFilterSheet: View {
    @ObservedObject var model: TasksModel

    var body: some View {
        let chosen = model.state.tagFilter
        TaskSheetFrame(title: "Filter by tags", onSave: nil) {
            Section {
                ForEach(model.state.tags, id: \.self) { tag in
                    let isOn = chosen.contains(tag)
                    Button {
                        model.perform { $0.filterBy(tags: isOn ? chosen.subtracting([tag]) : chosen.union([tag])) }
                    } label: {
                        HStack {
                            Text(tag)
                            Spacer()
                            if isOn { Image(systemName: "checkmark") }
                        }
                    }
                    .accessibilityAddTraits(isOn ? .isSelected : [])
                    .accessibilityIdentifier("tasks_filter_\(tag)")
                }
            }
            if !chosen.isEmpty {
                Button("Clear filter") { model.perform { $0.filterBy(tags: []) } }
            }
        }
    }
}
