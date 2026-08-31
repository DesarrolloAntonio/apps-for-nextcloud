import SwiftUI
import ComposeApp

/// La pestaña «Details» de una tarjeta.
///
/// Rediseño 2026-08-23. Lo que había antes: seis cajas grises del mismo tamaño y del mismo peso
/// visual (etiquetas, personas, vencimiento, inicio, color, hecho), cada una ~110 pt **aunque
/// estuviera vacía**, más una rejilla de once círculos de color siempre desplegada. Resultado: la
/// primera pantalla la ocupaban cinco cosas que no estaban puestas, la descripción quedaba debajo
/// del pliegue… y el título, lo único que casi siempre se quiere cambiar, **no se podía editar**.
///
/// Ahora:
/// 1. **El título es un campo**, arriba del todo.
/// 2. Los atributos son **una lista de filas** (46 pt) con el valor a la derecha: se ve de un
///    vistazo lo que está puesto y lo que no, y cada uno se edita donde toca (menú, hoja, popover).
/// 3. La descripción sube y se lleva el espacio.
/// 4. Archivar se fue al menú ⋯ de la barra: es una acción rara y estaba como botón gigante.
struct DetailsTab: View {
    let card: Card
    /// La columna donde vive la tarjeta. `nil` mientras no se conozca (p. ej. Upcoming cards).
    let stackTitle: String?
    /// Sube desde `DescriptionSection` hasta la pantalla, para que el «atrás» pueda avisar.
    @Binding var descriptionHasUnsavedChanges: Bool
    let availableLabels: [ComposeApp.Label]
    let availableUsers: [Owner]
    let onTitleChange: (String) -> Void
    let onMarkAsDone: () -> Void
    let onToggleLabel: (ComposeApp.Label) -> Void
    let onAssignUser: (Owner) -> Void
    let onUnassignUser: (String) -> Void
    let onDueDateChange: (String?) -> Void
    let onStartDateChange: (String?) -> Void
    let onColorChange: (String?) -> Void
    let onDescriptionChange: (String) -> Void

