import SwiftUI
import ComposeApp

struct CardItemView: View {
    @Environment(\.colorScheme) private var colorScheme

    /// The card's URL, if it has one and it can be opened.
    ///
    /// Only `http`/`https`: anyone with access to the board can write a card title, so a scheme from
    /// another app must never reach `openURL`. It is the same guard as the shared `openUrl` in
    /// `core/common`, which Swift can't see because the framework doesn't export `core/common`.
    private var cardLinkURL: URL? {
        guard let link = CardReferenceKt.cardLinkOf(card: card),
              let url = URL(string: link),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else { return nil }
        return url
    }

    /// The title with the link mark **inside the text**, and that mark is tappable.
    ///
    /// Inline it reserves no width, while a separate icon next to the ⋯ would take a column for the full
    /// height of the title.
    ///
    /// The mark has to be a character: a `Text(Image(...))` takes no action, and `AttributedString`, which
    /// does support `.link` per run, can't draw SF symbols. It is ⚭ (U+26AD, two interlocked rings) because
    /// it inherits the link blue, the iOS signal for "tappable"; an emoji such as 🔗 can't be tinted.
    ///
    /// Caveat: VoiceOver reads it by its Unicode name.
    private var cardTitleText: AttributedString {
        let title = AttributedString(CardReferenceKt.displayTitleOf(card: card))
        // The compact card has a single line for the title, and the mark would take it.
        guard !isCompact, let url = cardLinkURL else { return title }

        var mark = AttributedString("⚭")
        mark.link = url

        // Non-breaking space (U+00A0): with a normal one, a title made of one long word moves entirely
        // to the second line and leaves the mark alone on top.
        return mark + AttributedString("\u{00A0}") + title
    }

    let card: Card
    let boardId: Int32
    let authHeader: String
    let serverUrl: String
    let showImages: Bool
    /// One line of title, the due date as an icon and the labels as bars, like the compact mode of Android.
    let isCompact: Bool
    let onTap: () -> Void
    /// `nil` = the card cannot be changed, and the menu is not drawn.
    let onAction: ((CardMenuAction) -> Void)?

    // Get image attachments for preview
    private var imageAttachments: [Attachment] {
        AttachmentUtils.shared.getPreviewImages(attachments: card.attachments, maxCount: 3)
    }

    private var hasImages: Bool {
        !imageAttachments.isEmpty
    }

    private var shouldShowImagePreview: Bool {
        showImages && hasImages && boardId != 0
    }

    /// `done` is an ISO-8601 string, not a boolean: done = not empty.
    private var isDone: Bool { card.done?.isEmpty == false }

    /// The same green as Android.
    private static let doneColor = Color(red: 0.30, green: 0.69, blue: 0.31)

    // Per-card colour (Deck 1.18.0+). Kept in sync with the Android `CardItem`.

    private var cardColor: Color? {
        guard let hex = card.color, !hex.isEmpty else { return nil }
        return Color(hex: hex)
    }

