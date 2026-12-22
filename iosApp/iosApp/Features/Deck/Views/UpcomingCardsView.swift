import SwiftUI
import ComposeApp

/// View showing upcoming cards organized by due date categories
struct UpcomingCardsView: View {
    @StateObject private var viewModel = UpcomingCardsViewModelWrapper()
    @Binding var selectedCard: Card?
    // The two menu actions that need a confirmation or text.
    @State private var editingCard: Card?
    @State private var editedTitle: String = ""
    @State private var deletingCard: Card?

    var body: some View {
        ZStack {
            MistBackground(spansSplitView: true)

            if viewModel.isLoading {
                loadingView
            } else if viewModel.isEmpty {
                emptyStateView
            } else {
                cardsList
            }
        }
        .overlay(alignment: .top) {
            if viewModel.isFetchingBoards && !viewModel.isLoading {
                ProgressView()
                    .progressViewStyle(.linear)
                    .accessibilityLabel("Loading more boards")
            }
        }
        .onAppear { viewModel.refresh() }
        .alert("Couldn't do that", isPresented: Binding(
            get: { viewModel.actionError != nil },
            set: { if !$0 { viewModel.clearActionError() } }
        )) {
            Button("OK", role: .cancel) { viewModel.clearActionError() }
        } message: {
            Text(viewModel.actionError ?? "")
        }
        .navigationTitle("Upcoming Cards")
        .navigationBarTitleDisplayMode(.large)
        .alert("Edit title", isPresented: Binding(
            get: { editingCard != nil },
            set: { if !$0 { editingCard = nil } }
        )) {
            TextField("Title", text: $editedTitle)
                .accessibilityIdentifier("deck_card_edit_title_field")
            Button("Cancel", role: .cancel) { editingCard = nil }
            Button("Save") {
                if let card = editingCard, !editedTitle.trimmingCharacters(in: .whitespaces).isEmpty {
                    viewModel.updateCardTitle(card, newTitle: editedTitle)
                }
                editingCard = nil
            }
        }
        .deleteConfirmation(String(localized: "Delete card"), item: $deletingCard) { card in
            String(localized: "Delete \"\(card.title)\"? This can't be undone.")
        } onDelete: { card in
            viewModel.deleteCard(card)
        }
    }

    // MARK: - Cards List

    private var cardsList: some View {
        cardsScroll
            .refreshable { viewModel.refresh() }
    }

