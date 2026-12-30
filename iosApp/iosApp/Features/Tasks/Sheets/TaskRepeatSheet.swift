import SwiftUI
import ComposeApp

/// On which days a task comes back, and until when.
struct TaskRepeatSheet: View {
    @Environment(\.dismiss) private var dismiss
    /// `nil` if it does not repeat yet.
    let initial: TaskRepeat?
    /// The one of the task, from which the rest is counted.
    let day: TaskDate
    /// `nil` for it not to repeat.
    let onSave: (TaskRepeat?) -> Void

    private enum Days: Hashable { case same, some, position }
    private enum End: Hashable { case never, date, times }

    @State private var every: TaskRepeat.Frequency
    @State private var interval: Int
    @State private var weekDays: Set<Int>
    @State private var days: Days
    @State private var monthDays: Set<Int>
    @State private var months: Set<Int>
    @State private var position: Int
    @State private var positionDays: [Int]
    @State private var end: End
    @State private var until: Date
    @State private var count: Int

    init(initial: TaskRepeat?, day: TaskDate, onSave: @escaping (TaskRepeat?) -> Void) {
        self.initial = initial
        self.day = day
        self.onSave = onSave
        // Of one that is only understood in part, what is not would be saved as if it had been chosen.
        let whole = initial?.isWhole == true ? initial : nil
        let own = Self.weekDay(of: day)
        let monthDay = day.components.day ?? 1
        let chosenDays = whole?.weekDays.map(\.intValue) ?? []
        _every = State(initialValue: whole?.every ?? .week)
        _interval = State(initialValue: Int(initial?.interval ?? 1))
        _weekDays = State(initialValue: Set(chosenDays.isEmpty ? [own] : chosenDays))
        _days = State(initialValue: whole?.position != nil ? .position : whole?.monthDays.isEmpty == false ? .some : .same)
        let chosenMonthDays = whole?.monthDays.map(\.intValue) ?? []
        _monthDays = State(initialValue: Set(chosenMonthDays.isEmpty ? [monthDay] : chosenMonthDays))
        let chosenMonths = whole?.months.map(\.intValue) ?? []
        _months = State(initialValue: Set(chosenMonths.isEmpty ? [day.components.month ?? 1] : chosenMonths))
        _position = State(initialValue: whole?.position?.intValue ?? (monthDay - 1) / 7 + 1)
        _positionDays = State(initialValue: whole?.position == nil ? [own] : chosenDays)
        _end = State(initialValue: whole?.until != nil ? .date : whole?.count != nil ? .times : .never)
        _until = State(
            initialValue: whole?.until.map { TaskDate(epochDay: $0.int64Value, minuteOfDay: nil).date } ?? day.date
        )
        _count = State(initialValue: whole?.count?.intValue ?? 10)
    }

    /// From 1, Monday.
    private static func weekDay(of day: TaskDate) -> Int {
        let sunday = Calendar(identifier: .gregorian).component(.weekday, from: day.date)
        return (sunday + 5) % 7 + 1
    }

    private var chosen: TaskRepeat {
        let isInMonths = every == .month || every == .year
        let hasPosition = isInMonths && days == .position
        let hasMonthDays = isInMonths && days == .some
        // The day of the task goes without saying, except where the months would leave it out.
        let isOwnMonth = months == [day.components.month ?? 1]
        let hasMonths = every == .year && (days != .same || !isOwnMonth)
        let onMonthDays = hasMonthDays ? monthDays.sorted() : hasMonths && days == .same ? [day.components.day ?? 1] : []
        let onWeekDays = every == .week ? weekDays.sorted() : hasPosition ? positionDays : []
        return TaskRepeat(
            every: every, interval: Int32(interval), weekDays: onWeekDays.map { KotlinInt(value: Int32($0)) },
            monthDays: onMonthDays.map { KotlinInt(value: Int32($0)) },
            months: hasMonths ? months.sorted().map { KotlinInt(value: Int32($0)) } : [],
            position: hasPosition ? KotlinInt(value: Int32(position)) : nil,
            count: end == .times ? KotlinInt(value: Int32(count)) : nil,
            until: end == .date ? KotlinLong(value: TaskDate(of: until).epochDay) : nil, isWhole: true
        )
    }

