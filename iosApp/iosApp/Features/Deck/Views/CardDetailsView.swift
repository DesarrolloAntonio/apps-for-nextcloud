import SwiftUI
import ComposeApp

/// Card details view with tabs for Details, Attachments, Comments, Activity
struct CardDetailsView: View {
    let initialCard: Card
    let boardId: Int32
    let availableLabels: [ComposeApp.Label]
    let availableUsers: [Owner]
    let onCardUpdated: ((Card) -> Void)?

    @Environment(\.dismiss) private var dismiss
    @StateObject private var viewModel: CardDetailsViewModelWrapper
    @State private var selectedTab: CardDetailTab = .details

    init(
        card: Card,
        boardId: Int32,
        availableLabels: [ComposeApp.Label] = [],
        availableUsers: [Owner] = [],
        onCardUpdated: ((Card) -> Void)? = nil
    ) {
        self.initialCard = card
        self.boardId = boardId
        self.availableLabels = availableLabels
        self.availableUsers = availableUsers
        self.onCardUpdated = onCardUpdated
        _viewModel = StateObject(wrappedValue: CardDetailsViewModelWrapper(card: card, boardId: boardId))
    }

    var body: some View {
        VStack(spacing: 0) {
            // Tab bar
            tabBar

            // Tab content
            TabView(selection: $selectedTab) {
                DetailsTab(
                    card: viewModel.card,
                    availableLabels: availableLabels,
                    availableUsers: availableUsers,
                    onMarkAsDone: { viewModel.toggleDone() },
                    onArchiveCard: { viewModel.archiveCard() },
                    onUnarchiveCard: { viewModel.unarchiveCard() },
                    onToggleLabel: { label in viewModel.toggleLabel(label) },
                    onAssignUser: { user in viewModel.assignUser(user) },
                    onUnassignUser: { userId in viewModel.unassignUser(userId) },
                    onDueDateChange: { date in viewModel.updateDueDate(date) },
                    onDescriptionChange: { desc in viewModel.updateDescription(desc) }
                )
                .tag(CardDetailTab.details)

                attachmentsTab
                    .tag(CardDetailTab.attachments)

                commentsTab
                    .tag(CardDetailTab.comments)

                activityTab
                    .tag(CardDetailTab.activity)
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
        }
        .navigationTitle(viewModel.card.title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                Button("Done") {
                    onCardUpdated?(viewModel.card)
                    dismiss()
                }
            }
        }
        .errorAlert(error: $viewModel.error)
    }

    // MARK: - Tab Bar

