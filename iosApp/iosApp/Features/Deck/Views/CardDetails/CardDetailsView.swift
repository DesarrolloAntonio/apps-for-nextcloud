import SwiftUI
import ComposeApp

struct CardDetailsView: View {
    @Environment(\.appAccent) private var accent
    let initialCard: Card
    let boardId: Int32
    let availableLabels: [ComposeApp.Label]
    let availableUsers: [Owner]
    let onCardUpdated: ((Card) -> Void)?

    @Environment(\.dismiss) private var dismiss
    @StateObject private var viewModel: CardDetailsViewModelWrapper
    @State private var selectedTab: CardDetailTab = .details
    /// Hay descripción a medio escribir: el «atrás» y el «Done» tienen que avisar antes de tirarla.
    @State private var descriptionHasUnsavedChanges = false
    @State private var showLeaveConfirmation = false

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
            // Vista previa del enlace, si la tarjeta salió de uno. Va encima de las pestañas, que
            // es donde la pone la web. Los márgenes van DENTRO del componente: puestos aquí, una
            // tarjeta sin enlace se comería el hueco igual.
            CardLinkPreview(card: viewModel.card)

            tabBar

            // Tab content without swipe gesture
            Group {
                switch selectedTab {
                case .details:
                    DetailsTab(
                        card: viewModel.card,
                        descriptionHasUnsavedChanges: $descriptionHasUnsavedChanges,
                        availableLabels: availableLabels,
                        availableUsers: availableUsers,
                        onMarkAsDone: { viewModel.toggleDone() },
                        onArchiveCard: { viewModel.archiveCard() },
                        onUnarchiveCard: { viewModel.unarchiveCard() },
                        onToggleLabel: { viewModel.toggleLabel($0) },
                        onAssignUser: { viewModel.assignUser($0) },
                        onUnassignUser: { viewModel.unassignUser($0) },
                        onDueDateChange: { viewModel.updateDueDate($0) },
                        onStartDateChange: { viewModel.updateStartDate($0) },
                        onColorChange: { viewModel.updateColor($0) },
                        onDescriptionChange: { viewModel.updateDescription($0) }
                    )
                case .attachments:
                    AttachmentsTab(
                        attachments: viewModel.attachments,
                        isLoading: viewModel.isLoadingAttachments
                    )
                case .comments:
                    CommentsTab(
                        comments: viewModel.comments,
                        isLoading: viewModel.isLoadingComments,
                        newCommentText: $viewModel.newCommentText,
                        onAddComment: { viewModel.addComment() }
                    )
                case .activity:
                    ActivityTab(
                        activities: viewModel.activities,
                        isLoading: viewModel.isLoadingActivity
                    )
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        // Etiqueta, no editor: aquí sí se resuelve el enlace, como hace la web en la cabecera del
        // diálogo. El campo de editar el título usa `card.title` en crudo — si se editara el
        // título resuelto, guardarlo se cargaría la URL.
        .navigationTitle(CardReferenceKt.displayTitleOf(card: viewModel.card))
        .navigationBarTitleDisplayMode(.inline)
        // Sólo se sustituye el «atrás» del sistema CUANDO hay algo que perder; el resto del tiempo
        // la navegación se queda exactamente como estaba.
        .navigationBarBackButtonHidden(descriptionHasUnsavedChanges)
        .toolbar {
            if descriptionHasUnsavedChanges {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button {
                        showLeaveConfirmation = true
                    } label: {
                        Image(systemName: "chevron.left")
                    }
                }
            }
            ToolbarItem(placement: .confirmationAction) {
                Button("Done") {
                    if descriptionHasUnsavedChanges {
                        showLeaveConfirmation = true
                    } else {
                        onCardUpdated?(viewModel.card)
                        dismiss()
                    }
                }
            }
        }
        .confirmationDialog(
            "Leave without saving?",
            isPresented: $showLeaveConfirmation,
            titleVisibility: .visible
        ) {
            Button("Leave", role: .destructive) {
                descriptionHasUnsavedChanges = false
                onCardUpdated?(viewModel.card)
                dismiss()
            }
            Button("Keep editing", role: .cancel) { }
        } message: {
            Text("The description has changes that haven't been saved.")
        }
        .errorAlert(error: $viewModel.error)
    }

    // MARK: - Tab Bar

    private var tabBar: some View {
        HStack(spacing: 0) {
            ForEach(CardDetailTab.allCases, id: \.self) { tab in
                Button {
                    selectedTab = tab
                    // Load data when tab is selected (like Android)
                    switch tab {
                    case .attachments:
                        viewModel.loadAttachments()
                    case .comments:
                        viewModel.loadComments()
                    case .activity:
                        viewModel.loadActivity()
                    case .details:
                        break
                    }
                } label: {
                    VStack(spacing: 4) {
                        Image(systemName: tab.icon)
                            .font(.system(size: 16))

                        Text(tab.title)
                            .font(.caption2)
                    }
                    .foregroundStyle(selectedTab == tab ? accent : .secondary)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(
                        selectedTab == tab ?
                        accent.opacity(0.1) :
                            Color.clear
                    )
                }
            }
        }
        .padding(.top, 8)
        .background(Color(.systemBackground))
        .overlay(alignment: .bottom) {
            Divider()
        }
    }
}
