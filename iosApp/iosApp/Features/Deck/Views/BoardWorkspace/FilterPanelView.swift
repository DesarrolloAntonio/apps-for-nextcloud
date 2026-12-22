import SwiftUI
import ComposeApp

struct FilterPanelView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var viewModel: BoardWorkspaceViewModelWrapper

    var body: some View {
        NavigationStack {
            List {
                // Status filter
                Section("Status") {
                    ForEach(CardFilterStatusOption.allCases, id: \.self) { status in
                        Button {
                            viewModel.setStatusFilter(status)
                        } label: {
                            HStack {
                                Text(status.displayName)
                                    .foregroundStyle(.primary)
                                Spacer()
                                if viewModel.filterByStatus == status {
                                    Image(systemName: "checkmark")
                                        .foregroundStyle(.tint)
                                }
                            }
                        }
                    }
                }

                // Labels filter (if board has labels)
                if !viewModel.availableLabels.isEmpty {
                    Section("Labels") {
                        ForEach(viewModel.availableLabels, id: \.id) { label in
                            Button {
                                viewModel.toggleTagFilter(label)
                            } label: {
                                HStack {
                                    Circle()
                                        .fill(Color(hex: label.color))
                                        .frame(width: 12, height: 12)
                                    Text(label.title)
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    if viewModel.filterByTags.contains(where: { $0.id == label.id }) {
                                        Image(systemName: "checkmark")
                                            .foregroundStyle(.tint)
                                    }
                                }
                            }
                        }
                    }
                }

                // Clear filters
                if viewModel.hasActiveFilters {
                    Section {
                        Button(role: .destructive) {
                            viewModel.clearAllFilters()
                        } label: {
                            HStack {
                                Spacer()
                                Text("Clear All Filters")
                                Spacer()
                            }
                        }
                    }
                }
            }
            .navigationTitle("Filters")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

enum CardFilterStatusOption: String, CaseIterable {
    case all = "ALL"
    case active = "ACTIVE"
    case completed = "COMPLETED"
    case archived = "ARCHIVED"

    var displayName: String {
        switch self {
        case .all: return String(localized: "All Cards")
        case .active: return String(localized: "Active")
        case .completed: return String(localized: "cards.completed", defaultValue: "Completed")
        case .archived: return String(localized: "cards.archived", defaultValue: "Archived")
        }
    }
}