    private var tabBar: some View {
        HStack(spacing: 0) {
            ForEach(CardDetailTab.allCases, id: \.self) { tab in
                Button {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        selectedTab = tab
                    }
                } label: {
                    VStack(spacing: 6) {
                        Image(systemName: tab.icon)
                            .font(.system(size: 18))

                        Text(tab.title)
                            .font(.caption2)
                    }
                    .foregroundStyle(selectedTab == tab ? Color.nextcloudBlue : .secondary)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(
                        selectedTab == tab ?
                        Color.nextcloudBlue.opacity(0.1) :
                            Color.clear
                    )
                }
            }
        }
        .background(Color(.systemBackground))
        .overlay(alignment: .bottom) {
            Divider()
        }
    }

    // MARK: - Attachments Tab

    private var attachmentsTab: some View {
        Group {
            if viewModel.isLoadingAttachments {
                ProgressView("Loading attachments...")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if viewModel.attachments.isEmpty {
                ContentUnavailableView(
                    "No Attachments",
                    systemImage: "paperclip",
                    description: Text("This card has no attachments")
                )
            } else {
                List {
                    ForEach(viewModel.attachments, id: \.id) { attachment in
                        AttachmentRow(attachment: attachment)
                    }
                }
            }
        }
        .onAppear {
            viewModel.loadAttachments()
        }
    }

    // MARK: - Comments Tab

    private var commentsTab: some View {
        VStack {
            if viewModel.isLoadingComments {
                ProgressView("Loading comments...")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if viewModel.comments.isEmpty {
                ContentUnavailableView(
                    "No Comments",
                    systemImage: "bubble.left",
                    description: Text("Be the first to comment")
                )
            } else {
                List {
                    ForEach(viewModel.comments, id: \.id) { comment in
                        CommentRow(comment: comment)
                    }
                }
            }

            // Add comment input
            commentInput
        }
        .onAppear {
            viewModel.loadComments()
        }
    }

    private var commentInput: some View {
        HStack(spacing: 12) {
            TextField("Add a comment...", text: $viewModel.newCommentText)
                .textFieldStyle(.roundedBorder)

            Button {
                viewModel.addComment()
            } label: {
                Image(systemName: "paperplane.fill")
                    .foregroundStyle(Color.nextcloudBlue)
            }
            .disabled(viewModel.newCommentText.trimmingCharacters(in: .whitespaces).isEmpty)
        }
        .padding()
        .background(Color(.systemBackground))
    }

    // MARK: - Activity Tab

    @ViewBuilder
    private var activityTab: some View {
        if viewModel.isLoadingActivity {
            SwiftUI.ProgressView("Loading activity...")
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if viewModel.activities.isEmpty {
            ContentUnavailableView(
                "No Activity",
                systemImage: "clock",
                description: Text("No activity recorded for this card")
            )
        } else {
            ScrollView {
                LazyVStack(spacing: 8) {
                    ForEach(viewModel.activities, id: \.activityId) { (activity: ComposeApp.Activity) in
                        ActivityRow(activity: activity)
                    }
                }
                .padding()
            }
            .onAppear {
                viewModel.loadActivity()
            }
        }
    }
}

// MARK: - Details Tab

struct DetailsTab: View {
    let card: Card
    let availableLabels: [ComposeApp.Label]
    let availableUsers: [Owner]
    let onMarkAsDone: () -> Void
    let onArchiveCard: () -> Void
    let onUnarchiveCard: () -> Void
    let onToggleLabel: (ComposeApp.Label) -> Void
    let onAssignUser: (Owner) -> Void
    let onUnassignUser: (String) -> Void
    let onDueDateChange: (String?) -> Void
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
                // Labels section
                labelsSection

                // Assigned to section
                assignedSection

                // Due date section
                dueDateSection

                // Mark as done / Archive section
                actionSection

                Divider()
                    .padding(.vertical, 8)

                // Description section
                descriptionSection

                // Metadata section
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
            // Header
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
                            .font(.caption)
                            .foregroundStyle(Color.nextcloudBlue)
                    }
                }
            }
            .disabled(isArchived)

            // Selected labels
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

            // Unselected labels (expandable)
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
            // Header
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
                            .font(.caption)
                            .foregroundStyle(Color.nextcloudBlue)
                    }
                }
            }
            .disabled(isArchived)

            // Assigned users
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

            // Unassigned users (expandable)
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

    // MARK: - Action Section (Mark as Done / Archive)

    @ViewBuilder
    private var actionSection: some View {
        if isArchived {
            // Archived notice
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

            // Unarchive button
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
            // Completed notice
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

            // Archive button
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
            // Mark as done button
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
            onDescriptionChange: onDescriptionChange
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

    private func formatDate(_ dateString: String) -> String {
        if dateString.count >= 10 {
            return String(dateString.prefix(10))
        }
        return dateString
    }

    private func formatDateTime(_ dateString: String) -> String {
        // Parse ISO date and format nicely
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

// MARK: - Due Date Section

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
        // Try without fractional seconds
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
                            // Combined Date & Time picker - graphical calendar with time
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

// MARK: - Description Section

struct DescriptionSection: View {
    let description: String
    let isArchived: Bool
    let onDescriptionChange: (String) -> Void

    @State private var isEditing = false
    @State private var editingDescription: String = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            // Header
            HStack {
                Label("Description", systemImage: "doc.text")
                    .font(.subheadline.bold())

                Spacer()

                if !isArchived {
                    HStack(spacing: 4) {
                        if isEditing {
                            // Cancel button
                            Button {
                                editingDescription = description
                                isEditing = false
                            } label: {
                                Image(systemName: "xmark")
                                    .font(.caption)
                                    .foregroundStyle(.red)
                                    .padding(8)
                            }
                        }

                        // Edit/Save button
                        Button {
                            if isEditing {
                                if editingDescription != description {
                                    onDescriptionChange(editingDescription)
                                }
                                isEditing = false
                            } else {
                                editingDescription = description
                                isEditing = true
                            }
                        } label: {
                            Image(systemName: isEditing ? "checkmark" : "pencil")
                                .font(.caption)
                                .foregroundStyle(Color.nextcloudBlue)
                                .padding(8)
                        }
                    }
                }
            }

            // Content
            CardSection {
                if isEditing && !isArchived {
                    VStack(spacing: 8) {
                        // Markdown toolbar
                        MarkdownToolbar(text: $editingDescription)

                        TextEditor(text: $editingDescription)
                            .frame(minHeight: 150)
                            .font(.body)
                    }
                } else if !description.isEmpty {
                    Text(description)
                        .font(.body)
                        .frame(maxWidth: .infinity, alignment: .leading)
                } else {
                    Text(isArchived ? "No description" : "Tap edit to add a description...")
                        .font(.body)
                        .foregroundStyle(.secondary)
                        .italic()
                }
            }
        }
    }
}

// MARK: - Markdown Toolbar

struct MarkdownToolbar: View {
    @Binding var text: String

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 4) {
                MarkdownButton(icon: "bold", tooltip: "Bold") {
                    insertMarkdown(prefix: "**", suffix: "**", placeholder: "bold text")
                }

                MarkdownButton(icon: "italic", tooltip: "Italic") {
                    insertMarkdown(prefix: "_", suffix: "_", placeholder: "italic text")
                }

                MarkdownButton(icon: "strikethrough", tooltip: "Strikethrough") {
                    insertMarkdown(prefix: "~~", suffix: "~~", placeholder: "strikethrough")
                }

                Divider()
                    .frame(height: 20)

                MarkdownButton(icon: "number", tooltip: "Heading") {
                    insertMarkdown(prefix: "# ", suffix: "", placeholder: "Heading")
                }

                MarkdownButton(icon: "list.bullet", tooltip: "List") {
                    insertMarkdown(prefix: "- ", suffix: "", placeholder: "List item")
                }

                MarkdownButton(icon: "list.number", tooltip: "Numbered List") {
                    insertMarkdown(prefix: "1. ", suffix: "", placeholder: "List item")
                }

                MarkdownButton(icon: "checklist", tooltip: "Checkbox") {
                    insertMarkdown(prefix: "- [ ] ", suffix: "", placeholder: "Task")
                }

                Divider()
                    .frame(height: 20)

                MarkdownButton(icon: "link", tooltip: "Link") {
                    insertMarkdown(prefix: "[", suffix: "](url)", placeholder: "link text")
                }

                MarkdownButton(icon: "text.quote", tooltip: "Quote") {
                    insertMarkdown(prefix: "> ", suffix: "", placeholder: "quote")
                }

                MarkdownButton(icon: "chevron.left.forwardslash.chevron.right", tooltip: "Code") {
                    insertMarkdown(prefix: "`", suffix: "`", placeholder: "code")
                }
            }
            .padding(.horizontal, 4)
        }
        .padding(.vertical, 4)
        .background(Color(.tertiarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }

    private func insertMarkdown(prefix: String, suffix: String, placeholder: String) {
        text += prefix + placeholder + suffix
    }
}