    var body: some View {
        // `onTapGesture` instead of a Button: the expanded touch target of a Button
        // conflicts with the .draggable() gesture recognizers, and long-pressing a
        // card above one with an image would drag the one with the image instead.
        VStack(alignment: .leading, spacing: 0) {
            // Image preview section
            if shouldShowImagePreview {
                imagePreviewSection
            }

            // Card content
            VStack(alignment: .leading, spacing: 6) {
                // Title row with menu
                HStack(alignment: .top) {
                    // If the title is only a URL and the server has resolved the link, the page title is shown,
                    // like the web does. What gets edited is still the real title; this is only what is drawn. The
                    // mark in front opens the link.
                    Text(cardTitleText)
                        .font(.subheadline)
                        .fontWeight(.medium)
                        // Same cap as Android: the resolved title of a web page can be very long and would eat the
                        // column. The full title is in the detail.
                        .lineLimit(isCompact ? 1 : 4)
                        .foregroundStyle(card.archived ? .secondary : .primary)
                        .multilineTextAlignment(.leading)

                    Spacer()

                    if isCompact, let dueDate = card.duedate, !dueDate.isEmpty {
                        compactDueDateIcon(dueDate: dueDate)
                    }

                    if let onAction {
                        cardMenu(onAction: onAction)
                    }
                }

                // Done card: green check plus when it was done. It goes BEFORE the labels, as on Android
                // (`CardIndicators.kt`), and with the same green.
                if let done = card.done, !done.isEmpty {
                    HStack(spacing: 4) {
                        Image(systemName: "checkmark.circle")
                        Text(DateUtils.shared.formatDueDate(dateString: done))
                    }
                    .font(.caption2)
                    .fontWeight(.medium)
                    .foregroundStyle(Self.doneColor)
                }

                // Labels - wrapping like Android
                if let labels = card.labels, !labels.isEmpty {
                    if isCompact {
                        compactLabels(labels)
                    } else {
                        FlowLayout(spacing: 4) {
                            ForEach(labels, id: \.id) { label in
                                LabelBadgeView(label: label)
                            }
                        }
                    }
                }

                if !isCompact {
                    indicatorsRow
                }
            }
            .padding(isCompact ? 10 : 14)
        }
        // Mist glass. The card's own colour tints the whole surface and the border.
        .background {
            let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
            let mist = MistScheme.current(colorScheme)
            shape
                .fill(.ultraThinMaterial)
                .overlay { shape.fill(mist.cardTint) }
                .overlay {
                    if let colour = cardColor {
                        shape.fill(colour.opacity(mist.isDark ? 0.22 : 0.16))
                    }
                }
        }
        .overlay {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .strokeBorder(cardColor?.opacity(0.45) ?? MistScheme.current(colorScheme).cardRim,
                              lineWidth: 0.5)
        }
        .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .shadow(color: MistScheme.current(colorScheme).shadows[0].color,
                radius: 10, y: 6)
        .contentShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .onTapGesture { onTap() }
    }

    // MARK: - Indicators