    private var cardsScroll: some View {
        ScrollView {
            LazyVStack(spacing: 26) {
                // Overdue section
                if !viewModel.overdueCards.isEmpty {
                    CollapsibleSection(
                        title: String(localized: "Overdue"),
                        count: viewModel.overdueCards.count,
                        color: .red,
                        icon: "exclamationmark.circle.fill",
                        isExpanded: viewModel.isExpanded(.overdue),
                        onToggle: { viewModel.toggleSection(.overdue) }
                    ) {
                        ForEach(Array(viewModel.overdueCards.enumerated()), id: \.element.id) { index, card in
                            UpcomingCardRow(card: card, menu: menu(for: card),
                                            showsTopSeparator: index > 0) {
                                navigateToCard(card)
                            }
                        }
                    }
                }

                // Today section
                if !viewModel.todayCards.isEmpty {
                    CollapsibleSection(
                        title: String(localized: "Today"),
                        count: viewModel.todayCards.count,
                        color: .orange,
                        icon: "sun.max.fill",
                        isExpanded: viewModel.isExpanded(.today),
                        onToggle: { viewModel.toggleSection(.today) }
                    ) {
                        ForEach(Array(viewModel.todayCards.enumerated()), id: \.element.id) { index, card in
                            UpcomingCardRow(card: card, menu: menu(for: card),
                                            showsTopSeparator: index > 0) {
                                navigateToCard(card)
                            }
                        }
                    }
                }

                // Tomorrow section
                if !viewModel.tomorrowCards.isEmpty {
                    CollapsibleSection(
                        title: String(localized: "Tomorrow"),
                        count: viewModel.tomorrowCards.count,
                        color: Color(hex: "FFB300"),
                        icon: "sunrise.fill",
                        isExpanded: viewModel.isExpanded(.tomorrow),
                        onToggle: { viewModel.toggleSection(.tomorrow) }
                    ) {
                        ForEach(Array(viewModel.tomorrowCards.enumerated()), id: \.element.id) { index, card in
                            UpcomingCardRow(card: card, menu: menu(for: card),
                                            showsTopSeparator: index > 0) {
                                navigateToCard(card)
                            }
                        }
                    }
                }

                // Next 7 days section
                if !viewModel.next7DaysCards.isEmpty {
                    CollapsibleSection(
                        title: String(localized: "Next 7 Days"),
                        count: viewModel.next7DaysCards.count,
                        color: .blue,
                        icon: "calendar",
                        isExpanded: viewModel.isExpanded(.next7Days),
                        onToggle: { viewModel.toggleSection(.next7Days) }
                    ) {
                        ForEach(Array(viewModel.next7DaysCards.enumerated()), id: \.element.id) { index, card in
                            UpcomingCardRow(card: card, menu: menu(for: card),
                                            showsTopSeparator: index > 0) {
                                navigateToCard(card)
                            }
                        }
                    }
                }

                // Later section
                if !viewModel.laterCards.isEmpty {
                    CollapsibleSection(
                        title: String(localized: "Later"),
                        count: viewModel.laterCards.count,
                        color: .gray,
                        icon: "calendar.badge.clock",
                        isExpanded: viewModel.isExpanded(.later),
                        onToggle: { viewModel.toggleSection(.later) }
                    ) {
                        ForEach(Array(viewModel.laterCards.enumerated()), id: \.element.id) { index, card in
                            UpcomingCardRow(card: card, menu: menu(for: card),
                                            showsTopSeparator: index > 0) {
                                navigateToCard(card)
                            }
                        }
                    }
                }

                // No due date section
                if !viewModel.noDueDateCards.isEmpty {
                    CollapsibleSection(
                        title: String(localized: "No Due Date"),
                        count: viewModel.noDueDateCards.count,
                        color: Color(.systemGray3),
                        icon: "calendar.badge.minus",
                        isExpanded: viewModel.isExpanded(.noDueDate),
                        onToggle: { viewModel.toggleSection(.noDueDate) }
                    ) {
                        ForEach(Array(viewModel.noDueDateCards.enumerated()), id: \.element.id) { index, card in
                            UpcomingCardRow(card: card, menu: menu(for: card),
                                            showsTopSeparator: index > 0) {
                                navigateToCard(card)
                            }
                        }
                    }
                }
            }
            .padding(.top, 8)
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
    }

    // MARK: - Loading & Empty States

    private var loadingView: some View {
        AppLoadingView(message: AppStrings.loadingCards)
    }

    private var emptyStateView: some View {
        AppEmptyStateView.noUpcomingCards()
    }

    // MARK: - Card menu

    /// Builds the ⋯ menu of a card with the actions the web offers, except *Move/copy card*. See
    /// `UpcomingCardMenu`.
    private func menu(for card: Card) -> UpcomingCardMenu {
        UpcomingCardMenu(
            isAssignedToMe: isAssignedToMe(card),
            onDetails: { navigateToCard(card) },
            onEditTitle: {
                editingCard = card
                editedTitle = card.title
            },
            onAssignToMe: { viewModel.assignToMe(card) },
            onUnassignMyself: { viewModel.unassignMyself(card) },
            onToggleMarkDone: { viewModel.toggleMarkDone(card) },
            onArchive: { viewModel.archiveCard(card) },
            onDelete: { deletingCard = card }
        )
    }

    /// The session user is among the card's assigned users.
    private func isAssignedToMe(_ card: Card) -> Bool {
        let me = KoinIOSHelperKt.koinHelper.getSessionInfo().username
        guard !me.isEmpty, let assigned = card.assignedUsers else { return false }
        // `participant` is non-null in Kotlin, so in Swift it is NOT optional: a `?.` here does not compile.
        return assigned.contains { $0.participant.uid == me }
    }

    // MARK: - Navigation

    private func navigateToCard(_ card: Card) {
        Task {
            if await viewModel.openBoard(of: card) { selectedCard = card }
        }
    }
}

// MARK: - Collapsible Section

struct CollapsibleSection<Content: View>: View {
    let title: String
    let count: Int
    let color: Color
    let icon: String
    let isExpanded: Bool
    let onToggle: () -> Void
    @ViewBuilder let content: () -> Content

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        return VStack(spacing: 0) {
            // A small label with the section color only on the glyph. Tapping it collapses the section.
            Button(action: onToggle) {
                HStack(spacing: 7) {
                    Image(systemName: icon)
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(color)
                    Text(title.uppercased())
                        .font(.system(size: 11, weight: .semibold))
                        .tracking(0.7)
                        .foregroundStyle(s.secondary)

                    Spacer(minLength: 8)

                    Text("\(count)")
                        .font(.system(size: 13))
                        .foregroundStyle(s.tertiary)
                    Image(systemName: isExpanded ? "chevron.down" : "chevron.right")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(s.tertiary)
                }
                .padding(.horizontal, MistScheme.pad + 8)
                .padding(.bottom, 8)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            // Content
            if isExpanded {
                MistGroup { content() }
                    .transition(.opacity.combined(with: .move(edge: .top)))
            }
        }
        // On the value and not with `withAnimation` around the tap: the state comes back from Kotlin a moment later.
        .animation(.easeInOut(duration: 0.3), value: isExpanded)
    }
}

// MARK: - Upcoming Card Row

/// Actions of the ⋯ menu of an *Upcoming cards* card.
///
/// An action that is not implemented gets no entry, instead of an entry that does nothing. *Move/copy card*,
/// which the web has, is missing because it needs a board and stack picker.
struct UpcomingCardMenu {
    let isAssignedToMe: Bool
    let onDetails: () -> Void
    let onEditTitle: () -> Void
    let onAssignToMe: () -> Void
    let onUnassignMyself: () -> Void
    let onToggleMarkDone: () -> Void
    let onArchive: () -> Void
    let onDelete: () -> Void
}

struct UpcomingCardRow: View {
    let card: Card

