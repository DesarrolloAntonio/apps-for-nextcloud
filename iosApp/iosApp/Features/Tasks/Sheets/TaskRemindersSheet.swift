import SwiftUI
import ComposeApp

struct TaskRemindersSheet: View {
    /// The ones of the task: a reminder is counted from one of them.
    let dates: TaskDates
    let now: TaskDate
    /// With the ones there were when it was opened, because there may be others by now.
    let onSave: (_ reminders: [TaskReminder], _ from: [TaskReminder]) -> Void

    @State private var from: [TaskReminder]
    @State private var reminders: [TaskReminder]
    @State private var isFromStart: Bool
    @State private var amount = 1
    @State private var unit = TaskReminder.hour
    @State private var isAfter = false
    @State private var moment: Date

    init(
        reminders: [TaskReminder], dates: TaskDates, now: TaskDate,
        onSave: @escaping (_ reminders: [TaskReminder], _ from: [TaskReminder]) -> Void
    ) {
        _from = State(initialValue: reminders)
        _reminders = State(initialValue: reminders)
        _isFromStart = State(initialValue: dates.due == nil)
        // Tomorrow at nine, as on the web.
        let morning = TaskDate(epochDay: now.epochDay + 1, minuteOfDay: KotlinInt(value: 9 * 60))
        _moment = State(initialValue: morning.date)
        self.dates = dates
        self.now = now
        self.onSave = onSave
    }

    private var date: TaskDate? { isFromStart ? dates.start : dates.due }

    /// The usual ones, as on the web. For a whole day, at nine in the morning.
    private var usual: [TaskReminder] {
        let (hour, day) = (TaskReminder.hour, TaskReminder.day)
        let minutes = date?.minuteOfDay == nil
            ? [0, 1, 2, 7].map { $0 * day - 9 * hour } : [0, 10, 30, hour, 2 * hour, day, 2 * day]
        return minutes.map(reminder(before:)).filter { !reminders.contains($0) }
    }

    private func reminder(before minutes: Int) -> TaskReminder {
        TaskReminder(minutesBefore: KotlinInt(value: Int32(minutes)), isFromStart: isFromStart, at: nil)
    }

    private func add(_ reminder: TaskReminder) {
        if !reminders.contains(reminder) { withAnimation { reminders.append(reminder) } }
    }

    var body: some View {
        TaskSheetFrame(
            title: "Reminders", canSave: true, saveIdentifier: "tasks_reminders_save", onSave: { onSave(reminders, from) }
        ) {
            Section {
                if reminders.isEmpty { Text("No reminders").foregroundStyle(.secondary) }
                ForEach(reminders, id: \.self) { reminder in
                    let text = reminder.text(now: now, dates: dates)
                    HStack {
                        Text(text)
                        Spacer()
                        Button { withAnimation { reminders.removeAll { $0 == reminder } } } label: {
                            Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                        }
                        .buttonStyle(.borderless)
                        .accessibilityLabel(String(localized: "Remove \(text)"))
                    }
                }
            } footer: {
                Text("They go with the task, for the calendar apps that give notice of them. Nextcloud does not.")
            }
            if date != nil || dates.start != nil || dates.due != nil {
                Section("Add a reminder") {
                    if dates.start != nil && dates.due != nil {
                        Picker("Counted from", selection: $isFromStart) {
                            Text("Start").tag(true)
                            Text("Due").tag(false)
                        }
                        .pickerStyle(.segmented)
                        .labelsHidden()
                    }
                    ForEach(usual, id: \.self) { option in
                        Button(option.text(now: now, dates: isFromStart ? TaskDates(start: date, due: nil)
                                                                        : TaskDates(start: nil, due: date))) {
                            add(option)
                        }
                        .accessibilityIdentifier("tasks_reminder_\(option.minutesBefore?.intValue ?? 0)")
                    }
                }
                Section {
                    Stepper(value: $amount, in: 1...999) { LabeledContent("How long", value: "\(amount)") }
                    Picker("Unit", selection: $unit) {
                        Text("Minutes").tag(1)
                        Text("Hours").tag(TaskReminder.hour)
                        Text("Days").tag(TaskReminder.day)
                        Text("Weeks").tag(TaskReminder.week)
                    }
                    Picker("Before or after", selection: $isAfter) {
                        Text("Before").tag(false)
                        Text("After").tag(true)
                    }
                    Button("Add") { add(reminder(before: amount * unit * (isAfter ? -1 : 1))) }
                }
            }
            Section {
                DatePicker("Date and time", selection: $moment)
                Button("Add") { add(TaskReminder(minutesBefore: nil, isFromStart: true, at: TaskDate(of: moment, hasTime: true))) }
            }
        }
    }
}
