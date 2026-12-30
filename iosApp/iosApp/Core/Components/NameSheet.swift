import SwiftUI

/// Asks for a name: of a folder, of a collection. For a new one and to change the one it has.
struct NameSheet: View {
    @Environment(\.dismiss) private var dismiss
    let title: String
    let placeholder: String
    /// Identifiers for XCUITest.
    var fieldIdentifier: String
    var saveIdentifier: String
    /// The most letters there can be, if there is a limit.
    var limit: Int32?
    /// What the name is of has been deleted somewhere else: there is nowhere to save it.
    var isGone: Bool
    @State private var name: String
    let onSave: (String) -> Void

    init(
        title: String,
        placeholder: String,
        initialName: String = "",
        fieldIdentifier: String = "",
        saveIdentifier: String = "",
        limit: Int32? = nil,
        isGone: Bool = false,
        onSave: @escaping (String) -> Void
    ) {
        self.title = title
        self.placeholder = placeholder
        self.fieldIdentifier = fieldIdentifier
        self.saveIdentifier = saveIdentifier
        self.limit = limit
        self.isGone = isGone
        self._name = State(initialValue: initialName)
        self.onSave = onSave
    }

    var body: some View {
        let excess = name.excess(over: limit)
        NavigationStack {
            Form {
                Section {
                    TextField(placeholder, text: $name)
                        .accessibilityIdentifier(fieldIdentifier)
                } footer: {
                    TooLongNotice(excess: excess)
                }
            }
            .safeAreaInset(edge: .top) { if isGone { DeletedElsewhereNotice() } }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(name)
                        dismiss()
                    }
                    .disabled(name.isEmpty || isGone || excess != nil)
                    .accessibilityIdentifier(saveIdentifier)
                }
            }
        }
    }
}
