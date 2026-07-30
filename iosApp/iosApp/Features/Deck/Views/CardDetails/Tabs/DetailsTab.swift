import SwiftUI
import ComposeApp

struct DetailsTab: View {
    let card: Card
    /// Sube desde `DescriptionSection` hasta la pantalla, para que el «atrás» pueda avisar.
    @Binding var descriptionHasUnsavedChanges: Bool
    let availableLabels: [ComposeApp.Label]
    let availableUsers: [Owner]
    let onMarkAsDone: () -> Void
    let onArchiveCard: () -> Void
    let onUnarchiveCard: () -> Void
    let onToggleLabel: (ComposeApp.Label) -> Void
    let onAssignUser: (Owner) -> Void
    let onUnassignUser: (String) -> Void
    let onDueDateChange: (String?) -> Void
    let onStartDateChange: (String?) -> Void
    let onColorChange: (String?) -> Void
    let onDescriptionChange: (String) -> Void

    @State private var isLabelSelectorExpanded = false
    @State private var isUserSelectorExpanded = false

    private var isDone: Bool { !(card.done?.isEmpty ?? true) }
    private var isArchived: Bool { card.archived }
    private var selectedLabels: [ComposeApp.Label] { Array(card.labels ?? []) }
    private var assignedUsers: [AssignedUser] { Array(card.assignedUsers ?? []) }

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                labelsSection
                assignedSection
                dueDateSection
                startDateSection
                colorSection
                actionSection

                Divider()
                    .padding(.vertical, 8)

