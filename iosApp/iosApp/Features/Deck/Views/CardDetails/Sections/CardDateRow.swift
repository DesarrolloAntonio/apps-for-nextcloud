import SwiftUI

/// A card date (due or start), as **one row** that opens a calendar.
///
/// Each date used to be a box with an inline `DatePicker`, which had two serious problems:
///
/// 1. **It wrote on every turn of the wheel.** The binding's `set:` called `onChange` on every picker
///    change, so moving the minute from 00 to 45 fired dozens of PUTs against the server. Now it
///    writes **once**, on tapping "Save".
/// 2. It took a whole box just to say "no date".
///
/// The sheet also brings the shortcuts the web has (today, tomorrow, next week), which is how 90 % of
/// dates get set.
struct CardDateRow: View {
    enum Kind {
        case due
        case start

        var title: String { self == .due ? "Due date" : "Start date" }
        var icon: String { self == .due ? "clock" : "calendar.badge.clock" }
        var sheetTitle: String { self == .due ? "Due Date" : "Start Date" }
    }

    let kind: Kind
    let value: String?
    let isArchived: Bool
    /// `nil` clears the date (`Patch.Set(null)` on the shared side).
    let onChange: (String?) -> Void
    /// With no date set, it is drawn as an "Add …" pill instead of a row with "None". The editor
    /// sheet is the same in both cases.
    var asPill: Bool = false

    @State private var showEditor = false

    private var currentDate: Date? { Self.parse(value) }

    /// Only the due date turns red: a start date in the past just means the task has already
    /// begun.
    private var isOverdue: Bool {
        guard kind == .due, let currentDate else { return false }
        return currentDate < Date()
    }

    var body: some View {
        Button {
            showEditor = true
        } label: {
            if asPill {
                MistAddPill(kind == .due ? "Add due date" : "Add start date")
            } else {
                CardPropertyRow(
                    icon: kind.icon,
                    title: kind.title,
                    iconTint: isOverdue ? .red : .secondary,
                    showsChevron: !isArchived
                ) {
                    if let currentDate {
                        Text(Self.format(currentDate))
                            .foregroundStyle(isOverdue ? Color.red : .primary)
                    } else {
                        CardPropertyPlaceholder("None")
                    }
                }
            }
        }
        .buttonStyle(.plain)
        .disabled(isArchived)
        .sheet(isPresented: $showEditor) {
            CardDateEditorSheet(
                title: kind.sheetTitle,
                initialDate: currentDate,
                canClear: currentDate != nil,
                onSave: { onChange(ISO8601DateFormatter().string(from: $0)) },
                onClear: { onChange(nil) }
            )
        }
    }

    // MARK: - Helpers

    static func parse(_ value: String?) -> Date? {
        guard let value, !value.isEmpty else { return nil }
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let date = formatter.date(from: value) { return date }
        formatter.formatOptions = [.withInternetDateTime]
        return formatter.date(from: value)
    }

    static func format(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }
}

/// The sheet for editing a date: shortcuts, calendar and an explicit save.
private struct CardDateEditorSheet: View {
    let title: String
    let initialDate: Date?
    let canClear: Bool
    let onSave: (Date) -> Void
    let onClear: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var date: Date = Date()

    /// The same shortcuts the web offers, with a reasonable time already set.
    private var shortcuts: [(String, Date)] {
        let calendar = Calendar.current
        let today = calendar.date(bySettingHour: 18, minute: 0, second: 0, of: Date()) ?? Date()
        return [
            ("Today", today),
            ("Tomorrow", calendar.date(byAdding: .day, value: 1, to: today) ?? today),
            ("Next week", calendar.date(byAdding: .day, value: 7, to: today) ?? today)
        ]
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    HStack(spacing: 8) {
                        ForEach(shortcuts, id: \.0) { label, value in
                            Button {
                                date = value
                            } label: {
                                Text(label)
                                    .font(.subheadline)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(Color(.secondarySystemBackground))
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    DatePicker(title, selection: $date, displayedComponents: [.date, .hourAndMinute])
                        .datePickerStyle(.graphical)
                        .labelsHidden()

                    if canClear {
                        Button(role: .destructive) {
                            onClear()
                            dismiss()
                        } label: {
                            Text("Remove date")
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(Color(.secondarySystemBackground))
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                    }
                }
                .padding()
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(date)
                        dismiss()
                    }
                }
            }
            .onAppear { date = initialDate ?? defaultDate }
        }
        .presentationDetents([.medium, .large])
    }

    /// With no previous date it proposes today at 18:00 and not "right now": nobody sets a due date
    /// of 13:07 by hand.
    private var defaultDate: Date {
        Calendar.current.date(bySettingHour: 18, minute: 0, second: 0, of: Date()) ?? Date()
    }
}