    /// Actions of the ⋯ menu.
    let menu: UpcomingCardMenu

    /// Separates it from the row above inside the glass group.
    let showsTopSeparator: Bool

    let onTap: () -> Void

    private var isDone: Bool { card.done?.isEmpty == false }

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        return Button {
            onTap()
        } label: {
            HStack(spacing: 13) {
                // Done indicator
                Image(systemName: isDone ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 19))
                    .foregroundStyle(isDone ? s.ok : s.tertiary)

                // Card info
                VStack(alignment: .leading, spacing: 4) {
                    // Like on the board: a card that is only a link shows the title of its page.
                    Text(CardReferenceKt.displayTitleOf(card: card))
                        .font(.system(size: 17, weight: .medium))
                        .foregroundStyle(s.label)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)

                    // Labels
                    if let labels = card.labels, !labels.isEmpty {
                        HStack(spacing: 5) {
                            ForEach(Array(labels.prefix(3)), id: \.id) { label in
                                Circle()
                                    .fill(Color(hex: label.color))
                                    .frame(width: 9, height: 9)
                            }
                            if labels.count > 3 {
                                Text("+\(labels.count - 3)")
                                    .font(.system(size: 12))
                                    .foregroundStyle(s.secondary)
                            }
                        }
                    }
                }

                Spacer(minLength: 8)

                // Due date badge
                if let dueDate = card.duedate {
                    Text(formatDueDate(dueDate))
                        .font(.system(size: 13))
                        .foregroundStyle(s.secondary)
                        .fixedSize()
                }

                Menu {
                    Button { menu.onDetails() } label: { Label("Card details", systemImage: "list.bullet.rectangle") }
                    Button { menu.onEditTitle() } label: { Label("Edit title", systemImage: "pencil") }
                    if menu.isAssignedToMe {
                        Button { menu.onUnassignMyself() } label: { Label("Unassign myself", systemImage: "person.slash") }
                    } else {
                        Button { menu.onAssignToMe() } label: { Label("Assign to me", systemImage: "person") }
                    }
                    Button { menu.onToggleMarkDone() } label: {
                        Label(isDone ? "Mark as undone" : "Mark as done", systemImage: "checkmark.circle")
                    }
                    Divider()
                    Button { menu.onArchive() } label: { Label("Archive card", systemImage: "archivebox") }
                    Button(role: .destructive) { menu.onDelete() } label: {
                        Label("Delete card", systemImage: "trash")
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.body)
                        .foregroundStyle(.secondary)
                        .frame(width: 28, height: 28)
                        .contentShape(Rectangle())
                }
                .accessibilityIdentifier("deck_card_menu")
            }
            .padding(.leading, 18)
            .padding(.trailing, 14)
            .padding(.vertical, 12)
            .frame(minHeight: 56)
            // No card of its own: the row goes inside its section's `MistGroup`.
            .contentShape(Rectangle())
            .overlay(alignment: .top) {
                if showsTopSeparator {
                    Rectangle()
                        .fill(s.separator)
                        .frame(height: 0.5)
                        .padding(.leading, 50)
                }
            }
        }
        .buttonStyle(.plain)
    }

    /// "20 Nov", like Android's short date; if it cannot be parsed, only the date part of the string is kept.
    private func formatDueDate(_ dateString: String) -> String {
        guard let date = DateUtils.parseISO8601(dateString) else {
            return dateString.count >= 10 ? String(dateString.prefix(10)) : dateString
        }
        return date.formatted(.dateTime.day().month(.abbreviated))
    }
}

