import SwiftUI
import ComposeApp

// MARK: - Edit Board Sheet

struct EditBoardSheet: View {
    @Environment(\.dismiss) private var dismiss
    let board: Board
    let onSave: (String) -> Void

    @State private var title: String

    init(board: Board, onSave: @escaping (String) -> Void) {
        self.board = board
        self.onSave = onSave
        self._title = State(initialValue: board.title)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Board Name") {
                    TextField("Enter board name", text: $title)
                }

                Section {
                    HStack(spacing: 12) {
                        Circle()
                            .fill(Color(hex: board.color))
                            .frame(width: 40, height: 40)

                        Text("Board color cannot be changed")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                } header: {
                    Text("Color")
                }
            }
            .navigationTitle("Edit Board")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(title)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }
}
