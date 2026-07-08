import SwiftUI
import ComposeApp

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
            tabBar

            // Tab content without swipe gesture
            Group {
                switch selectedTab {
                case .details:
                    DetailsTab(
                        card: viewModel.card,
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
                    .foregroundStyle(selectedTab == tab ? Color.nextcloudBlue : .secondary)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(
                        selectedTab == tab ?
                        Color.nextcloudBlue.opacity(0.1) :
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
