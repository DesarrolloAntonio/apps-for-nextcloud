import SwiftUI
import UIKit
import ComposeApp

/// The days that are one touch away, by how many are left for them.
enum QuickDay: Int64, CaseIterable, Identifiable {
    case today = 0
    case tomorrow = 1
    case nextWeek = 7

    var id: Int64 { rawValue }

    var name: String {
        switch self {
        case .today: return String(localized: "Today")
        case .tomorrow: return String(localized: "Tomorrow")
        case .nextWeek: return String(localized: "In a week")
        }
    }
}

/// When a task starts and when it is due. Both together, because one cannot be told in a way and the other in another:
/// see `TaskDates`.
struct TaskDatesSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let now: TaskDate
    /// With the ones there were when it was opened, because there may be others by now.
    let onSave: (_ dates: TaskDates, _ from: TaskDates) -> Void

    @State private var from: TaskDates
    @State private var dates: TaskDates
    @State private var isStart: Bool

    /// What a date that gets a time starts with: nine in the morning.
    private static let morning: Int32 = 9 * 60

    init(
        dates: TaskDates, startsWithStart: Bool, now: TaskDate,
        onSave: @escaping (_ dates: TaskDates, _ from: TaskDates) -> Void
    ) {
        _from = State(initialValue: dates)
        _dates = State(initialValue: dates)
        _isStart = State(initialValue: startsWithStart)
        self.now = now
        self.onSave = onSave
    }

    private var date: TaskDate? { isStart ? dates.start : dates.due }
    private var hasDate: Bool { dates.start != nil || dates.due != nil }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    HStack(spacing: 8) {
                        side(String(localized: "Start"), dates.start, isSelected: isStart) { isStart = true }
                        side(String(localized: "Due"), dates.due, isSelected: !isStart) { isStart = false }
                    }
                    quickDays
                    DayCalendar(day: date, now: now) { set(day: $0.epochDay) }
                        .padding(8)
                        .mistCard(radius: MistScheme.smallRadius)
                    time
                    if date != nil {
                        Button("Remove date", role: .destructive) { set(nil) }
                            .padding(.vertical, 8)
                            .accessibilityIdentifier("tasks_remove_date")
                    }
                }
                .padding(MistScheme.pad)
            }
            .background { MistBackground() }
            .navigationTitle("Dates")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        dismiss()
                        onSave(dates, from)
                    }
                    .accessibilityIdentifier("tasks_save_dates")
                }
            }
        }
    }

    private func set(_ new: TaskDate?) {
        dates = isStart ? dates.withStart(date: new) : dates.withDue(date: new)
    }

    private func set(day: Int64) {
        set(TaskDate(epochDay: day, minuteOfDay: (date ?? dates.due ?? dates.start)?.minuteOfDay))
    }

    private func side(
        _ name: String, _ date: TaskDate?, isSelected: Bool, action: @escaping () -> Void
    ) -> some View {
        let s = MistScheme.current(colorScheme)
        return Button(action: action) {
            VStack(alignment: .leading, spacing: 2) {
                Text(name).font(.system(size: 13))
                Text(date?.fullText(now: now) ?? String(localized: "None"))
                    .font(.system(size: 16, weight: .semibold))
            }
            .foregroundStyle(isSelected ? accent.mistInk(dark: s.isDark) : s.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .background(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .fill(isSelected ? accent.opacity(s.isDark ? 0.24 : 0.14) : s.fieldBg)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private var quickDays: some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 8) {
            ForEach(QuickDay.allCases) { quick in
                let day = now.epochDay + quick.rawValue
                let isOn = date?.epochDay == day
                Button { set(day: day) } label: {
                    Text(quick.name)
                        .font(.system(size: 14, weight: .medium))
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                        .foregroundStyle(isOn ? accent.mistOnColor : s.label)
                        .frame(maxWidth: .infinity, minHeight: 36)
                        .background(Capsule().fill(isOn ? accent : s.fieldBg))
                        .contentShape(Capsule())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isOn ? .isSelected : [])
            }
        }
    }

    private var time: some View {
        VStack(spacing: 0) {
            Toggle("All day", isOn: Binding(
                get: { dates.isAllDay },
                set: { isAllDay in
                    withAnimation(.snappy) {
                        dates = dates.withTime(minuteOfDay: isAllDay ? nil : KotlinInt(value: Self.morning))
                    }
                }
            ))
            .disabled(!hasDate)
            .frame(minHeight: 50)
            .accessibilityIdentifier("tasks_all_day")
            if let date, date.minuteOfDay != nil {
                Divider()
                DatePicker(
                    "Time",
                    selection: Binding(
                        get: { date.date },
                        set: { moment in
                            let minute = KotlinInt(value: TaskDate.minuteOfDay(of: moment))
                            set(TaskDate(epochDay: date.epochDay, minuteOfDay: minute))
                        }
                    ),
                    displayedComponents: .hourAndMinute
                )
                .frame(minHeight: 50)
                .accessibilityIdentifier("tasks_time")
            }
        }
        .padding(.horizontal, 18)
        .mistCard(radius: MistScheme.smallRadius)
    }
}

/// A month where a day is chosen. The one of SwiftUI cannot be without a day: with none it would show today as chosen,
/// and touching it would do nothing.
struct DayCalendar: UIViewRepresentable {
    @Environment(\.appAccent) private var accent
    let day: TaskDate?
    let now: TaskDate
    let onPick: (TaskDate) -> Void

    func makeUIView(context: Context) -> UICalendarView {
        let view = UICalendarView()
        // The days are counted with it, whatever the calendar of the user is.
        var calendar = Calendar(identifier: .gregorian)
        calendar.locale = .current
        calendar.firstWeekday = Calendar.current.firstWeekday
        view.calendar = calendar
        view.locale = .current
        view.selectionBehavior = UICalendarSelectionSingleDate(delegate: context.coordinator)
        view.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        view.visibleDateComponents = components(day ?? now, in: view)
        return view
    }

    func updateUIView(_ view: UICalendarView, context: Context) {
        context.coordinator.day = day
        context.coordinator.onPick = onPick
        view.tintColor = UIColor(accent.mistControlTint)
        guard let selection = view.selectionBehavior as? UICalendarSelectionSingleDate else { return }
        let new = day.map { components($0, in: view) }
        if selection.selectedDate.flatMap(TaskDate.init(_:))?.epochDay != day?.epochDay {
            selection.setSelected(new, animated: true)
            if let new { view.setVisibleDateComponents(new, animated: true) }
        }
    }

    private func components(_ day: TaskDate, in view: UICalendarView) -> DateComponents {
        var components = day.components
        components.calendar = view.calendar
        return components
    }

    func makeCoordinator() -> Coordinator { Coordinator(onPick: onPick) }

    final class Coordinator: NSObject, UICalendarSelectionSingleDateDelegate {
        var day: TaskDate?
        var onPick: (TaskDate) -> Void
        init(onPick: @escaping (TaskDate) -> Void) { self.onPick = onPick }

        func dateSelection(
            _ selection: UICalendarSelectionSingleDate, canSelectDate dateComponents: DateComponents?
        ) -> Bool { true }

        /// Touching the day that is chosen takes it away, and here it is one more way to choose it.
        func dateSelection(
            _ selection: UICalendarSelectionSingleDate, didSelectDate dateComponents: DateComponents?
        ) {
            if let day = dateComponents.flatMap(TaskDate.init(_:)) {
                onPick(day)
            } else if let day {
                selection.setSelected(day.components, animated: false)
                onPick(day)
            }
        }
    }
}