struct MarkdownButton: View {
    let icon: String
    let tooltip: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 14))
                .foregroundStyle(Color.nextcloudBlue)
                .frame(width: 32, height: 32)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 6))
        }
        .help(tooltip)
    }
}

// MARK: - Card Section Container

struct CardSection<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            content
        }
        .padding()
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

// MARK: - Selectable Label Chip

struct SelectableLabelChip: View {
    let label: ComposeApp.Label
    let showRemoveIcon: Bool
    let onRemove: () -> Void

    var body: some View {
        Button {
            onRemove()
        } label: {
            HStack(spacing: 4) {
                Text(label.title)
                    .font(.caption)
                    .fontWeight(.medium)

                if showRemoveIcon {
                    Image(systemName: "xmark")
                        .font(.system(size: 10, weight: .bold))
                }
            }
            .foregroundStyle(contrastColor(for: label.color))
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(Capsule().fill(Color(hex: label.color)))
        }
    }

    private func contrastColor(for hex: String) -> Color {
        let color = Color(hex: hex)
        // Simple luminance check
        return .white
    }
}

// MARK: - Selectable User Chip

struct SelectableUserChip: View {
    let user: Owner
    let showRemoveIcon: Bool
    let onRemove: () -> Void

    private var userColor: Color {
        generateUserColor(user.uid)
    }

