import SwiftUI
import ComposeApp

// MARK: - Clone Board Options (Swift wrapper)

struct SwiftCloneBoardOptions {
    var cloneCards: Bool = true
    var cloneAssignments: Bool = true
    var cloneLabels: Bool = true
    var cloneDueDates: Bool = true
    var includeArchivedCards: Bool = false
    var moveAllCardsToFirstStack: Bool = false

    /// Convert to Kotlin CloneBoardOptions
    func toKotlin() -> CloneBoardOptions {
        CloneBoardOptions(
            cloneCards: cloneCards,
            cloneAssignments: cloneAssignments,
            cloneLabels: cloneLabels,
            cloneDueDates: cloneDueDates,
            includeArchivedCards: includeArchivedCards,
            moveAllCardsToFirstStack: moveAllCardsToFirstStack
        )
    }
}

// MARK: - Clone Board Sheet

struct CloneBoardSheet: View {
    @Environment(\.dismiss) private var dismiss
    let board: Board
    let onClone: (SwiftCloneBoardOptions) -> Void

    @State private var options = SwiftCloneBoardOptions()

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    HStack(spacing: 12) {
                        Image(systemName: "rectangle.split.3x3.fill")
                            .font(.title2)
                            .foregroundStyle(Color(hex: board.color))
                            .frame(width: 32)

                        VStack(alignment: .leading, spacing: 2) {
                            Text("Clone \"\(board.title)\"")
                                .font(.headline)
                            Text("Create a copy of this board")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 4)
                }

                Section("Clone Options") {
                    Toggle("Clone cards", isOn: $options.cloneCards)
                    Toggle("Clone assignments", isOn: $options.cloneAssignments)
                        .disabled(!options.cloneCards)
                    Toggle("Clone labels", isOn: $options.cloneLabels)
                        .disabled(!options.cloneCards)
                    Toggle("Clone due dates", isOn: $options.cloneDueDates)
                        .disabled(!options.cloneCards)
                }

                Section("Card Options") {
                    Toggle("Move cards to first stack", isOn: $options.moveAllCardsToFirstStack)
                        .disabled(!options.cloneCards)
                    Toggle("Include archived cards", isOn: $options.includeArchivedCards)
                        .disabled(!options.cloneCards)
                }
            }
            .navigationTitle("Clone Board")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Clone") {
                        onClone(options)
                        dismiss()
                    }
                }
            }
        }
    }
}
