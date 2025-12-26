import SwiftUI
import ComposeApp

/// Card details view with tabs for Details, Attachments, Comments, Activity
struct CardDetailsView: View {
    let card: Card
    let boardId: Int32

    @Environment(\.dismiss) private var dismiss
    @StateObject private var viewModel: CardDetailsViewModelWrapper
    @State private var selectedTab: CardDetailTab = .details

    init(card: Card, boardId: Int32) {
        self.card = card
        self.boardId = boardId
        _viewModel = StateObject(wrappedValue: CardDetailsViewModelWrapper(card: card, boardId: boardId))
    }

    var body: some View {
        VStack(spacing: 0) {
            // Tab bar
            tabBar

            // Tab content
            TabView(selection: $selectedTab) {
                detailsTab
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
        .navigationTitle(card.title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                Button("Done") { dismiss() }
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

    // MARK: - Details Tab

    private var detailsTab: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // Status badges
                statusSection

                // Description
                descriptionSection

                // Labels
                labelsSection

                // Assigned Users
                assignedUsersSection

                // Due Date
                dueDateSection

                // Metadata
                metadataSection
            }
            .padding()
        }
    }

    private var statusSection: some View {
        HStack(spacing: 8) {
            if card.archived {
                StatusBadge(text: "Archived", color: .orange)
            }
            if card.done?.isEmpty == false {
                StatusBadge(text: "Completed", color: .green)
            }
            Spacer()
        }
    }

    private var descriptionSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("Description", systemImage: "text.alignleft")
                .font(.subheadline.bold())
                .foregroundStyle(.secondary)

            if let description = card.description_, !description.isEmpty {
                Text(description)
                    .font(.body)
            } else {
                Text("No description")
                    .font(.body)
                    .foregroundStyle(.secondary)
                    .italic()
            }
        }
    }

    private var labelsSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("Labels", systemImage: "tag")
                .font(.subheadline.bold())
                .foregroundStyle(.secondary)

            if let labels = card.labels, !labels.isEmpty {
                FlowLayout(spacing: 6) {
                    ForEach(Array(labels), id: \.id) { label in
                        LabelBadgeView(label: label)
                    }
                }
            } else {
                Text("No labels")
                    .font(.body)
                    .foregroundStyle(.secondary)
                    .italic()
            }
        }
    }

    private var assignedUsersSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("Assigned", systemImage: "person.2")
                .font(.subheadline.bold())
                .foregroundStyle(.secondary)

            if let assignedUsers = card.assignedUsers, !assignedUsers.isEmpty {
                VStack(spacing: 8) {
                    ForEach(Array(assignedUsers), id: \.participant.uid) { assignment in
                        HStack(spacing: 12) {
                            UserAvatarView(user: assignment.participant, size: 36)

                            VStack(alignment: .leading, spacing: 2) {
                                Text(assignment.participant.displayname ?? "Unknown")
                                    .font(.subheadline)
                                    .fontWeight(.medium)

                                Text("@\(assignment.participant.uid)")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }

                            Spacer()
                        }
                        .padding(.vertical, 4)
                    }
                }
            } else {
                Text("No one assigned")
                    .font(.body)
                    .foregroundStyle(.secondary)
                    .italic()
            }
        }
    }

    private var dueDateSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("Due Date", systemImage: "calendar")
                .font(.subheadline.bold())
                .foregroundStyle(.secondary)

            if let dueDate = card.duedate, !dueDate.isEmpty {
                HStack {
                    Text(formatDate(dueDate))
                        .font(.body)

                    if isDueDateOverdue(dueDate) {
                        Text("Overdue")
                            .font(.caption)
                            .foregroundStyle(.white)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(Capsule().fill(Color.red))
                    }
                }
            } else {
                Text("No due date set")
                    .font(.body)
                    .foregroundStyle(.secondary)
                    .italic()
            }
        }
    }

    private var metadataSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("Info", systemImage: "info.circle")
                .font(.subheadline.bold())
                .foregroundStyle(.secondary)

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

    // MARK: - Helpers

    private func formatDate(_ dateString: String) -> String {
        // Simple date formatting - could use DateFormatter for proper localization
        if dateString.count >= 10 {
            return String(dateString.prefix(10))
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

    private func isDueDateOverdue(_ dateString: String) -> Bool {
        // TODO: Implement proper date comparison
        return false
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
        // Simple formatting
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
    @Published var error: String?
    @Published var newCommentText: String = ""

    @Published private(set) var attachments: [Attachment] = []
    @Published private(set) var comments: [Comment] = []
    @Published private(set) var activities: [ComposeApp.Activity] = []
    @Published private(set) var isLoadingAttachments = false
    @Published private(set) var isLoadingComments = false
    @Published private(set) var isLoadingActivity = false

    private let card: Card
    private let boardId: Int32
    private let viewModel: BoardContentViewModel

    init(card: Card, boardId: Int32) {
        self.card = card
        self.boardId = boardId
        self.viewModel = KoinHelper.shared.getBoardContentViewModel()
    }

    func loadAttachments() {
        guard !isLoadingAttachments else { return }
        isLoadingAttachments = true

        Task {
            do {
                let result = try await viewModel.getAttachments(cardId: card.id, stackId: card.stackId)
                // Result from Kotlin - try to extract success value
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
                // If no exception, consider it success
                _ = result
                newCommentText = ""
                loadComments() // Refresh comments
            } catch {
                self.error = error.localizedDescription
            }
        }
    }
}
