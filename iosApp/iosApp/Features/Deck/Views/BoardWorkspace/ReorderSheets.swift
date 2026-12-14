import SwiftUI
import ComposeApp

struct ReorderCardsSheet: View {
    @Environment(\.dismiss) private var dismiss
    let stack: Stack
    /// The complete FINAL order, in a single call. It used to be `(Card, Int32) -> Void` fired once per moved
    /// card, and each one started its own coroutine.
    let onReorder: ([Int32]) -> Void

    @State private var cards: [Card]
    @State private var hasChanges = false

    init(stack: Stack, onReorder: @escaping ([Int32]) -> Void) {
        self.stack = stack
        self.onReorder = onReorder
        _cards = State(initialValue: Array(stack.cards))
    }

    var body: some View {
        NavigationStack {
            List {
                ForEach(cards, id: \.id) { card in
                    HStack {
                        Image(systemName: "line.3.horizontal")
                            .foregroundStyle(.secondary)

                        VStack(alignment: .leading, spacing: 2) {
                            Text(card.title)
                                .font(.body)
                                .lineLimit(2)

                            if card.done?.isEmpty == false {
                                Text("Done")
                                    .font(.caption)
                                    .foregroundStyle(.green)
                            }
                        }

                        Spacer()
                    }
                    .padding(.vertical, 4)
                }
                .onMove { from, to in
                    cards.move(fromOffsets: from, toOffset: to)
                    hasChanges = true
                }
            }
            .environment(\.editMode, .constant(.active))
            .navigationTitle("Reorder Cards")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        saveReorderedCards()
                        dismiss()
                    }
                    .disabled(!hasChanges)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private func saveReorderedCards() {
        // A single call with the final order. Before, one was emitted per moved card and the resulting N
        // coroutines overwrote each other in Room, each one renumbering the whole stack.
        onReorder(cards.map { $0.id })
    }
}

// MARK: - Reorder Stacks Sheet

struct ReorderStacksSheet: View {
    @Environment(\.dismiss) private var dismiss
    let initialStacks: [Stack]
    let onSave: ([Stack]) -> Void

    @State private var stacks: [Stack]
    @State private var hasChanges = false

    init(stacks: [Stack], onSave: @escaping ([Stack]) -> Void) {
        self.initialStacks = stacks
        self.onSave = onSave
        _stacks = State(initialValue: stacks)
    }

    var body: some View {
        NavigationStack {
            List {
                ForEach(stacks, id: \.id) { stack in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(stack.title)
                                .font(.body)

                            Text(countOf(stack.cards.count, "card"))
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }

                        Spacer()
                    }
                    .padding(.vertical, 4)
                }
                .onMove { from, to in
                    stacks.move(fromOffsets: from, toOffset: to)
                    hasChanges = true
                }
            }
            .environment(\.editMode, .constant(.active))
            .navigationTitle("Reorder lists")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(stacks)
                        dismiss()
                    }
                    .disabled(!hasChanges)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}
