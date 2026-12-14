import SwiftUI
import ComposeApp

/// The "Details" tab of a card.
///
/// Before the redesign this was six grey boxes of the same size and visual weight (labels, people,
/// due date, start date, color, done), each about 110 pt tall **even when empty**, plus a grid of
/// eleven color circles always expanded. The first screen was taken up by five things that were not
/// set, the description sat below the fold, and the title, the one thing you usually want to change,
/// **could not be edited**.
///
/// Now:
/// 1. **The title is a field**, at the very top.
/// 2. The attributes are **a list of rows** (46 pt) with the value on the right: what is set and
///    what is not is visible at a glance, and each one is edited where it belongs (menu, sheet,
///    popover).
/// 3. The description moves up and takes the space.
/// 4. Archive moved to the bar's ⋯ menu: it is a rare action and used to be a giant button.
struct DetailsTab: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let card: Card
    /// The column the card lives in. `nil` while unknown (e.g. Upcoming cards).
    let stackTitle: String?
    /// Bubbles up from `DescriptionSection` to the screen, so that "back" can warn.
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
            // On iPad and Mac the column stretched edge to edge: a 900 pt line is not readable. The
            // content width is limited and centred.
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

    /// The design's header (`06 — Deck · Card`): a card tinted with the card's color, with the
    /// column in small caps above the title. It replaces the 44 pt color strip, which was the only
    /// thing telling what color the card was.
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
                // A link card carries the URL as its title and the server resolves the name when
                // rendering it: allowing edits there would write over the URL.
                isEditable: !isArchived && cardLink == nil,
                onCommit: onTitleChange
            )

            // The labels go in the header as in the design: they say what the card "is about", and in
            // a list row they were reduced to two chips and a "+3".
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

    /// The design's "Mark as done": a large pill at the top, not a switch buried in the attribute
    /// list. It is the most common action on a card.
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

    /// The attributes that HAVE a value, in the design's order.
    private var setAttributes: [Attribute] {
        var list: [Attribute] = []
        if !assignedUsers.isEmpty { list.append(.assignees) }
        if hasDue { list.append(.due) }
        if hasStart { list.append(.start) }
        if hasColor { list.append(.color) }
        return list
    }

    /// What is set, as rows; what is empty, as "Add …" pills underneath.
    ///
    /// Same rule as Android (`DetailsTabContent.kt`, "ADD TO CARD") and the iOS design: a freshly
    /// created card had four rows in a row saying "None" (four icons, four titles and no data).
    /// Labels get no row: they show in the header, and only their pill remains here.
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

    // MARK: - Description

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

    // MARK: - Metadata

    /// Created and modified, in small print at the end. The "Order: 999" that used to show here was
    /// an internal server value: it tells nobody anything and took a whole line.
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