    var body: some View {
        Button {
            onRemove()
        } label: {
            HStack(spacing: 6) {
                // Avatar
                Text(String((user.displayname ?? user.uid).prefix(1)).uppercased())
                    .font(.caption.bold())
                    .foregroundStyle(.white)
                    .frame(width: 24, height: 24)
                    .background(Circle().fill(userColor))

                Text(user.displayname ?? user.uid)
                    .font(.caption)
                    .foregroundStyle(.primary)

                if showRemoveIcon {
                    Image(systemName: "xmark")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundStyle(.secondary)
                }
            }
            .padding(.trailing, 10)
            .padding(.leading, 4)
            .padding(.vertical, 4)
            .background(Capsule().fill(userColor.opacity(0.15)))
            .overlay(Capsule().stroke(userColor.opacity(0.3), lineWidth: 1))
        }
    }

    private func generateUserColor(_ username: String) -> Color {
        let colors: [Color] = [
            Color(red: 0.91, green: 0.12, blue: 0.39), // Pink
            Color(red: 0.61, green: 0.15, blue: 0.69), // Purple
            Color(red: 0.40, green: 0.23, blue: 0.72), // Deep Purple
            Color(red: 0.25, green: 0.32, blue: 0.71), // Indigo
            Color(red: 0.13, green: 0.59, blue: 0.95), // Blue
            Color(red: 0.00, green: 0.74, blue: 0.83), // Cyan
            Color(red: 0.00, green: 0.59, blue: 0.53), // Teal
            Color(red: 0.30, green: 0.69, blue: 0.31), // Green
            Color(red: 0.55, green: 0.76, blue: 0.29), // Light Green
            Color(red: 1.00, green: 0.60, blue: 0.00), // Orange
            Color(red: 1.00, green: 0.34, blue: 0.13), // Deep Orange
            Color(red: 0.47, green: 0.33, blue: 0.28), // Brown
            Color(red: 0.38, green: 0.49, blue: 0.55)  // Blue Grey
        ]

        let hash = abs(username.hashValue)
        let index = hash % colors.count
        return colors[index]
    }
}

// MARK: - Card Detail Tab

enum CardDetailTab: String, CaseIterable {
    case details
    case attachments
    case comments
    case activity

    var title: String {
        switch self {
        case .details: return "Details"
        case .attachments: return "Files"
        case .comments: return "Comments"
        case .activity: return "Activity"
        }
    }

    var icon: String {
        switch self {
        case .details: return "doc.text"
        case .attachments: return "paperclip"
        case .comments: return "bubble.left"
        case .activity: return "clock"
        }
    }
}

// MARK: - Supporting Views

struct AttachmentRow: View {
    let attachment: Attachment

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: iconForMimeType(attachment.extendedData?.mimetype ?? ""))
                .font(.title2)
                .foregroundStyle(Color.nextcloudBlue)
                .frame(width: 40, height: 40)
                .background(Color.nextcloudBlue.opacity(0.1))
                .clipShape(RoundedRectangle(cornerRadius: 8))

            VStack(alignment: .leading, spacing: 2) {
                Text(attachment.extendedData?.info?.basename ?? attachment.data)
                    .font(.subheadline)
                    .lineLimit(1)

                if let filesize = attachment.extendedData?.filesize {
                    Text(formatFileSize(filesize))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            Spacer()
        }
        .padding(.vertical, 4)
    }

    private func iconForMimeType(_ mimeType: String) -> String {
        if mimeType.contains("image") { return "photo" }
        if mimeType.contains("pdf") { return "doc.text" }
        if mimeType.contains("video") { return "play.rectangle" }
        if mimeType.contains("audio") { return "music.note" }
        return "doc"
    }

    private func formatFileSize(_ size: Int64) -> String {
        let formatter = ByteCountFormatter()
        formatter.countStyle = .file
        return formatter.string(fromByteCount: size)
    }
}

