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
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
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

    @StateObject private var descriptionDraft = DescriptionDraft()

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
                } else {
                    markAsDoneButton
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
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if descriptionDraft.isEditing && !isArchived {
                DescriptionEditBar(
                    draft: descriptionDraft,
                    description: card.description_ ?? "",
                    onDescriptionChange: onDescriptionChange
                )
            }
        }
    }

    // MARK: - Cabecera

    /// La cabecera del lienzo (`06 — Deck · Card`): tarjeta teñida del color de la card, con la
    /// columna en versalitas encima del título. Sustituye a la rayita de color de 44 pt, que era
    /// lo único que decía de qué color era la tarjeta.
    private var header: some View {
        let mist = MistScheme.current(colorScheme)
        let tint = card.color.flatMap { $0.isEmpty ? nil : Color(hex: $0) }
        let shape = RoundedRectangle(cornerRadius: MistScheme.cardRadius, style: .continuous)
        return VStack(alignment: .leading, spacing: 10) {
            if let stackTitle, !stackTitle.isEmpty {
                Text(stackTitle.uppercased())
                    .font(.system(size: 11, weight: .semibold))
                    .tracking(0.6)
                    .foregroundStyle(mist.secondary)
            }

            CardTitleField(
                title: card.title,
                resolvedTitle: CardReferenceKt.displayTitleOf(card: card),
                // Una tarjeta-enlace lleva la URL como título y el servidor resuelve el nombre al
                // pintarlo: dejar editar ahí escribiría encima de la URL.
                isEditable: !isArchived && cardLink == nil,
                onCommit: onTitleChange
            )

            // Las etiquetas, en la cabecera como en el lienzo: son lo que dice «de qué va» la
            // tarjeta, y en una fila de la lista quedaban reducidas a dos chips y un «+3».
            if !selectedLabels.isEmpty {
                CardFlowLayout(spacing: 6) {
                    ForEach(selectedLabels, id: \.id) { label in
                        labelChip(label)
                    }
                }
                .padding(.top, 4)
            }
        }
        .padding(.horizontal, 20)
        .padding(.top, 20)
        .padding(.bottom, 18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background {
            if let tint {
                shape.fill(tint.opacity(mist.isDark ? 0.26 : 0.16))
            } else {
                shape.fill(.ultraThinMaterial).overlay { shape.fill(mist.cardTint) }
            }
        }
        .overlay {
            shape.strokeBorder(tint?.opacity(0.40) ?? mist.cardRim, lineWidth: 0.5)
        }
    }

    /// «Mark as done» del lienzo: una píldora grande arriba, no un interruptor enterrado en la
    /// lista de atributos. Es la acción más habitual sobre una card.
    private var markAsDoneButton: some View {
        let mist = MistScheme.current(colorScheme)
        return Button(action: onMarkAsDone) {
            HStack(spacing: 9) {
                Image(systemName: isDone ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 19))
                Text(isDone ? "Completed" : "Mark as done")
                    .font(.system(size: 17, weight: .semibold))
                if isDone, let doneDate = card.done, !doneDate.isEmpty {
                    Text("· \(formatDateTime(doneDate))")
                        .font(.system(size: 13))
                        .opacity(0.8)
                }
            }
            .foregroundStyle(isDone ? mist.ok : accent.mistOnColor)
            .frame(maxWidth: .infinity)
            .frame(height: 48)
            .background(Capsule().fill(isDone ? mist.okBg : accent))
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("card_mark_done")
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

    private enum Attribute: Hashable { case assignees, due, start, color }

    private var hasDue: Bool { !(card.duedate ?? "").isEmpty }
    private var hasStart: Bool { !(card.startdate ?? "").isEmpty }
    private var hasColor: Bool { !(card.color ?? "").isEmpty }

    /// Los atributos que TIENEN valor, en el orden del lienzo.
    private var setAttributes: [Attribute] {
        var list: [Attribute] = []
        if !assignedUsers.isEmpty { list.append(.assignees) }
        if hasDue { list.append(.due) }
        if hasStart { list.append(.start) }
        if hasColor { list.append(.color) }
        return list
    }

    /// Lo puesto, como filas; lo vacío, como píldoras «Add …» debajo.
    ///
    /// Misma regla que Android (`DetailsTabContent.kt`, «ADD TO CARD», aprobada con el rediseño de
    /// Claude Design) y que el lienzo de iOS: una tarjeta recién creada tenía cuatro filas seguidas
    /// diciendo «None» —cuatro iconos, cuatro títulos y ni un dato—. Las etiquetas no llevan fila:
    /// se ven en la cabecera, y aquí sólo queda su píldora.
    private var propertiesGroup: some View {
        VStack(alignment: .leading, spacing: 14) {
            if !setAttributes.isEmpty {
                CardPropertyGroup {
                    ForEach(Array(setAttributes.enumerated()), id: \.element) { index, attribute in
                        if index > 0 { CardPropertyDivider() }
                        attributeRow(attribute)
                    }
                }
            }

            if !isArchived {
                CardFlowLayout(spacing: 8) {
                    labelsPill
                    if assignedUsers.isEmpty { assigneesPill }
                    if !hasDue {
                        CardDateRow(kind: .due, value: card.duedate, isArchived: isArchived,
                                    onChange: onDueDateChange, asPill: true)
                    }
                    if !hasStart {
                        CardDateRow(kind: .start, value: card.startdate, isArchived: isArchived,
                                    onChange: onStartDateChange, asPill: true)
                    }
                    if !hasColor {
                        CardColorRow(color: card.color, isArchived: isArchived,
                                     onColorChange: onColorChange, asPill: true)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func attributeRow(_ attribute: Attribute) -> some View {
        switch attribute {
        case .assignees:
            assigneesRow
        case .due:
            CardDateRow(kind: .due, value: card.duedate, isArchived: isArchived,
                        onChange: onDueDateChange)
        case .start:
            CardDateRow(kind: .start, value: card.startdate, isArchived: isArchived,
                        onChange: onStartDateChange)
        case .color:
            CardColorRow(color: card.color, isArchived: isArchived, onColorChange: onColorChange)
        }
    }

    private var labelsPill: some View {
        Menu {
            ForEach(availableLabels, id: \.id) { label in
                Toggle(isOn: labelBinding(label)) { Text(label.title) }
            }
        } label: {
            MistAddPill("Add labels")
        }
        .disabled(availableLabels.isEmpty)
        .accessibilityIdentifier("card_add_labels")
    }

    private var assigneesPill: some View {
        Menu {
            ForEach(availableUsers, id: \.uid) { user in
                Toggle(isOn: userBinding(user)) { Text(user.displayname ?? user.uid) }
            }
        } label: {
            MistAddPill("Add assignee")
        }
        .disabled(availableUsers.isEmpty)
        .accessibilityIdentifier("card_add_assignee")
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
            hasUnsavedChanges: $descriptionHasUnsavedChanges,
            draft: descriptionDraft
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
