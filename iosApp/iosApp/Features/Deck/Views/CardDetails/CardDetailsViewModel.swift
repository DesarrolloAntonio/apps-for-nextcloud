import SwiftUI
import ComposeApp

@MainActor
class CardDetailsViewModelWrapper: ObservableObject {
    @Published private(set) var card: Card
    /// The failure to show: the one of the last change of the card, or of a comment or an attachment.
    @Published private(set) var error: String?
    @Published var newCommentText: String = ""
    /// The name of the column the card is in, so the header can say where it lives.
    @Published private(set) var stackTitle: String?
    @Published private(set) var availableLabels: [ComposeApp.Label] = []
    @Published private(set) var availableUsers: [Owner] = []
    /// `false` = the board is shared without permission to edit. Comments are still allowed.
    @Published private(set) var canEdit = true

    @Published private(set) var attachments: [Attachment] = []
    @Published private(set) var comments: [Comment] = []
    @Published private(set) var activities: [ComposeApp.Activity] = []
    /// Whether the lists above are the real ones, and not empty because nobody has asked for them yet.
    private(set) var attachmentsLoaded = false
    private(set) var commentsLoaded = false
    private(set) var activityLoaded = false
    /// Being asked for right now, so as not to ask twice.
    @Published private var isFetchingAttachments = false
    @Published private var isFetchingComments = false
    @Published private var isFetchingActivity = false
    /// Nothing to show until it arrives. Coming back to a tab asks again, but what it had stays on screen meanwhile.
    var isLoadingAttachments: Bool { isFetchingAttachments && !attachmentsLoaded }
    var isLoadingComments: Bool { isFetchingComments && !commentsLoaded }
    var isLoadingActivity: Bool { isFetchingActivity && !activityLoaded }
    /// The load failed (usually offline). Without this the tab would say "No Comments", as if the card had
    /// none, because network errors are silenced on purpose (they are not alerts).
    @Published private(set) var attachmentsLoadFailed = false
    @Published private(set) var commentsLoadFailed = false
    @Published private(set) var activityLoadFailed = false

    private let cardId: Int32
    private let viewModel: BoardContentViewModel
    private let koinHelper = KoinIOSHelperKt.koinHelper
    private var uiStateCancellable: Cancellable?
    private let savingWrapper: FlowWrapper<KotlinBoolean>
    private var savingCancellable: Cancellable?

    init(card: Card) {
        let viewModel = KoinHelper.shared.getBoardContentViewModel()
        self.card = card
        self.cardId = card.id
        self.viewModel = viewModel
        self.savingWrapper = FlowWrapper<KotlinBoolean>(flow: viewModel.isSavingCard)
        observeState()
    }

    private func observeState() {
        // Observe BoardUiState to get updated card data
        let uiStateWrapper = koinHelper.observeBoardContentUiState()
        uiStateCancellable = uiStateWrapper.watch { [weak self] state in
            Task { @MainActor in
                guard let self else { return }
                if let board = state.board {
                    self.availableLabels = Array(board.labels)
                    self.availableUsers = Array(self.viewModel.getAvailableBoardUsers())
                    self.canEdit = board.permissions.edit || board.permissions.manage
                }
                self.refreshCard()
                self.stackTitle = state.allStacks.first(where: { $0.id == self.card.stackId })?.title

                // Without network the change is queued, so it is not an error. Only what comes from the state is
                // replaced here: the failure of a comment or an attachment is not in it.
                if let text = state.error, !NetworkErrorUtils.isNetworkError(text), self.error != text.localized {
                    self.error = text.localized
                }
            }
        }

        savingCancellable = savingWrapper.watch { [weak self] isSaving in
            guard !isSaving.boolValue else { return }
            Task { @MainActor in
                // If the change went well, its own state brings it; this is for the one that failed, to go back to
                // what is saved. The wait is for Room, which takes a moment to emit the last write: reading at once
                // would draw the card from before it.
                try? await Task.sleep(for: .milliseconds(300))
                self?.refreshCard()
            }
        }
    }

    /// Takes the card as it is saved, unless something is still being saved: until then what arrives is the echo of
    /// an earlier change. Ticking three checkboxes in a row would untick the last ones, and the next tick would be
    /// sent on top of that text.
    private func refreshCard() {
        guard savingWrapper.currentValue()?.boolValue != true else { return }
        // Through the ViewModel: a card created offline changes its id when it is uploaded.
        if let saved = viewModel.getCardById(cardId: cardId) { card = saved }
    }

    deinit {
        uiStateCancellable?.cancel()
        savingCancellable?.cancel()
    }

    func dismissError() {
        error = nil
        viewModel.clearError()
    }

    // MARK: - Card Actions

    /// Renames the card from its own detail.
    func updateTitle(_ newTitle: String) {
        let trimmed = newTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, trimmed != card.title else { return }
        viewModel.updateCardTitle(card: card, newTitle: trimmed)
        self.card = card.copyWith(title: trimmed)
    }

    func toggleDone() {
        let currentlyDone = !(card.done?.isEmpty ?? true)
        viewModel.toggleCardDone(cardId: card.id, stackId: card.stackId, currentlyDone: currentlyDone)
        let formatter = ISO8601DateFormatter()
        let newDoneValue = currentlyDone ? nil : formatter.string(from: Date())
        self.card = card.copyWith(done: newDoneValue)
    }

    func archiveCard() {
        viewModel.archiveCard(cardId: card.id, stackId: card.stackId)
        self.card = card.copyWith(archived: true)
    }

