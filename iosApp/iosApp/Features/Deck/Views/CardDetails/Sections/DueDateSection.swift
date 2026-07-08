import SwiftUI

/// A card's due date. The chip is neutral here; proximity colouring lives on the board card.
struct DueDateSection: View {
    let dueDate: String?
    let isArchived: Bool
    let onDueDateChange: (String?) -> Void

    var body: some View {
        CardDateSection(
            title: "Due date",
            headerSystemImage: "clock",
            addLabel: "+ Add due date",
            sheetTitle: "Due Date",
            emptyText: "No due date set",
            value: dueDate,
            isArchived: isArchived,
            onChange: onDueDateChange
        )
    }
}

/// A card's start date (Deck 1.18.0+).
///
/// Mirrors the Android `StartDateSection`: it is deliberately styled the same as the due date but
/// carries no "overdue" semantics — a start date in the past just means the task has started.
struct StartDateSection: View {
    let startDate: String?
    let isArchived: Bool
    let onStartDateChange: (String?) -> Void

    var body: some View {
        CardDateSection(
            title: "Start date",
            headerSystemImage: "calendar.badge.clock",
            addLabel: "+ Add start date",
            sheetTitle: "Start Date",
            emptyText: "No start date set",
            value: startDate,
            isArchived: isArchived,
            onChange: onStartDateChange
        )
    }
}

/// Shared implementation for a card's date sections (due date / start date).
///
/// `onChange(nil)` clears the date. On the shared side that becomes `Patch.Set(null)`, which the
/// repository distinguishes from "leave it alone" — see CARD-PUT-001.
struct CardDateSection: View {
    let title: String
    let headerSystemImage: String
    let addLabel: String
    let sheetTitle: String
    let emptyText: String
    let value: String?
    let isArchived: Bool
    let onChange: (String?) -> Void

    @State private var showDatePicker = false
    @State private var selectedDate = Date()

    private var currentDate: Date? {
        guard let value = value, !value.isEmpty else { return nil }
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let date = formatter.date(from: value) {
            return date
        }
        formatter.formatOptions = [.withInternetDateTime]
        return formatter.date(from: value)
    }

    var body: some View {
        CardSection {
            HStack {
                Label(title, systemImage: headerSystemImage)
                    .font(.subheadline.bold())

                Spacer()
            }

            if let date = currentDate {
                HStack {
                    Image(systemName: "calendar")
                        .foregroundStyle(.secondary)

                    if !isArchived {
                        DatePicker(
                            "",
                            selection: Binding(
                                get: { date },
                                set: { newDate in
                                    let formatter = ISO8601DateFormatter()
                                    onChange(formatter.string(from: newDate))
                                }
                            ),
                            displayedComponents: [.date, .hourAndMinute]
                        )
                        .labelsHidden()
                    } else {
                        Text(formatDate(date))
                            .font(.subheadline)
                    }

                    Spacer()

                    if !isArchived {
                        Button {
                            onChange(nil)
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .padding(.vertical, 4)
            } else if !isArchived {
                HStack {
                    Button {
                        showDatePicker = true
                        selectedDate = Date()
                    } label: {
                        HStack {
                            Image(systemName: "calendar.badge.plus")
                            Text(addLabel)
                        }
                        .font(.subheadline)
                        .foregroundStyle(Color.nextcloudBlue)
                    }
                }
                .sheet(isPresented: $showDatePicker) {
                    NavigationStack {
                        VStack(spacing: 0) {
                            DatePicker(
                                sheetTitle,
                                selection: $selectedDate,
                                displayedComponents: [.date, .hourAndMinute]
                            )
                            .datePickerStyle(.graphical)
                            .labelsHidden()
                            .padding()

                            Spacer()
                        }
                        .navigationTitle(sheetTitle)
                        .navigationBarTitleDisplayMode(.inline)
                        .toolbar {
                            ToolbarItem(placement: .cancellationAction) {
                                Button("Cancel") {
                                    showDatePicker = false
                                }
                            }
                            ToolbarItem(placement: .confirmationAction) {
                                Button("Save") {
                                    let formatter = ISO8601DateFormatter()
                                    onChange(formatter.string(from: selectedDate))
                                    showDatePicker = false
                                }
                            }
                        }
                    }
                    .presentationDetents([.large])
                }
            } else {
                Text(emptyText)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .italic()
            }
        }
    }

    private func formatDate(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }
}