    /// Footer row: due date, attachments, description, comments, spacer, avatars
    private var indicatorsRow: some View {
        HStack(spacing: 8) {
            // Due date. It goes FIRST, as on the web and on Android (`CardIndicators.kt`), and is hidden
            // if the card is done, same rule as there.
            if !isDone, let dueDate = card.duedate, !dueDate.isEmpty {
                dueDateBadge(dueDate: dueDate)
            }

            // Attachments count
            if let attachmentCount = card.attachmentCount?.int32Value, attachmentCount > 0 {
                HStack(spacing: 2) {
                    Image(systemName: "paperclip")
                    Text("\(attachmentCount)")
                }
                .font(.caption2)
                .foregroundStyle(.secondary)
            }

            // Description indicator (icon only, no text)
            if let description = card.description_, !description.isEmpty {
                Image(systemName: "text.alignleft")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }

            // "3/5" counter of the description's task list, like the web. The parser is the same one
            // Android uses (`core/model`), so both platforms count exactly the same.
            if let checklist = CardChecklistKt.checklistProgressOf(description: card.description_) {
                HStack(spacing: 2) {
                    Image(systemName: checklist.isComplete ? "checkmark.square" : "checklist")
                    Text("\(checklist.done)/\(checklist.total)")
                }
                .font(.caption2)
                .foregroundStyle(checklist.isComplete ? Color.green : Color.secondary)
            }

            // Comments count
            if card.commentsCount > 0 {
                HStack(spacing: 2) {
                    Image(systemName: "bubble.left")
                    Text("\(card.commentsCount)")
                }
                .font(.caption2)
                .foregroundStyle(.secondary)
            }

            Spacer()

            // Assigned users avatars
            if let assignedUsers = card.assignedUsers, !assignedUsers.isEmpty {
                HStack(spacing: -6) {
                    ForEach(Array(assignedUsers.prefix(3)), id: \.participant.uid) { assignment in
                        UserAvatarView(user: assignment.participant, size: 22)
                    }
                    if assignedUsers.count > 3 {
                        Text("+\(assignedUsers.count - 3)")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
    }

    /// The labels of the compact card: only their colour.
    private func compactLabels(_ labels: [ComposeApp.Label]) -> some View {
        FlowLayout(spacing: 3) {
            ForEach(labels, id: \.id) { label in
                Capsule()
                    .fill(Color(hex: label.color))
                    .frame(width: 20, height: 8)
                    .accessibilityLabel(label.title)
            }
        }
    }

    /// The due date of the compact card: the colour says how it is going, and the date is in the detail.
    private func compactDueDateIcon(dueDate: String) -> some View {
        let isToday = DateUtils.shared.isToday(dateString: dueDate)
        let color: Color = if isDone {
            Self.doneColor
        } else if DateUtils.shared.isOverdue(dateString: dueDate) {
            .red
        } else {
            .secondary
        }
        return Image(systemName: isToday ? "clock" : "calendar")
            .font(.caption)
            .foregroundStyle(color)
            .frame(height: 24)
            .accessibilityLabel("Due \(DateUtils.shared.formatDueDate(dateString: dueDate))")
    }

    // MARK: - Image Preview Section

    private var imagePreviewSection: some View {
        let imageHeight: CGFloat = 90
        let cornerRadius: CGFloat = 11 // Slightly less than card's 12 to account for border

        return HStack(spacing: 2) {
            ForEach(imageAttachments, id: \.id) { attachment in
                let imageUrl = AttachmentUtils.shared.buildAttachmentPreviewUrl(
                    serverUrl: serverUrl,
                    cardId: card.id,
                    attachment: attachment,
                    width: imageAttachments.count == 1 ? 1024 : (imageAttachments.count == 2 ? 512 : 340),
                    height: 0
                )

                ZStack {
                    // Placeholder background
                    Color(.systemGray5)

                    AuthenticatedAsyncImage(
                        url: imageUrl,
                        authHeader: authHeader,
                        contentMode: .fill,
                        showLoadingIndicator: false,
                        showErrorIcon: false
                    )
                }
                .frame(maxWidth: .infinity)
                .frame(height: imageHeight)
            }
        }
        .frame(height: imageHeight)
        .clipShape(UnevenRoundedRectangle(topLeadingRadius: cornerRadius, topTrailingRadius: cornerRadius))
    }

    private func cardMenu(onAction: @escaping (CardMenuAction) -> Void) -> some View {
        Menu {
            Button {
                onAction(.viewDetails)
            } label: {
                Label("Card details", systemImage: "doc.text")
            }

            Button {
                onAction(.editTitle)
            } label: {
                Label("Edit title", systemImage: "pencil")
            }

            // Assign/Unassign self
            if isCurrentUserAssigned {
                Button {
                    onAction(.unassignSelf)
                } label: {
                    Label("Unassign from me", systemImage: "person.badge.minus")
                }
            } else {
                Button {
                    onAction(.assignSelf)
                } label: {
                    Label("Assign to me", systemImage: "person.badge.plus")
                }
            }

            Button {
                onAction(.toggleDone)
            } label: {
                Label(
                    isDone ? "Mark as not done" : "Mark as done",
                    systemImage: isDone ? "xmark.circle" : "checkmark.circle"
                )
            }

            Divider()

            Button {
                onAction(.moveCopy)
            } label: {
                Label("Move/copy card", systemImage: "rectangle.portrait.and.arrow.right")
            }

            if card.archived {
                Button {
                    onAction(.unarchive)
                } label: {
                    Label("Unarchive card", systemImage: "tray.and.arrow.up")
                }
            } else {
                Button {
                    onAction(.archive)
                } label: {
                    Label("Archive card", systemImage: "archivebox")
                }
            }

            Button(role: .destructive) {
                onAction(.delete)
            } label: {
                Label("Delete card", systemImage: "trash")
            }
        } label: {
            Image(systemName: "ellipsis")
                .font(.caption)
                .foregroundStyle(.secondary)
                .frame(width: 24, height: 24)
        }
        .accessibilityIdentifier("card_menu_\(card.id)")
    }

    /// Check if current user is assigned to this card
    private var isCurrentUserAssigned: Bool {
        guard let assignedUsers = card.assignedUsers else { return false }
        let currentUserId = KoinIOSHelperKt.koinHelper.getSessionInfo().username
        return assignedUsers.contains { $0.participant.uid == currentUserId }
    }

    /// Overdue: only the text goes red, with no filled pill, as on Android and the web.
    private func dueDateBadge(dueDate: String) -> some View {
        let isOverdue = DateUtils.shared.isOverdue(dateString: dueDate)
        return HStack(spacing: 2) {
            Image(systemName: "calendar")
            Text(DateUtils.shared.formatDueDate(dateString: dueDate))
        }
        .font(.caption2)
        .fontWeight(isOverdue ? .medium : .regular)
        .foregroundStyle(isOverdue ? Color.red : Color.secondary)
    }
}