// MARK: - Category Enum

enum UpcomingCategory {
    case overdue
    case today
    case tomorrow
    case next7Days
    case later
    case noDueDate
}

// MARK: - ViewModel Wrapper

@MainActor
class UpcomingCardsViewModelWrapper: ObservableObject {
    @Published private(set) var uiState: UpcomingCardsUiState

    private let viewModel: UpcomingCardsViewModel
    private var uiStateCancellable: Cancellable?

    var overdueCards: [Card] { Array(uiState.overdueCards) }
    var todayCards: [Card] { Array(uiState.todayCards) }
    var tomorrowCards: [Card] { Array(uiState.tomorrowCards) }
    var next7DaysCards: [Card] { Array(uiState.next7DaysCards) }
    var laterCards: [Card] { Array(uiState.laterCards) }
    var noDueDateCards: [Card] { Array(uiState.noDueDateCards) }
    var isLoading: Bool { uiState.isLoading }
    /// Boards are still being fetched; the list may grow.
    var isFetchingBoards: Bool { uiState.isFetchingBoards }
    /// The notice of a ⋮ action that failed.
    var actionError: String? { uiState.actionError?.localized }
    func clearActionError() { viewModel.clearActionError() }
    /// Fetch the boards again (the ViewModel lives as long as the app).
    func refresh() { viewModel.refresh() }

    var isEmpty: Bool {
        overdueCards.isEmpty &&
        todayCards.isEmpty &&
        tomorrowCards.isEmpty &&
        next7DaysCards.isEmpty &&
        laterCards.isEmpty &&
        noDueDateCards.isEmpty
    }

    init() {
        self.uiState = UpcomingCardsUiState(
            overdueCards: [],
            todayCards: [],
            tomorrowCards: [],
            next7DaysCards: [],
            laterCards: [],
            noDueDateCards: [],
            isLoading: true,
            expandedSections: Set(),
            actionError: nil,
            isFetchingBoards: false
        )
        self.viewModel = KoinHelper.shared.getUpcomingCardsViewModel()
        observeState()
    }

    private func observeState() {
        let wrapper = KoinIOSHelperKt.koinHelper.observeUpcomingCardsUiState()
        uiStateCancellable = wrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.uiState = state
            }
        }
    }

    // MARK: - Card menu actions
    //
    // They are implemented by the shared ViewModel, the same one Android uses, so the two platforms cannot
    // diverge on WHAT each action does.

    func toggleMarkDone(_ card: Card) { viewModel.toggleMarkDone(card: card) }
    func archiveCard(_ card: Card) { viewModel.archiveCard(card: card) }
    func assignToMe(_ card: Card) { viewModel.assignToMe(card: card) }
    func unassignMyself(_ card: Card) { viewModel.unassignMyself(card: card) }
    func deleteCard(_ card: Card) { viewModel.deleteCard(card: card) }
    func updateCardTitle(_ card: Card, newTitle: String) {
        viewModel.updateCardTitle(card: card, newTitle: newTitle)
    }

    // Which sections are open is kept by the ViewModel, which remembers it between launches.

    func isExpanded(_ category: UpcomingCategory) -> Bool {
        switch category {
        case .overdue: return uiState.expandedSections.contains(.overdue)
        case .today: return uiState.expandedSections.contains(.today)
        case .tomorrow: return uiState.expandedSections.contains(.tomorrow)
        case .next7Days: return uiState.expandedSections.contains(.next7Days)
        case .later: return uiState.expandedSections.contains(.later)
        case .noDueDate: return uiState.expandedSections.contains(.noDueDate)
        }
    }

    func toggleSection(_ category: UpcomingCategory) {
        switch category {
        case .overdue:
            viewModel.toggleSection(category: .overdue)
        case .today:
            viewModel.toggleSection(category: .today)
        case .tomorrow:
            viewModel.toggleSection(category: .tomorrow)
        case .next7Days:
            viewModel.toggleSection(category: .next7Days)
        case .later:
            viewModel.toggleSection(category: .later)
        case .noDueDate:
            viewModel.toggleSection(category: .noDueDate)
        }
    }

    /// Opens the board of `card` in `BoardContentViewModel`, where the card detail does all its work: without an open
    /// board its changes are dropped, and with another one they would go to that board. `false` = board not found.
    func openBoard(of card: Card) async -> Bool {
        guard let boardId = try? await viewModel.findBoardIdOfStack(stackId: card.stackId) else { return false }
        KoinHelper.shared.getBoardContentViewModel().loadBoard(boardId: boardId.int32Value)
        return true
    }

    deinit {
        uiStateCancellable?.cancel()
    }
}
