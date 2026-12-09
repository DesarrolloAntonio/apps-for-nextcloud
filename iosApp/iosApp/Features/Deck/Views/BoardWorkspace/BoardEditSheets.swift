import SwiftUI
import ComposeApp

struct AddStackSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var title = ""

    let onCreate: (String) -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section("List name") {
                    TextField("Enter list name", text: $title)
                }
            }
            .navigationTitle("New list")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Create") {
                        onCreate(title)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

// MARK: - Add Card Sheet

struct AddCardSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var title = ""
    @State private var description = ""

    let onCreate: (String, String) -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section("Card Title") {
                    TextField("Enter card title", text: $title)
                        .onChange(of: title) { _, newValue in
                            if newValue.count > 255 {
                                title = String(newValue.prefix(255))
                            }
                        }
                    Text("\(title.count)/255")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                }

                Section("Description (Optional)") {
                    TextEditor(text: $description)
                        .frame(minHeight: 100)
                }
            }
            .navigationTitle("New Card")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Create") {
                        onCreate(title, description)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

// MARK: - Edit Card Title Sheet

struct EditCardTitleSheet: View {
    @Environment(\.dismiss) private var dismiss
    let card: Card
    let onSave: (String) -> Void

    @State private var title: String

    init(card: Card, onSave: @escaping (String) -> Void) {
        self.card = card
        self.onSave = onSave
        _title = State(initialValue: card.title)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Card Title") {
                    TextField("Enter card title", text: $title)
                        .onChange(of: title) { _, newValue in
                            if newValue.count > 255 {
                                title = String(newValue.prefix(255))
                            }
                        }
                    Text("\(title.count)/255")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                }
            }
            .navigationTitle("Edit Card")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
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
        .presentationDetents([.medium])
    }
}

// MARK: - Rename Stack Sheet

struct RenameStackSheet: View {
    @Environment(\.dismiss) private var dismiss
    let stack: Stack
    let onSave: (String) -> Void

    @State private var title: String

    init(stack: Stack, onSave: @escaping (String) -> Void) {
        self.stack = stack
        self.onSave = onSave
        _title = State(initialValue: stack.title)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("List name") {
                    TextField("Enter list name", text: $title)
                }
            }
            .navigationTitle("Rename list")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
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
        .presentationDetents([.medium])
    }
}