struct CommentRow: View {
    let comment: Comment

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(comment.actorDisplayName)
                    .font(.subheadline.bold())

                Spacer()

                Text(formatDate(comment.creationDateTime))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            Text(comment.message)
                .font(.body)
        }
        .padding(.vertical, 4)
    }

    private func formatDate(_ dateString: String) -> String {
        if dateString.count >= 10 {
            return String(dateString.prefix(10))
        }
        return dateString
    }
}

struct ActivityRow: View {
    let activity: ComposeApp.Activity

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: iconForType(activity.type))
                .font(.subheadline)
                .foregroundStyle(Color.nextcloudBlue)
                .frame(width: 24, height: 24)

            VStack(alignment: .leading, spacing: 4) {
                Text(activity.subject)
                    .font(.subheadline)

                Text(formatDate(activity.datetime))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 4)
    }

    private func iconForType(_ type: String) -> String {
        switch type {
        case "card_created": return "plus.circle"
        case "card_updated": return "pencil.circle"
        case "card_deleted": return "trash.circle"
        case "comment_created": return "bubble.left"
        default: return "clock"
        }
    }

    private func formatDate(_ dateString: String) -> String {
        if dateString.count >= 10 {
            return String(dateString.prefix(10))
        }
        return dateString
    }
}

// MARK: - Flow Layout

struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let result = FlowResult(in: proposal.width ?? 0, subviews: subviews, spacing: spacing)
        return result.size
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let result = FlowResult(in: bounds.width, subviews: subviews, spacing: spacing)
        for (index, subview) in subviews.enumerated() {
            subview.place(at: CGPoint(x: bounds.minX + result.positions[index].x,
                                      y: bounds.minY + result.positions[index].y),
                         proposal: .unspecified)
        }
    }

    struct FlowResult {
        var size: CGSize = .zero
        var positions: [CGPoint] = []

        init(in maxWidth: CGFloat, subviews: Subviews, spacing: CGFloat) {
            var x: CGFloat = 0
            var y: CGFloat = 0
            var rowHeight: CGFloat = 0

            for subview in subviews {
                let size = subview.sizeThatFits(.unspecified)
                if x + size.width > maxWidth && x > 0 {
                    x = 0
                    y += rowHeight + spacing
                    rowHeight = 0
                }
                positions.append(CGPoint(x: x, y: y))
                rowHeight = max(rowHeight, size.height)
                x += size.width + spacing
                self.size.width = max(self.size.width, x)
            }
            self.size.height = y + rowHeight
        }
    }
}

// MARK: - ViewModel Wrapper

@MainActor
class CardDetailsViewModelWrapper: ObservableObject {
    @Published var card: Card
    @Published var error: String?
    @Published var newCommentText: String = ""

    @Published private(set) var attachments: [Attachment] = []
    @Published private(set) var comments: [Comment] = []
    @Published private(set) var activities: [ComposeApp.Activity] = []
    @Published private(set) var isLoadingAttachments = false
    @Published private(set) var isLoadingComments = false
    @Published private(set) var isLoadingActivity = false

    private let boardId: Int32
    private let viewModel: BoardContentViewModel

    init(card: Card, boardId: Int32) {
        self.card = card
        self.boardId = boardId
        self.viewModel = KoinHelper.shared.getBoardContentViewModel()
    }

    func toggleDone() {
        Task {
            let currentlyDone = !(card.done?.isEmpty ?? true)
            viewModel.toggleCardDone(cardId: card.id, stackId: card.stackId, currentlyDone: currentlyDone)
            // Update local state optimistically
            let formatter = ISO8601DateFormatter()
            let newDoneValue = currentlyDone ? nil : formatter.string(from: Date())
            let newCard = card.doCopy(
                id: card.id,
                title: card.title,
                description: card.description_,
                stackId: card.stackId,
                type: card.type,
                lastModified: card.lastModified,
                createdAt: card.createdAt,
                labels: card.labels,
                assignedUsers: card.assignedUsers,
                attachments: card.attachments,
                attachmentCount: card.attachmentCount,
                owner: card.owner,
                order: card.order,
                archived: card.archived,
                done: newDoneValue,
                duedate: card.duedate,
                deletedAt: card.deletedAt,
                commentsUnread: card.commentsUnread,
                commentsCount: card.commentsCount,
                overdue: card.overdue,
                etag: card.etag
            )
            self.card = newCard
        }
    }

