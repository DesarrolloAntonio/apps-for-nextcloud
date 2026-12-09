import SwiftUI
import ComposeApp

struct ReorderCardsSheet: View {
    @Environment(\.dismiss) private var dismiss
    let stack: Stack
    /// IOS-7: el orden FINAL completo, en una sola llamada. Antes era `(Card, Int32) -> Void`
    /// disparado una vez por carta movida, y cada una abría su propia corrutina.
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
        // IOS-7: una sola llamada con el orden final. Antes se emitía una por carta movida y las
        // N corrutinas resultantes se pisaban en Room, cada una re-numerando el stack entero.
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