    private var isDone: Bool { !(card.done?.isEmpty ?? true) }
    private var isArchived: Bool { card.archived }
    private var selectedLabels: [ComposeApp.Label] { Array(card.labels ?? []) }
    private var assignedUsers: [AssignedUser] { Array(card.assignedUsers ?? []) }
    private var cardLink: String? { CardReferenceKt.cardLinkOf(card: card) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                header

                if isArchived {
                    archivedBanner
                }

                propertiesGroup
                descriptionSection
                metadataFooter
            }
            .padding(.horizontal, 16)
            .padding(.top, 16)
            .padding(.bottom, 32)
            // En iPad y en Mac la columna se quedaba estirada de lado a lado: una línea de 900 pt
            // no se lee. Se limita el ancho del contenido y se centra.
            .frame(maxWidth: 720)
            .frame(maxWidth: .infinity)
        }
    }

    // MARK: - Cabecera

    private var header: some View {
        VStack(alignment: .leading, spacing: 8) {
            // El color de la tarjeta, que sólo vivía dentro de su caja, aquí sirve de algo: se ve
            // nada más abrir, igual que el borde de color de la web.
            if let color = card.color, !color.isEmpty {
                Capsule()
                    .fill(Color(hex: color))
                    .frame(width: 44, height: 5)
            }

            CardTitleField(
                title: card.title,
                resolvedTitle: CardReferenceKt.displayTitleOf(card: card),
                // Una tarjeta-enlace lleva la URL como título y el servidor resuelve el nombre al
                // pintarlo: dejar editar ahí escribiría encima de la URL.
                isEditable: !isArchived && cardLink == nil,
                onCommit: onTitleChange
            )

            if let stackTitle, !stackTitle.isEmpty {
                SwiftUI.Label(stackTitle, systemImage: "rectangle.stack")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private var archivedBanner: some View {
        HStack(spacing: 8) {
            Image(systemName: "archivebox.fill")
            Text("Archived — read only. Unarchive it from the ⋯ menu.")
                .font(.caption)
            Spacer()
        }
        .foregroundStyle(.secondary)
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    // MARK: - Atributos

    private var propertiesGroup: some View {
        // Los dos `Group` no son decorativos: un `ViewBuilder` sólo admite diez vistas sueltas y
        // aquí hay once (seis filas y cinco separadores).
        CardPropertyGroup {
            Group {
                doneRow
                CardPropertyDivider()
                labelsRow
                CardPropertyDivider()
                assigneesRow
            }
            Group {
                CardPropertyDivider()
                CardDateRow(
                    kind: .due,
                    value: card.duedate,
                    isArchived: isArchived,
                    onChange: onDueDateChange
                )
                CardPropertyDivider()
                CardDateRow(
                    kind: .start,
                    value: card.startdate,
                    isArchived: isArchived,
                    onChange: onStartDateChange
                )
                CardPropertyDivider()
                CardColorRow(
                    color: card.color,
                    isArchived: isArchived,
                    onColorChange: onColorChange
                )
            }
        }
    }

    /// «Hecho» deja de ser un botón gris a media pantalla y pasa a ser un interruptor, que es lo
    /// que es: un estado que se pone y se quita.
    private var doneRow: some View {
        HStack(spacing: 12) {
            Image(systemName: isDone ? "checkmark.circle.fill" : "circle")
                .font(.system(size: 17))
                .foregroundStyle(isDone ? Color.green : .secondary)
                .frame(width: 22)

            VStack(alignment: .leading, spacing: 1) {
                Text("Done")
                    .font(.subheadline)
                    .foregroundStyle(.primary)

                if isDone, let doneDate = card.done, !doneDate.isEmpty {
                    Text(formatDateTime(doneDate))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }

            Spacer(minLength: 8)

            Toggle("", isOn: Binding(get: { isDone }, set: { _ in onMarkAsDone() }))
                .labelsHidden()
                .disabled(isArchived)
        }
        .cardPropertyRowPadding()
    }

    private var labelsRow: some View {
        Menu {
            ForEach(availableLabels, id: \.id) { label in
                Toggle(isOn: labelBinding(label)) {
                    Text(label.title)
                }
            }
        } label: {
            CardPropertyRow(icon: "tag", title: "Labels", showsChevron: !isArchived) {
                if selectedLabels.isEmpty {
                    CardPropertyPlaceholder(availableLabels.isEmpty ? "No labels on this board" : "None")
                } else {
                    HStack(spacing: 4) {
                        ForEach(selectedLabels.prefix(2), id: \.id) { label in
                            labelChip(label)
                        }
                        if selectedLabels.count > 2 {
                            Text("+\(selectedLabels.count - 2)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                }
            }
        }
        .disabled(isArchived || availableLabels.isEmpty)
    }

    private var assigneesRow: some View {
        Menu {
            ForEach(availableUsers, id: \.uid) { user in
                Toggle(isOn: userBinding(user)) {
                    Text(user.displayname ?? user.uid)
                }
            }
        } label: {
            CardPropertyRow(icon: "person", title: "Assigned to", showsChevron: !isArchived) {
                if assignedUsers.isEmpty {
                    CardPropertyPlaceholder(availableUsers.isEmpty ? "No members" : "None")
                } else {
                    HStack(spacing: -6) {
                        ForEach(assignedUsers.prefix(3), id: \.participant.uid) { assigned in
                            UserAvatarView(user: assigned.participant, size: 24)
                        }
                        if assignedUsers.count > 3 {
                            Text("+\(assignedUsers.count - 3)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .padding(.leading, 10)
                        }
                    }
                }
            }
        }
        .disabled(isArchived || availableUsers.isEmpty)
    }

    private func labelBinding(_ label: ComposeApp.Label) -> Binding<Bool> {
        Binding(
            get: { selectedLabels.contains { $0.id == label.id } },
            set: { _ in onToggleLabel(label) }
        )
    }

    private func userBinding(_ user: Owner) -> Binding<Bool> {
        Binding(
            get: { assignedUsers.contains { $0.participant.uid == user.uid } },
            set: { isOn in
                if isOn {
                    onAssignUser(user)
                } else {
                    onUnassignUser(user.uid)
                }
            }
        )
    }

    private func labelChip(_ label: ComposeApp.Label) -> some View {
        Text(label.title)
            .font(.caption)
            .fontWeight(.medium)
            .lineLimit(1)
            .foregroundStyle(.white)
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(Capsule().fill(Color(hex: label.color)))
    }

    // MARK: - Descripción

    private var descriptionSection: some View {
        DescriptionSection(
            cardId: card.id,
            description: card.description_ ?? "",
            isArchived: isArchived,
            onDescriptionChange: onDescriptionChange,
            hasUnsavedChanges: $descriptionHasUnsavedChanges
        )
    }

    // MARK: - Metadatos

    /// Creado y modificado, en letra pequeña y al final. El «Order: 999» que salía aquí era un
    /// dato interno del servidor: no le dice nada a nadie y ocupaba una línea entera.
    private var metadataFooter: some View {
        Text("Created \(formatTimestamp(card.createdAt)) · Modified \(formatTimestamp(card.lastModified))")
            .font(.caption2)
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, alignment: .center)
    }

    // MARK: - Helpers

    private func formatDateTime(_ dateString: String) -> String {
        let formatter = ISO8601DateFormatter()
        if let date = formatter.date(from: dateString) {
            let displayFormatter = DateFormatter()
            displayFormatter.dateStyle = .medium
            displayFormatter.timeStyle = .short
            return displayFormatter.string(from: date)
        }
        return dateString
    }

    private func formatTimestamp(_ timestamp: Int64) -> String {
        let date = Date(timeIntervalSince1970: Double(timestamp))
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }
}
