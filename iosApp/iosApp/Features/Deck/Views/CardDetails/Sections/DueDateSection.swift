import SwiftUI

struct DueDateSection: View {
    let dueDate: String?
    let isArchived: Bool
    let onDueDateChange: (String?) -> Void

    @State private var showDatePicker = false
    @State private var selectedDate = Date()

    private var currentDate: Date? {
        guard let dueDate = dueDate, !dueDate.isEmpty else { return nil }
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let date = formatter.date(from: dueDate) {
            return date
        }
        formatter.formatOptions = [.withInternetDateTime]
        return formatter.date(from: dueDate)
    }

    var body: some View {
        CardSection {
            HStack {
                Label("Due date", systemImage: "clock")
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
                                    onDueDateChange(formatter.string(from: newDate))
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
                            onDueDateChange(nil)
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
                            Text("+ Add due date")
                        }
                        .font(.subheadline)
                        .foregroundStyle(Color.nextcloudBlue)
                    }
                }
                .sheet(isPresented: $showDatePicker) {
                    NavigationStack {
                        VStack(spacing: 0) {
                            DatePicker(
                                "Due date",
                                selection: $selectedDate,
                                displayedComponents: [.date, .hourAndMinute]
                            )
                            .datePickerStyle(.graphical)
                            .labelsHidden()
                            .padding()

                            Spacer()
                        }
                        .navigationTitle("Due Date")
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
                                    onDueDateChange(formatter.string(from: selectedDate))
                                    showDatePicker = false
                                }
                            }
                        }
                    }
                    .presentationDetents([.large])
                }
            } else {
                Text("No due date set")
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