    func archiveCard() {
        Task {
            viewModel.archiveCard(cardId: card.id, stackId: card.stackId)
            let newCard = card.doCopy(
                id: card.id,
                title: card.title,
                description: card.description_,
                stackId: card.stackId,
                type: card.type,
                lastModified: card.lastModified,
                createdAt: card.createdAt,
                labels: card.labels,
                assignedUsers: card.assignedUsers,
                attachments: card.attachments,
                attachmentCount: card.attachmentCount,
                owner: card.owner,
                order: card.order,
                archived: true,
                done: card.done,
                duedate: card.duedate,
                deletedAt: card.deletedAt,
                commentsUnread: card.commentsUnread,
                commentsCount: card.commentsCount,
                overdue: card.overdue,
                etag: card.etag
            )
            self.card = newCard
        }
    }

    func unarchiveCard() {
        Task {
            viewModel.unarchiveCard(cardId: card.id, stackId: card.stackId)
            let newCard = card.doCopy(
                id: card.id,
                title: card.title,
                description: card.description_,
                stackId: card.stackId,
                type: card.type,
                lastModified: card.lastModified,
                createdAt: card.createdAt,
                labels: card.labels,
                assignedUsers: card.assignedUsers,
                attachments: card.attachments,
                attachmentCount: card.attachmentCount,
                owner: card.owner,
                order: card.order,
                archived: false,
                done: card.done,
                duedate: card.duedate,
                deletedAt: card.deletedAt,
                commentsUnread: card.commentsUnread,
                commentsCount: card.commentsCount,
                overdue: card.overdue,
                etag: card.etag
            )
            self.card = newCard
        }
    }

    func toggleLabel(_ label: ComposeApp.Label) {
        Task {
            let currentLabels = Array(card.labels ?? [])
            if currentLabels.contains(where: { $0.id == label.id }) {
                // Remove label
                viewModel.removeLabelFromCard(stackId: card.stackId, cardId: card.id, labelId: label.id)
                let newLabels = currentLabels.filter { $0.id != label.id }
                updateCardLabels(newLabels)
            } else {
                // Add label
                viewModel.assignLabelToCard(stackId: card.stackId, cardId: card.id, labelId: label.id)
                var newLabels = currentLabels
                newLabels.append(label)
                updateCardLabels(newLabels)
            }
        }
    }

    private func updateCardLabels(_ labels: [ComposeApp.Label]) {
        let newCard = card.doCopy(
            id: card.id,
            title: card.title,
            description: card.description_,
            stackId: card.stackId,
            type: card.type,
            lastModified: card.lastModified,
            createdAt: card.createdAt,
            labels: labels.isEmpty ? nil : labels,
            assignedUsers: card.assignedUsers,
            attachments: card.attachments,
            attachmentCount: card.attachmentCount,
            owner: card.owner,
            order: card.order,
            archived: card.archived,
            done: card.done,
            duedate: card.duedate,
            deletedAt: card.deletedAt,
            commentsUnread: card.commentsUnread,
            commentsCount: card.commentsCount,
            overdue: card.overdue,
            etag: card.etag
        )
        self.card = newCard
    }

    func assignUser(_ user: Owner) {
        Task {
            viewModel.assignUserToCard(cardId: card.id, stackId: card.stackId, user: user)
            var currentUsers = Array(card.assignedUsers ?? [])
            let newAssignment = AssignedUser(id: Int32.random(in: 1...Int32.max), participant: user, cardId: card.id)
            currentUsers.append(newAssignment)
            updateCardAssignedUsers(currentUsers)
        }
    }

    func unassignUser(_ userId: String) {
        Task {
            viewModel.unassignUserFromCard(cardId: card.id, stackId: card.stackId, userId: userId)
            let currentUsers = Array(card.assignedUsers ?? [])
            let newUsers = currentUsers.filter { $0.participant.uid != userId }
            updateCardAssignedUsers(newUsers)
        }
    }