    var body: some View {
        TaskSheetFrame(title: "Repeat", canSave: true, saveIdentifier: "tasks_repeat_save", onSave: { onSave(chosen) }) {
            if initial?.isWhole == false {
                Section { Text("It repeats in a way that this app only shows in part. Saving here replaces it.") }
            }
            Section {
                Picker("Repeat", selection: $every) {
                    Text("repeat.unit.day").tag(TaskRepeat.Frequency.day)
                    Text("repeat.unit.week").tag(TaskRepeat.Frequency.week)
                    Text("repeat.unit.month").tag(TaskRepeat.Frequency.month)
                    Text("repeat.unit.year").tag(TaskRepeat.Frequency.year)
                }
                .pickerStyle(.segmented)
                .labelsHidden()
                Stepper(value: $interval, in: 1...366) {
                    LabeledContent("Every", value: "\(interval)")
                }
                .accessibilityIdentifier("tasks_repeat_interval")
            } footer: {
                Text(chosen.text).font(.system(size: 15, weight: .semibold))
            }
            if every == .week {
                Section { toggles(TaskRepeat.everyDay, $weekDays, columns: 4) { TaskRepeat.weekDayName($0) } }
            }
            if every == .year {
                Section { toggles(Array(1...12), $months, columns: 4, name: TaskRepeat.monthName) }
            }
            if every == .month || every == .year { daysOfMonth }
            Section {
                Picker("Ends", selection: $end) {
                    Text("Never").tag(End.never)
                    Text("On a date").tag(End.date)
                    Text("After some times").tag(End.times)
                }
                switch end {
                case .never: EmptyView()
                case .date: DatePicker("On a date", selection: $until, displayedComponents: .date)
                case .times: Stepper(value: $count, in: 1...366) { Text("\(count) times") }
                }
            }
            if initial != nil {
                Section {
                    Button("Don't repeat", role: .destructive) {
                        dismiss()
                        onSave(nil)
                    }
                    .accessibilityIdentifier("tasks_repeat_stop")
                }
            }
        }
    }

    private var daysOfMonth: some View {
        Section {
            Picker("Which day", selection: $days) {
                Text("Same day").tag(Days.same)
                Text("On these days").tag(Days.some)
                Text("On the…").tag(Days.position)
            }
            switch days {
            case .same: EmptyView()
            case .some: toggles(Array(1...31), $monthDays, columns: 7) { "\($0)" }
            case .position:
                Picker("Which one", selection: $position) {
                    ForEach(TaskRepeat.positions, id: \.self) {
                        Text(TaskRepeat.positionText($0, "").trimmingCharacters(in: .whitespaces)).tag($0)
                    }
                }
                Picker("Which day", selection: $positionDays) {
                    let sets = [TaskRepeat.everyDay, TaskRepeat.workdays, TaskRepeat.weekend]
                    ForEach(TaskRepeat.everyDay.map { [$0] } + sets, id: \.self) {
                        Text(TaskRepeat.daysName($0)).tag($0)
                    }
                }
            }
        }
    }

    /// Several of them, and one at least.
    private func toggles(
        _ options: [Int], _ chosen: Binding<Set<Int>>, columns: Int, name: @escaping (Int) -> String
    ) -> some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: columns), spacing: 6) {
            ForEach(options, id: \.self) { option in
                let isOn = chosen.wrappedValue.contains(option)
                Button {
                    let left = chosen.wrappedValue.symmetricDifference([option])
                    if !left.isEmpty { chosen.wrappedValue = left }
                } label: {
                    TogglePill(text: name(option), isOn: isOn)
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isOn ? .isSelected : [])
            }
        }
    }
}

private struct TogglePill: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    let isOn: Bool

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Text(text)
            .font(.system(size: 15, weight: isOn ? .semibold : .regular))
            .foregroundStyle(isOn ? accent.mistOnColor : s.label)
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            .frame(maxWidth: .infinity, minHeight: 38)
            .background(Capsule().fill(isOn ? accent : s.fieldBg))
            .contentShape(Capsule())
    }
}
