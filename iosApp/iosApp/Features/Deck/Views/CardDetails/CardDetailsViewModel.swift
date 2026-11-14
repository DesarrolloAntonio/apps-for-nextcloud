import SwiftUI
import ComposeApp

@MainActor
class CardDetailsViewModelWrapper: ObservableObject {
    @Published var card: Card
    @Published var error: String?
    @Published var newCommentText: String = ""
    /// El nombre de la columna donde está la tarjeta, para poder decir en la cabecera dónde vive.
    @Published private(set) var stackTitle: String?

    @Published private(set) var attachments: [Attachment] = []
    @Published private(set) var comments: [Comment] = []
    @Published private(set) var activities: [ComposeApp.Activity] = []
    @Published private(set) var isLoadingAttachments = false
    @Published private(set) var isLoadingComments = false
    @Published private(set) var isLoadingActivity = false
    /// F31 (QA 2026-11-13): la carga falló (normalmente sin red). Sin esto la pestaña decía «No Comments»
    /// —como si la tarjeta no tuviera— porque los errores de red se callan a propósito (no son alertas).
    @Published private(set) var attachmentsLoadFailed = false
    @Published private(set) var commentsLoadFailed = false
    @Published private(set) var activityLoadFailed = false

    private let boardId: Int32
    private let cardId: Int32
    private let stackId: Int32
    private let viewModel: BoardContentViewModel
    private let koinHelper = KoinIOSHelperKt.koinHelper
    private var uiStateCancellable: Cancellable?

    init(card: Card, boardId: Int32) {
        self.card = card
        self.boardId = boardId
        self.cardId = card.id
        self.stackId = card.stackId
        self.viewModel = KoinHelper.shared.getBoardContentViewModel()
        observeState()
    }

    private func observeState() {
        // Observe BoardUiState to get updated card data
        let uiStateWrapper = koinHelper.observeBoardContentUiState()
        uiStateCancellable = uiStateWrapper.watch { [weak self] state in
            guard let self = self else { return }
            Task { @MainActor in
                // Find the updated card in the stacks
                for stack in state.stacks {
                    if let updatedCard = stack.cards.first(where: { $0.id == self.cardId }) {
                        self.card = updatedCard
                        self.stackTitle = stack.title
                        break
                    }
                }
            }
        }
    }

    deinit {
        uiStateCancellable?.cancel()
    }

    // MARK: - Card Actions

    /// Renombrar la tarjeta desde su propio detalle. Antes sólo se podía desde el ⋯ de la tarjeta
    /// en el tablero, así que la pantalla que existe para editarla era justo la que no dejaba
    /// cambiarle el nombre.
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

    /// `date == nil` clears the start date (`Patch.Set(null)` on the shared side, CARD-PUT-001).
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
        guard !isLoadingAttachments else { return }
        isLoadingAttachments = true

        Task {
            do {
                // Use the helper that returns List directly (unwraps Result in Kotlin)
                let result = try await koinHelper.getCardAttachments(cardId: card.id, stackId: card.stackId)
                self.attachments = Array(result)
                self.attachmentsLoadFailed = false
            } catch {
                self.attachmentsLoadFailed = true
                // Don't show network/offline errors as alerts
                if !NetworkErrorUtils.isNetworkError(error) {
                    self.error = error.localizedDescription
                }
            }
            self.isLoadingAttachments = false
        }
    }

    /// Borra un adjunto y refresca la lista.
    ///
    /// La pestaña era de **sólo lectura** en iOS: se podía subir un fichero y no quitarlo. Android
    /// lo tenía desde el principio.
    func deleteAttachment(_ attachment: Attachment) {
        Task {
            do {
                try await koinHelper.deleteCardAttachment(
                    cardId: card.id,
                    stackId: card.stackId,
                    attachmentId: attachment.id
                )
                // Fuera de la lista al momento; la recarga confirma contra el servidor.
                self.attachments.removeAll { $0.id == attachment.id }
                self.isLoadingAttachments = false
                self.loadAttachments()
            } catch {
                if !NetworkErrorUtils.isNetworkError(error) {
                    self.error = error.localizedDescription
                }
            }
        }
    }

    func loadComments() {
        guard !isLoadingComments else { return }
        isLoadingComments = true

        Task {
            do {
                let result = try await koinHelper.getCardComments(cardId: card.id)
                self.comments = Array(result)
                self.commentsLoadFailed = false
            } catch {
                self.commentsLoadFailed = true
                // Don't show network/offline errors as alerts
                if !NetworkErrorUtils.isNetworkError(error) {
                    self.error = error.localizedDescription
                }
            }
            self.isLoadingComments = false
        }
    }

    func loadActivity() {
        guard !isLoadingActivity else { return }
        isLoadingActivity = true

        Task {
            do {
                let result = try await koinHelper.getCardActivity(cardId: card.id)
                self.activities = Array(result)
                self.activityLoadFailed = false
            } catch {
                self.activityLoadFailed = true
                // Don't show network/offline errors as alerts
                if !NetworkErrorUtils.isNetworkError(error) {
                    self.error = error.localizedDescription
                }
            }
            self.isLoadingActivity = false
        }
    }

    func addComment() {
        let text = newCommentText.trimmingCharacters(in: .whitespaces)
        guard !text.isEmpty else { return }

        Task {
            do {
                _ = try await koinHelper.createCardComment(cardId: card.id, message: text, parentId: nil)
                newCommentText = ""
                loadComments()
            } catch {
                // Don't show network/offline errors as alerts
                if !NetworkErrorUtils.isNetworkError(error) {
                    self.error = error.localizedDescription
                }
            }
        }
    }
}
