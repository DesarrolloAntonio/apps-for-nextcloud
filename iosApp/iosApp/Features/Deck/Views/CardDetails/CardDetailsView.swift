import SwiftUI
import UIKit
import ComposeApp

struct CardDetailsView: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.dismiss) private var dismiss
    @StateObject private var viewModel: CardDetailsViewModelWrapper
    /// What is half written. It lives here and not in its tab, which is torn down when another one is opened.
    @StateObject private var descriptionDraft = DescriptionDraft()
    @State private var selectedTab: CardDetailTab = .details
    @State private var showLeaveConfirmation = false

    /// The card has to be of the board open in `BoardContentViewModel`: every change goes through it.
    init(card: Card) {
        _viewModel = StateObject(wrappedValue: CardDetailsViewModelWrapper(card: card))
    }

    /// A description is half written: "back" and "Done" have to warn before throwing it away.
    private var descriptionHasUnsavedChanges: Bool {
        descriptionDraft.isDirty(comparedTo: viewModel.card.description_ ?? "")
    }

    var body: some View {
        ZStack {
            MistBackground()

            VStack(spacing: 0) {
            // Link preview, if the card came from a link. It goes above the tabs, which is where the
            // web puts it. The margins go INSIDE the component: put here, a card without a link
            // would still take the gap.
            CardLinkPreview(card: viewModel.card)

            tabBar

            // Tab content without swipe gesture
            Group {
                switch selectedTab {
                case .details:
                    DetailsTab(
                        card: viewModel.card,
                        stackTitle: viewModel.stackTitle,
                        canEdit: viewModel.canEdit,
                        descriptionDraft: descriptionDraft,
                        availableLabels: viewModel.availableLabels,
                        availableUsers: viewModel.availableUsers,
                        onTitleChange: { viewModel.updateTitle($0) },
                        onMarkAsDone: { viewModel.toggleDone() },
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
                        isLoading: viewModel.isLoadingAttachments,
                        loadFailed: viewModel.attachmentsLoadFailed,
                        onDelete: viewModel.canEdit ? { viewModel.deleteAttachment($0) } : nil
                    )
                case .comments:
                    CommentsTab(
                        comments: viewModel.comments,
                        isLoading: viewModel.isLoadingComments,
                        loadFailed: viewModel.commentsLoadFailed,
                        newCommentText: $viewModel.newCommentText,
                        onAddComment: { viewModel.addComment() }
                    )
                case .activity:
                    ActivityTab(
                        activities: viewModel.activities,
                        isLoading: viewModel.isLoadingActivity,
                        loadFailed: viewModel.activityLoadFailed
                    )
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        // A label, not an editor: the link is resolved here, as the web does in the dialog header.
        // The title edit field (inside the tab) uses the raw `card.title`: if the resolved title
        // were edited, saving it would overwrite the URL.
        .navigationTitle(CardReferenceKt.displayTitleOf(card: viewModel.card))
        .navigationBarTitleDisplayMode(.inline)
        // The system "back" is only replaced WHEN there is something to lose; the rest of the time
        // navigation stays exactly as it was.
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
            if viewModel.canEdit {
                ToolbarItem(placement: .navigationBarTrailing) {
                    overflowMenu
                }
            }
            ToolbarItem(placement: .confirmationAction) {
                Button("Done") {
                    if descriptionHasUnsavedChanges {
                        showLeaveConfirmation = true
                    } else {
                        finish()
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
                descriptionDraft.stop(restoring: viewModel.card.description_ ?? "")
                finish()
            }
            Button("Keep editing", role: .cancel) { }
        } message: {
            Text("The description has changes that haven't been saved.")
        }
        .errorAlert(viewModel.error) { viewModel.dismissError() }
    }

    /// Leaves the screen.
    ///
    /// The keyboard is dismissed first and only then do we leave: the title field saves when it
    /// loses focus, and if the view is torn down in the same cycle the change is lost on the way.
    private func finish() {
        UIApplication.shared.sendAction(
            #selector(UIResponder.resignFirstResponder),
            to: nil,
            from: nil,
            for: nil
        )
        DispatchQueue.main.async { dismiss() }
    }

    // MARK: - ⋯ menu

    /// Archiving is a rare action: its place is the bar menu, not the content.
    private var overflowMenu: some View {
        Menu {
            if viewModel.card.archived {
                Button {
                    viewModel.unarchiveCard()
                } label: {
                    SwiftUI.Label("Unarchive card", systemImage: "tray.and.arrow.up")
                }
            } else {
                Button {
                    viewModel.archiveCard()
                } label: {
                    SwiftUI.Label("Archive card", systemImage: "archivebox")
                }
            }
        } label: {
            Image(systemName: "ellipsis.circle")
        }
    }

    // MARK: - Tab Bar

    /// How many files and comments there are, **without having to open the tab**. The card itself
    /// carries the number (`attachmentCount` / `commentsCount`); if the tab has already loaded,
    /// the loaded value wins, as it is the freshest.
    private func badgeCount(for tab: CardDetailTab) -> Int {
        switch tab {
        case .attachments:
            return viewModel.attachmentsLoaded
                ? viewModel.attachments.count
                : (viewModel.card.attachmentCount?.intValue ?? 0)
        case .comments:
            return viewModel.commentsLoaded
                ? viewModel.comments.count
                : Int(viewModel.card.commentsCount)
        default:
            return 0
        }
    }

    private var tabBar: some View {
        // Segmented control with the file and comment counters.
        MistSegmented(
            items: CardDetailTab.allCases,
            selection: Binding(
                get: { selectedTab },
                set: { tab in
                    selectedTab = tab
                    // Load data when tab is selected (like Android)
                    switch tab {
                    case .attachments: viewModel.loadAttachments()
                    case .comments: viewModel.loadComments()
                    case .activity: viewModel.loadActivity()
                    case .details: break
                    }
                }
            ),
            title: { $0.title },
            badge: { badgeCount(for: $0) },
            tint: accent
        )
        .padding(.horizontal, MistScheme.pad)
        .padding(.top, 10)
        .padding(.bottom, 14)
    }
}