    func unarchiveCard() {
        viewModel.unarchiveCard(cardId: card.id, stackId: card.stackId)
        self.card = card.copyWith(archived: false)
    }

    func toggleLabel(_ label: ComposeApp.Label) {
        let currentLabels = Array(card.labels ?? [])
        if currentLabels.contains(where: { $0.id == label.id }) {
            viewModel.removeLabelFromCard(stackId: card.stackId, cardId: card.id, labelId: label.id)
            let newLabels = currentLabels.filter { $0.id != label.id }
            self.card = card.copyWith(labels: newLabels.isEmpty ? nil : newLabels)
        } else {
            viewModel.assignLabelToCard(stackId: card.stackId, cardId: card.id, labelId: label.id)
            var newLabels = currentLabels
            newLabels.append(label)
            self.card = card.copyWith(labels: newLabels)
        }
    }

    func assignUser(_ user: Owner) {
        viewModel.assignUserToCard(cardId: card.id, stackId: card.stackId, user: user)
        var currentUsers = Array(card.assignedUsers ?? [])
        let newAssignment = AssignedUser(id: Int32.random(in: 1...Int32.max), participant: user, cardId: card.id)
        currentUsers.append(newAssignment)
        self.card = card.copyWith(assignedUsers: currentUsers)
    }

    func unassignUser(_ userId: String) {
        viewModel.unassignUserFromCard(cardId: card.id, stackId: card.stackId, userId: userId)
        let currentUsers = Array(card.assignedUsers ?? [])
        let newUsers = currentUsers.filter { $0.participant.uid != userId }
        self.card = card.copyWith(assignedUsers: newUsers.isEmpty ? nil : newUsers)
    }

    func updateDueDate(_ date: String?) {
        viewModel.updateCardDueDate(cardId: card.id, stackId: card.stackId, dueDate: date)
        self.card = card.copyWith(duedate: date)
    }

    /// `date == nil` clears the start date (`Patch.Set(null)` on the shared side).
    func updateStartDate(_ date: String?) {
        viewModel.updateCardStartDate(cardId: card.id, stackId: card.stackId, startDate: date)
        self.card = card.copyWith(startdate: date)
    }

    /// `colorHex` is a hex without '#', or nil to remove the card's colour.
    func updateColor(_ colorHex: String?) {
        viewModel.setCardColor(card: card, colorHex: colorHex)
        self.card = card.copyWith(color: colorHex)
    }

    func updateDescription(_ description: String) {
        viewModel.updateCardDescription(cardId: card.id, stackId: card.stackId, newDescription: description)
        self.card = card.copyWith(description: description)
    }

    // MARK: - Load Data

    func loadAttachments() {
        guard !isFetchingAttachments else { return }
        isFetchingAttachments = true

        Task {
            do {
                // Use the helper that returns List directly (unwraps Result in Kotlin)
                let result = try await koinHelper.getCardAttachments(cardId: card.id, stackId: card.stackId)
                self.attachments = Array(result)
                self.attachmentsLoaded = true
                self.attachmentsLoadFailed = false
            } catch {
                self.attachmentsLoadFailed = true
                // Don't show network/offline errors as alerts
                if !NetworkErrorUtils.isNetworkError(error) {
                    self.error = error.userMessage
                }
            }
            self.isFetchingAttachments = false
        }
    }

    func deleteAttachment(_ attachment: Attachment) {
        Task {
            do {
                try await koinHelper.deleteCardAttachment(
                    cardId: card.id,
                    stackId: card.stackId,
                    attachmentId: attachment.id,
                    type: attachment.type
                )
                self.attachments.removeAll { $0.id == attachment.id }
            } catch {
                // It is not queued, so being offline has to be said too: it is still there and nothing will delete it.
                self.error = NetworkErrorUtils.isNetworkError(error)
                    ? String(localized: "Couldn't delete the attachment: the server can't be reached. Try again later.")
                    : error.userMessage
            }
        }
    }

    func loadComments() {
        guard !isFetchingComments else { return }
        isFetchingComments = true

        Task {
            do {
                let result = try await koinHelper.getCardComments(cardId: card.id)
                self.comments = Array(result)
                self.commentsLoaded = true
                self.commentsLoadFailed = false
            } catch {
                self.commentsLoadFailed = true
                // Don't show network/offline errors as alerts
                if !NetworkErrorUtils.isNetworkError(error) {
                    self.error = error.userMessage
                }
            }
            self.isFetchingComments = false
        }
    }

    func loadActivity() {
        guard !isFetchingActivity else { return }
        isFetchingActivity = true

        Task {
            do {
                let result = try await koinHelper.getCardActivity(cardId: card.id)
                self.activities = Array(result)
                self.activityLoaded = true
                self.activityLoadFailed = false
            } catch {
                self.activityLoadFailed = true
                // Don't show network/offline errors as alerts
                if !NetworkErrorUtils.isNetworkError(error) {
                    self.error = error.userMessage
                }
            }
            self.isFetchingActivity = false
        }
    }

    /// The field is emptied when sending and not when the answer arrives: meanwhile a second tap would send the
    /// comment twice, and what is typed next would be deleted. Without network it is queued, which is not a failure.
    func addComment() {
        let text = newCommentText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        newCommentText = ""

        Task {
            do {
                let comment = try await koinHelper.createCardComment(cardId: card.id, message: text, parentId: nil)
                if !comments.contains(where: { $0.id == comment.id }) {
                    comments.insert(comment, at: 0)
                }
            } catch {
                if newCommentText.isEmpty { newCommentText = text }
                self.error = error.userMessage
            }
        }
    }
}
