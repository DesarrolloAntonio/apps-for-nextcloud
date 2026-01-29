import SwiftUI
import ComposeApp

/// Sheet displaying pending sync operations with option to sync all
struct PendingSyncSheet: View {
    let pendingItems: [PendingSyncOperation]
    let onSyncAll: () -> Void
    let onDiscardItem: (PendingSyncOperation) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                if pendingItems.isEmpty {
                    emptyStateView
                } else {
                    pendingItemsList
                }
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Pending Sync")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Close") {
                        dismiss()
                    }
                }

                if !pendingItems.isEmpty {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button {
                            onSyncAll()
                            dismiss()
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: "arrow.triangle.2.circlepath.icloud")
                                Text("Sync All")
                            }
                        }
                    }
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    // MARK: - Empty State

    private var emptyStateView: some View {
        VStack(spacing: 16) {
            Image(systemName: "checkmark.icloud")
                .font(.system(size: 48))
                .foregroundStyle(.green)

            Text("All Synced!")
                .font(.headline)

            Text("No pending operations")
                .font(.subheadline)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    // MARK: - Pending Items List

    private var pendingItemsList: some View {
        List {
            Section {
                ForEach(pendingItems, id: \.id) { item in
                    PendingSyncItemRow(
                        item: item,
                        onDiscard: {
                            onDiscardItem(item)
                        }
                    )
                }
            } header: {
                Text("\(pendingItems.count) items waiting to sync")
                    .textCase(nil)
            } footer: {
                Text("Swipe left to discard an operation without syncing")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        .listStyle(.insetGrouped)
    }
}

// MARK: - Item Row

private struct PendingSyncItemRow: View {
    let item: PendingSyncOperation
    let onDiscard: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            // Icon
            Image(systemName: iconName)
                .font(.title3)
                .foregroundStyle(.white)
                .frame(width: 36, height: 36)
                .background(iconColor)
                .clipShape(RoundedRectangle(cornerRadius: 8))

            // Content
            VStack(alignment: .leading, spacing: 2) {
                Text(item.title)
                    .font(.body)

                Text(item.description_)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
            }

            Spacer()

            // Sync indicator
            Image(systemName: "arrow.triangle.2.circlepath")
                .font(.caption)
                .foregroundStyle(.blue)
        }
        .padding(.vertical, 4)
        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
            Button(role: .destructive) {
                onDiscard()
            } label: {
                Label("Discard", systemImage: "trash")
            }
        }
    }

    private var iconName: String {
        switch item.type {
        case .boardCreate, .stackCreate, .cardCreate, .labelCreate, .commentCreate:
            return "plus"
        case .boardUpdate, .stackUpdate, .cardUpdate, .labelUpdate, .commentUpdate:
            return "pencil"
        case .boardDelete, .stackDelete, .cardDelete, .labelDelete, .commentDelete:
            return "trash"
        case .userAssign:
            return "person.badge.plus"
        case .userUnassign:
            return "person.badge.minus"
        default:
            return "questionmark"
        }
    }

    private var iconColor: Color {
        switch item.type {
        case .boardCreate, .stackCreate, .userAssign:
            return .blue
        case .cardCreate, .labelCreate, .commentCreate:
            return .teal
        case .boardUpdate, .stackUpdate, .cardUpdate, .labelUpdate, .commentUpdate:
            return .orange
        case .boardDelete, .stackDelete, .cardDelete, .labelDelete, .commentDelete, .userUnassign:
            return .red
        default:
            return .gray
        }
    }
}

#Preview {
    PendingSyncSheet(
        pendingItems: [],
        onSyncAll: {},
        onDiscardItem: { _ in }
    )
}