                descriptionSection
                metadataSection
            }
            .padding()
        }
    }

    // MARK: - Labels Section

    private var labelsSection: some View {
        let unselectedLabels = availableLabels.filter { available in
            !selectedLabels.contains { $0.id == available.id }
        }

        return CardSection {
            Button {
                if !isArchived {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        isLabelSelectorExpanded.toggle()
                    }
                }
            } label: {
                HStack {
                    Label("Labels", systemImage: "tag")
                        .font(.subheadline.bold())
                        .foregroundStyle(.primary)

                    Spacer()

                    if !unselectedLabels.isEmpty && !isArchived {
                        Image(systemName: isLabelSelectorExpanded ? "xmark" : "plus")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(Color.nextcloudBlue)
                            .frame(width: 26, height: 26)
                            .background(Color.nextcloudBlue.opacity(0.1))
                            .clipShape(Circle())
                    }
                }
            }
            .disabled(isArchived)

            if !selectedLabels.isEmpty {
                FlowLayout(spacing: 6) {
                    ForEach(selectedLabels, id: \.id) { label in
                        SelectableLabelChip(
                            label: label,
                            showRemoveIcon: !isArchived,
                            onRemove: { onToggleLabel(label) }
                        )
                    }
                }
            }

            if isLabelSelectorExpanded && !unselectedLabels.isEmpty {
                Divider()
                    .padding(.vertical, 4)

                Text("Tap to add:")
                    .font(.caption)
                    .foregroundStyle(.secondary)

                FlowLayout(spacing: 6) {
                    ForEach(unselectedLabels, id: \.id) { label in
                        SelectableLabelChip(
                            label: label,
                            showRemoveIcon: false,
                            onRemove: { onToggleLabel(label) }
                        )
                    }
                }
            }
        }
    }

    // MARK: - Assigned Section

    private var assignedSection: some View {
        let unassignedUsers = availableUsers.filter { user in
            !assignedUsers.contains { $0.participant.uid == user.uid }
        }

        return CardSection {
            Button {
                if !isArchived {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        isUserSelectorExpanded.toggle()
                    }
                }
            } label: {
                HStack {
                    Label("Assigned to", systemImage: "person")
                        .font(.subheadline.bold())
                        .foregroundStyle(.primary)

                    Spacer()

                    if !unassignedUsers.isEmpty && !isArchived {
                        Image(systemName: isUserSelectorExpanded ? "xmark" : "plus")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(Color.nextcloudBlue)
                            .frame(width: 26, height: 26)
                            .background(Color.nextcloudBlue.opacity(0.1))
                            .clipShape(Circle())
                    }
                }
            }
            .disabled(isArchived)

            if !assignedUsers.isEmpty {
                FlowLayout(spacing: 6) {
                    ForEach(assignedUsers, id: \.participant.uid) { assignedUser in
                        SelectableUserChip(
                            user: assignedUser.participant,
                            showRemoveIcon: !isArchived,
                            onRemove: { onUnassignUser(assignedUser.participant.uid) }
                        )
                    }
                }
            }

            if isUserSelectorExpanded && !unassignedUsers.isEmpty {
                Divider()
                    .padding(.vertical, 4)

                Text("Tap to assign:")
                    .font(.caption)
                    .foregroundStyle(.secondary)

                FlowLayout(spacing: 6) {
                    ForEach(unassignedUsers, id: \.uid) { user in
                        SelectableUserChip(
                            user: user,
                            showRemoveIcon: false,
                            onRemove: { onAssignUser(user) }
                        )
                    }
                }
            }
        }
    }

    // MARK: - Due Date Section

    private var dueDateSection: some View {
        DueDateSection(
            dueDate: card.duedate,
            isArchived: isArchived,
            onDueDateChange: onDueDateChange
        )
    }

    // MARK: - Start Date Section (Deck 1.18.0+)

    private var startDateSection: some View {
        StartDateSection(
            startDate: card.startdate,
            isArchived: isArchived,
            onStartDateChange: onStartDateChange
        )
    }

    // MARK: - Color Section (Deck 1.18.0+)

    private var colorSection: some View {
        ColorSection(
            color: card.color,
            isArchived: isArchived,
            onColorChange: onColorChange
        )
    }

    // MARK: - Action Section

    @ViewBuilder
    private var actionSection: some View {
        if isArchived {
            HStack {
                Image(systemName: "archivebox")
                    .foregroundStyle(.secondary)
                Text("This card is archived")
                    .foregroundStyle(.secondary)
                Spacer()
            }
            .padding()
            .background(Color(.secondarySystemBackground).opacity(0.5))
            .clipShape(RoundedRectangle(cornerRadius: 12))

            Button {
                onUnarchiveCard()
            } label: {
                HStack {
                    Image(systemName: "tray.and.arrow.up")
                    Text("Unarchive card")
                }
                .frame(maxWidth: .infinity)
                .padding()
                .background(Color(.secondarySystemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
        } else if isDone {
            HStack {
                Image(systemName: "checkmark.circle.fill")
                    .foregroundStyle(Color.green)

                VStack(alignment: .leading, spacing: 2) {
                    Text("Completed")
                        .font(.subheadline.bold())
                        .foregroundStyle(Color.green)

                    if let doneDate = card.done {
                        Text(formatDateTime(doneDate))
                            .font(.caption)
                            .foregroundStyle(Color.green.opacity(0.7))
                    }
                }

                Spacer()

                Button {
                    onMarkAsDone()
                } label: {
                    Image(systemName: "xmark")
                        .foregroundStyle(Color.green)
                }
            }
            .padding()
            .background(Color.green.opacity(0.1))
            .clipShape(RoundedRectangle(cornerRadius: 12))

            Button {
                onArchiveCard()
            } label: {
                HStack {
                    Image(systemName: "archivebox")
                    Text("Archive card")
                }
                .frame(maxWidth: .infinity)
                .padding()
                .background(Color(.secondarySystemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
        } else {
            Button {
                onMarkAsDone()
            } label: {
                HStack {
                    Image(systemName: "checkmark.circle")
                    Text("Mark as done")
                }
                .frame(maxWidth: .infinity)
                .padding()
                .background(Color(.secondarySystemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
        }
    }

    // MARK: - Description Section

    private var descriptionSection: some View {
        DescriptionSection(
            description: card.description_ ?? "",
            isArchived: isArchived,
            onDescriptionChange: onDescriptionChange,
            hasUnsavedChanges: $descriptionHasUnsavedChanges
        )
    }

    // MARK: - Metadata Section

    private var metadataSection: some View {
        CardSection {
            Label("Info", systemImage: "info.circle")
                .font(.subheadline.bold())

            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text("Created:")
                        .foregroundStyle(.secondary)
                    Text(formatTimestamp(card.createdAt))
                }
                .font(.caption)

                HStack {
                    Text("Modified:")
                        .foregroundStyle(.secondary)
                    Text(formatTimestamp(card.lastModified))
                }
                .font(.caption)

                HStack {
                    Text("Order:")
                        .foregroundStyle(.secondary)
                    Text("\(card.order)")
                }
                .font(.caption)
            }
        }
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
