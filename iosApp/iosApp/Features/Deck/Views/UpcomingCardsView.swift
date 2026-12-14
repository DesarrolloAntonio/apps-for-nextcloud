import SwiftUI
import ComposeApp

/// View showing upcoming cards organized by due date categories
struct UpcomingCardsView: View {
    @Environment(\.colorScheme) private var colorScheme
    @StateObject private var viewModel = UpcomingCardsViewModelWrapper()
    @State private var selectedCard: (card: Card, boardId: Int32)?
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
        .navigationDestination(item: $selectedCard) { item in
            CardDetailsView(card: item.card, boardId: item.boardId)
        }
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
        .alert("Delete card", isPresented: Binding(
            get: { deletingCard != nil },
            set: { if !$0 { deletingCard = nil } }
        )) {
            Button("Cancel", role: .cancel) { deletingCard = nil }
            Button("Delete", role: .destructive) {
                if let card = deletingCard { viewModel.deleteCard(card) }
                deletingCard = nil
            }
        } message: {
            Text("Delete \"\(deletingCard?.title ?? "")\"? This can't be undone.")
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
                        title: "Overdue",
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
                        title: "Today",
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
                        title: "Tomorrow",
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
                        title: "Next 7 Days",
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
                        title: "Later",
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
                        title: "No Due Date",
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

    /// Builds the ⋯ menu of a card with the actions the web offers.
    ///
    /// *Move/copy card* is missing: it needs a board and stack picker, and **better no entry than one that does
    /// nothing**. It stays as a parity gap.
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
        // Checked against `BoardWorkspaceView`, which already does `assignment.participant.uid`.
        return assigned.contains { $0.participant.uid == me }
    }

    // MARK: - Navigation

    private func navigateToCard(_ card: Card) {
        Task {
            if let boardId = await viewModel.getBoardIdForStack(stackId: card.stackId) {
                selectedCard = (card: card, boardId: boardId)
            }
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
            // The header stops being a solid full-width block of color and becomes the canvas's small label: the
            // color stays on the glyph. Collapsing is kept, which the canvas does not have but the app does, with the
            // chevron on the right.
            Button {
                withAnimation(.easeInOut(duration: 0.3)) {
                    onToggle()
                }
            } label: {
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
    }
}

// MARK: - Upcoming Card Row

/// Actions of the ⋯ menu of an *Upcoming cards* card.
///
/// It is passed whole or not at all: if an action is not implemented, the entry is **not drawn**, instead of
/// being drawn and doing nothing. *Move/copy card* is currently missing; the web has it and it needs a board
/// and stack picker.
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

    /// Actions of the ⋯ menu, the same ones the web offers in this view.
    /// `nil` = no menu, and then the button is not drawn (no controls that do nothing).
    ///
    /// It goes **before** `onTap` on purpose: Swift's trailing closure binds to the LAST parameter, so putting it
    /// after would break the six `UpcomingCardRow(card:) { … }` calls.
    var menu: UpcomingCardMenu? = nil

    /// Separates it from the row above inside the glass group. It goes **before** `onTap` for the same reason
    /// as `menu`: the trailing closure binds to the last parameter.
    var showsTopSeparator: Bool = true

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
                Image(systemName: card.done?.isEmpty == false ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 19))
                    .foregroundStyle(card.done?.isEmpty == false ? s.ok : s.tertiary)

                // Card info
                VStack(alignment: .leading, spacing: 4) {
                    Text(card.title)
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

                if let menu {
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
                } else {
                    MistDisclosure()
                }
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

    /// It used to show "2026-11-20" as is (and VoiceOver read it that way). Now "20 Nov", like Android's short
    /// date; if it cannot be parsed, the string is left as it came.
    private func formatDueDate(_ dateString: String) -> String {
        let iso = ISO8601DateFormatter()
        guard let date = iso.date(from: dateString) else {
            return dateString.count >= 10 ? String(dateString.prefix(10)) : dateString
        }
        return date.formatted(.dateTime.day().month(.abbreviated))
    }
}

// MARK: - Category Enum

enum UpcomingCategory: String, CaseIterable {
    case overdue
    case today
    case tomorrow
    case next7Days
    case later
    case noDueDate
}

// MARK: - Card BoardId Tuple Identifiable

struct CardWithBoardId: Identifiable, Hashable {
    let card: Card
    let boardId: Int32

    var id: Int32 { card.id }

