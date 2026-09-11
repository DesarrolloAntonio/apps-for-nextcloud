import SwiftUI

/// La fecha de una tarjeta (vencimiento o inicio), como **una fila** que abre un calendario.
///
/// Antes cada fecha era una caja con un `DatePicker` en línea. Tenía dos problemas serios:
///
/// 1. **Escribía en cada giro de la rueda.** El `set:` del binding llamaba a `onChange` en cada
///    cambio del selector, así que mover el minuto de 00 a 45 disparaba decenas de PUT contra el
///    servidor. Ahora se escribe **una vez**, al pulsar «Save».
/// 2. Ocupaba una caja entera para decir «no hay fecha».
///
/// La hoja trae además los atajos que tiene la web (hoy, mañana, la semana que viene), que es como
/// se pone el 90 % de las fechas.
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
    /// `nil` borra la fecha (`Patch.Set(null)` en el lado compartido, CARD-PUT-001).
    let onChange: (String?) -> Void
    /// Sin fecha puesta, se pinta como píldora «Add …» en vez de como fila con «None». La hoja
    /// del editor es la misma en los dos casos.
    var asPill: Bool = false

    @State private var showEditor = false

    private var currentDate: Date? { Self.parse(value) }

    /// Sólo la fecha de vencimiento se pone en rojo: una fecha de inicio pasada sólo quiere decir
    /// que la tarea ya empezó.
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

/// La hoja de edición de una fecha: atajos, calendario y un guardado explícito.
private struct CardDateEditorSheet: View {
    let title: String
    let initialDate: Date?
    let canClear: Bool
    let onSave: (Date) -> Void
    let onClear: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var date: Date = Date()

    /// Los mismos atajos que ofrece la web, con la hora ya puesta a una razonable.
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

    /// Sin fecha previa se propone hoy a las 18:00 y no «ahora mismo»: una fecha de vencimiento a
    /// las 13:07 no se la pone nadie a mano.
    private var defaultDate: Date {
        Calendar.current.date(bySettingHour: 18, minute: 0, second: 0, of: Date()) ?? Date()
    }
}
