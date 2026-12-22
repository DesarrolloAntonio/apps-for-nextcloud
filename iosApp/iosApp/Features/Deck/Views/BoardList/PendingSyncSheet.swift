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
                Text(String(localized: """
                    These changes are saved on this device and will go up on the next sync. \
                    Discard one to throw it away instead.
                    """))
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

    @State private var confirmingDiscard = false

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
                Text(item.title.localized)
                    .font(.body)

                Text(item.description_.localized)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
            }

            Spacer()

            // The discard button is visible because the other way to discard, swiping left, is not discoverable.
            //
            // `.borderless` is required: inside a `List`, a `Button` with the default style takes the whole row as
            // its touch area.
            Button(role: .destructive) {
                confirmingDiscard = true
            } label: {
                Image(systemName: "trash")
                    .font(.body)
            }
            .buttonStyle(.borderless)
            .accessibilityLabel("Discard \(item.title.localized)")
        }
        .padding(.vertical, 4)
        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
            Button(role: .destructive) {
                confirmingDiscard = true
            } label: {
                Label("Discard", systemImage: "trash")
            }
        }
        // Discarding throws away a change that only exists on this device and cannot be recovered.
        .confirmationDialog(
            "Discard this change?",
            isPresented: $confirmingDiscard,
            titleVisibility: .visible
        ) {
            Button("Discard", role: .destructive) { onDiscard() }
            Button("Cancel", role: .cancel) { }
        } message: {
            // What happens depends on the kind of change: only what was created offline is lost.
            Text(verbatim: """
                \(item.title.localized) — \(item.description_.localized)

                \(UiText.Of(message: item.type.discardConsequence, args: [], count: nil).localized)
                """)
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
        case .cardClone:
            // Copying a card offline is the typical case in this sheet: without its own entry it would fall into
            // the `default` and show a grey question mark. Same as Android (`CARD_CLONE -> ContentCopy`).
            return "doc.on.doc"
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
        case .cardCreate, .cardClone, .labelCreate, .commentCreate:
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