    static func == (lhs: CardWithBoardId, rhs: CardWithBoardId) -> Bool {
        lhs.card.id == rhs.card.id && lhs.boardId == rhs.boardId
    }

    func hash(into hasher: inout Hasher) {
        hasher.combine(card.id)
        hasher.combine(boardId)
    }
}

// MARK: - Optional Binding Helper

extension Binding where Value == (card: Card, boardId: Int32)? {
    init(item: Binding<CardWithBoardId?>) {
        self.init(
            get: { item.wrappedValue.map { ($0.card, $0.boardId) } },
            set: { newValue in
                if let value = newValue {
                    item.wrappedValue = CardWithBoardId(card: value.card, boardId: value.boardId)
                } else {
                    item.wrappedValue = nil
                }
            }
        )
    }
}

extension Optional where Wrapped == (card: Card, boardId: Int32) {
    var asIdentifiable: CardWithBoardId? {
        self.map { CardWithBoardId(card: $0.card, boardId: $0.boardId) }
    }
}

// Fix sheet binding
extension View {
    func sheet(item: Binding<(card: Card, boardId: Int32)?>, @ViewBuilder content: @escaping ((card: Card, boardId: Int32)) -> some View) -> some View {
        let identifiableBinding = Binding<CardWithBoardId?>(
            get: { item.wrappedValue.map { CardWithBoardId(card: $0.card, boardId: $0.boardId) } },
            set: { newValue in
                if let value = newValue {
                    item.wrappedValue = (card: value.card, boardId: value.boardId)
                } else {
                    item.wrappedValue = nil
                }
            }
        )
        return self.sheet(item: identifiableBinding) { cardWithBoard in
            content((card: cardWithBoard.card, boardId: cardWithBoard.boardId))
        }
    }

    func navigationDestination(item: Binding<(card: Card, boardId: Int32)?>, @ViewBuilder destination: @escaping ((card: Card, boardId: Int32)) -> some View) -> some View {
        let identifiableBinding = Binding<CardWithBoardId?>(
            get: { item.wrappedValue.map { CardWithBoardId(card: $0.card, boardId: $0.boardId) } },
            set: { newValue in
                if let value = newValue {
                    item.wrappedValue = (card: value.card, boardId: value.boardId)
                } else {
                    item.wrappedValue = nil
                }
            }
        )
        return self.navigationDestination(item: identifiableBinding) { cardWithBoard in
            destination((card: cardWithBoard.card, boardId: cardWithBoard.boardId))
        }
    }
}

// MARK: - ViewModel Wrapper

@MainActor
class UpcomingCardsViewModelWrapper: ObservableObject {
    @Published private(set) var uiState: UpcomingCardsUiState
    @Published private(set) var expandedSections: Set<UpcomingCategory>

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
    /// The notice of a ⋮ action that failed. Android showed it; iOS did not read it.
    var actionError: String? { uiState.actionError }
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
        self.expandedSections = Set(UpcomingCategory.allCases)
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
    // They are implemented by the shared ViewModel, the same one Android uses: here we only delegate, so the
    // two platforms cannot diverge on WHAT each action does.
    //
    // "Move/copy card" is missing, which the web has: it needs a board and stack picker, and that is a separate
    // sheet. Not offering it is preferred over offering it dead.

    func toggleMarkDone(_ card: Card) { viewModel.toggleMarkDone(card: card) }
    func archiveCard(_ card: Card) { viewModel.archiveCard(card: card) }
    func assignToMe(_ card: Card) { viewModel.assignToMe(card: card) }
    func unassignMyself(_ card: Card) { viewModel.unassignMyself(card: card) }
    func deleteCard(_ card: Card) { viewModel.deleteCard(card: card) }
    func updateCardTitle(_ card: Card, newTitle: String) {
        viewModel.updateCardTitle(card: card, newTitle: newTitle)
    }

    func isExpanded(_ category: UpcomingCategory) -> Bool {
        expandedSections.contains(category)
    }

    func toggleSection(_ category: UpcomingCategory) {
        if expandedSections.contains(category) {
            expandedSections.remove(category)
        } else {
            expandedSections.insert(category)
        }

        // Also toggle in Kotlin ViewModel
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

    func getBoardIdForStack(stackId: Int32) async -> Int32? {
        do {
            let result = try await viewModel.getBoardIdForStack(stackId: stackId)
            return Int32(truncating: result)
        } catch {
            return nil
        }
    }

    deinit {
        uiStateCancellable?.cancel()
    }
}
