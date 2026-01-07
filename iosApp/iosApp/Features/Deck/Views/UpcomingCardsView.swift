import SwiftUI
import ComposeApp

/// View showing upcoming cards organized by due date categories
struct UpcomingCardsView: View {
    @StateObject private var viewModel = UpcomingCardsViewModelWrapper()
    @State private var selectedCard: (card: Card, boardId: Int32)?

    var body: some View {
        ZStack {
            // Background
            backgroundGradient

            if viewModel.isLoading {
                loadingView
            } else if viewModel.isEmpty {
                emptyStateView
            } else {
                cardsList
            }
        }
        .navigationTitle("Upcoming Cards")
        .navigationBarTitleDisplayMode(.large)
        .navigationDestination(item: $selectedCard) { item in
            CardDetailsView(card: item.card, boardId: item.boardId)
        }
    }

    // MARK: - Background

    private var backgroundGradient: some View {
        LinearGradient(
            colors: [
                Color(hex: "F3F6FF"),
                Color(hex: "E8EDFF").opacity(0.5),
                Color.white
            ],
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
    }

    // MARK: - Cards List

    private var cardsList: some View {
        ScrollView {
            LazyVStack(spacing: 12) {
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
                        ForEach(viewModel.overdueCards, id: \.id) { card in
                            UpcomingCardRow(card: card) {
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
                        ForEach(viewModel.todayCards, id: \.id) { card in
                            UpcomingCardRow(card: card) {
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
                        ForEach(viewModel.tomorrowCards, id: \.id) { card in
                            UpcomingCardRow(card: card) {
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
                        ForEach(viewModel.next7DaysCards, id: \.id) { card in
                            UpcomingCardRow(card: card) {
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
                        ForEach(viewModel.laterCards, id: \.id) { card in
                            UpcomingCardRow(card: card) {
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
                        ForEach(viewModel.noDueDateCards, id: \.id) { card in
                            UpcomingCardRow(card: card) {
                                navigateToCard(card)
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
        }
    }

    // MARK: - Loading & Empty States

    private var loadingView: some View {
        VStack(spacing: 16) {
            ProgressView()
                .scaleEffect(1.2)
            Text("Loading upcoming cards...")
                .foregroundStyle(.secondary)
        }
    }

    private var emptyStateView: some View {
        ContentUnavailableView {
            Label("No Upcoming Cards", systemImage: "calendar")
        } description: {
            Text("You don't have any cards with due dates.\nAdd due dates to your cards to see them here.")
        }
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

    var body: some View {
        VStack(spacing: 8) {
            // Header
            Button {
                withAnimation(.easeInOut(duration: 0.3)) {
                    onToggle()
                }
            } label: {
                HStack(spacing: 12) {
                    Image(systemName: isExpanded ? "chevron.down" : "chevron.right")
                        .font(.subheadline)
                        .foregroundStyle(.white)
                        .rotationEffect(.degrees(isExpanded ? 0 : 0))

                    Image(systemName: icon)
                        .foregroundStyle(.white)

                    Text(title)
                        .font(.headline)
                        .foregroundStyle(.white)

                    Text("\(count)")
                        .font(.caption)
                        .fontWeight(.semibold)
                        .foregroundStyle(.white.opacity(0.8))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Capsule().fill(.white.opacity(0.2)))

                    Spacer()
                }
                .padding(16)
                .background(
                    RoundedRectangle(cornerRadius: 16)
                        .fill(color)
                )
            }
            .buttonStyle(.plain)

            // Content
            if isExpanded {
                content()
                    .transition(.opacity.combined(with: .move(edge: .top)))
            }
        }
    }
}

// MARK: - Upcoming Card Row

struct UpcomingCardRow: View {
    let card: Card
    let onTap: () -> Void

    var body: some View {
        Button {
            onTap()
        } label: {
            HStack(spacing: 12) {
                // Done indicator
                Image(systemName: card.done?.isEmpty == false ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(card.done?.isEmpty == false ? .green : .secondary)

                // Card info
                VStack(alignment: .leading, spacing: 4) {
                    Text(card.title)
                        .font(.subheadline)
                        .fontWeight(.medium)
                        .foregroundStyle(.primary)
                        .lineLimit(1)

                    // Labels
                    if let labels = card.labels, !labels.isEmpty {
                        HStack(spacing: 4) {
                            ForEach(Array(labels.prefix(3)), id: \.id) { label in
                                Circle()
                                    .fill(Color(hex: label.color))
                                    .frame(width: 8, height: 8)
                            }
                            if labels.count > 3 {
                                Text("+\(labels.count - 3)")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }

                Spacer()

                // Due date badge
                if let dueDate = card.duedate {
                    Text(formatDueDate(dueDate))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }

                Image(systemName: "chevron.right")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .padding(12)
            .background(
                RoundedRectangle(cornerRadius: 12)
                    .fill(Color(.systemBackground))
            )
        }
        .buttonStyle(.plain)
    }

    private func formatDueDate(_ dateString: String) -> String {
        if dateString.count >= 10 {
            return String(dateString.prefix(10))
        }
        return dateString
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
            expandedSections: Set()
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