    private func updateCardAssignedUsers(_ users: [AssignedUser]) {
        let newCard = card.doCopy(
            id: card.id,
            title: card.title,
            description: card.description_,
            stackId: card.stackId,
            type: card.type,
            lastModified: card.lastModified,
            createdAt: card.createdAt,
            labels: card.labels,
            assignedUsers: users.isEmpty ? nil : users,
            attachments: card.attachments,
            attachmentCount: card.attachmentCount,
            owner: card.owner,
            order: card.order,
            archived: card.archived,
            done: card.done,
            duedate: card.duedate,
            deletedAt: card.deletedAt,
            commentsUnread: card.commentsUnread,
            commentsCount: card.commentsCount,
            overdue: card.overdue,
            etag: card.etag
        )
        self.card = newCard
    }

    func updateDueDate(_ date: String?) {
        Task {
            viewModel.updateCardDueDate(cardId: card.id, stackId: card.stackId, dueDate: date)
            let newCard = card.doCopy(
                id: card.id,
                title: card.title,
                description: card.description_,
                stackId: card.stackId,
                type: card.type,
                lastModified: card.lastModified,
                createdAt: card.createdAt,
                labels: card.labels,
                assignedUsers: card.assignedUsers,
                attachments: card.attachments,
                attachmentCount: card.attachmentCount,
                owner: card.owner,
                order: card.order,
                archived: card.archived,
                done: card.done,
                duedate: date,
                deletedAt: card.deletedAt,
                commentsUnread: card.commentsUnread,
                commentsCount: card.commentsCount,
                overdue: card.overdue,
                etag: card.etag
            )
            self.card = newCard
        }
    }

    func updateDescription(_ description: String) {
        Task {
            viewModel.updateCardDescription(cardId: card.id, stackId: card.stackId, newDescription: description)
            let newCard = card.doCopy(
                id: card.id,
                title: card.title,
                description: description,
                stackId: card.stackId,
                type: card.type,
                lastModified: card.lastModified,
                createdAt: card.createdAt,
                labels: card.labels,
                assignedUsers: card.assignedUsers,
                attachments: card.attachments,
                attachmentCount: card.attachmentCount,
                owner: card.owner,
                order: card.order,
                archived: card.archived,
                done: card.done,
                duedate: card.duedate,
                deletedAt: card.deletedAt,
                commentsUnread: card.commentsUnread,
                commentsCount: card.commentsCount,
                overdue: card.overdue,
                etag: card.etag
            )
            self.card = newCard
        }
    }

    func loadAttachments() {
        guard !isLoadingAttachments else { return }
        isLoadingAttachments = true

        Task {
            do {
                let result = try await viewModel.getAttachments(cardId: card.id, stackId: card.stackId)
                if let success = (result as AnyObject).value(forKey: "value") as? NSArray {
                    self.attachments = success.compactMap { $0 as? Attachment }
                }
            } catch {
                self.error = error.localizedDescription
            }
            self.isLoadingAttachments = false
        }
    }

    func loadComments() {
        guard !isLoadingComments else { return }
        isLoadingComments = true

        Task {
            do {
                let result = try await viewModel.getComments(cardId: card.id)
                if let success = (result as AnyObject).value(forKey: "value") as? NSArray {
                    self.comments = success.compactMap { $0 as? Comment }
                }
            } catch {
                self.error = error.localizedDescription
            }
            self.isLoadingComments = false
        }
    }

    func loadActivity() {
        guard !isLoadingActivity else { return }
        isLoadingActivity = true

        Task {
            do {
                let result = try await viewModel.getCardActivity(cardId: card.id)
                if let success = (result as AnyObject).value(forKey: "value") as? NSArray {
                    self.activities = success.compactMap { $0 as? ComposeApp.Activity }
                }
            } catch {
                self.error = error.localizedDescription
            }
            self.isLoadingActivity = false
        }
    }

    func addComment() {
        let text = newCommentText.trimmingCharacters(in: .whitespaces)
        guard !text.isEmpty else { return }

        Task {
            do {
                let result = try await viewModel.createComment(cardId: card.id, message: text, parentId: nil)
                _ = result
                newCommentText = ""
                loadComments()
            } catch {
                self.error = error.localizedDescription
            }
        }
    }
}
