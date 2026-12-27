import SwiftUI

/// Edits a Markdown text on its own sheet, with the formatting bar on top.
struct MarkdownEditSheet: View {
    let title: String
    /// What the field says while it is empty.
    let placeholder: String
    /// Identifiers for XCUITest.
    let fieldIdentifier: String
    let saveIdentifier: String
    /// The most letters there can be, if there is a limit.
    let limit: Int32?
    /// What the text is of has been deleted somewhere else: there is nowhere to save it.
    let isGone: Bool
    /// With the text it opened with too: what has changed since somewhere else is not the user's.
    let onSave: (_ text: String, _ before: String) -> Void

    @Environment(\.dismiss) private var dismiss
    @StateObject private var controller = MarkdownEditorController()
    /// Kept from the start: with the sheet open, a sync can bring another text from the server.
    @State private var before: String
    @State private var text: String
    @State private var isAskingToDiscard = false

    init(
        title: String,
        initialText: String,
        placeholder: String = "",
        fieldIdentifier: String = "",
        saveIdentifier: String = "",
        limit: Int32? = nil,
        isGone: Bool = false,
        onSave: @escaping (_ text: String, _ before: String) -> Void
    ) {
        self.title = title
        self.placeholder = placeholder
        self.fieldIdentifier = fieldIdentifier
        self.saveIdentifier = saveIdentifier
        self.limit = limit
        self.isGone = isGone
        self.onSave = onSave
        _before = State(initialValue: initialText)
        _text = State(initialValue: initialText)
    }

    private var isDirty: Bool { text != before }

    var body: some View {
        let excess = text.excess(over: limit)
        NavigationStack {
            VStack(spacing: 0) {
                MarkdownFormattingToolbar(controller: controller)
                Divider()
                if isGone { DeletedElsewhereNotice() }
                TooLongNotice(excess: excess)
                    .frame(maxWidth: .infinity, alignment: .trailing)
                    .padding(.horizontal, 17)
                    .padding(.top, excess == nil ? 0 : 8)
                MarkdownTextView(
                    text: $text,
                    documentId: title,
                    controller: controller
                )
                .accessibilityIdentifier(fieldIdentifier)
                .overlay(alignment: .topLeading) {
                    if text.isEmpty {
                        Text(placeholder)
                            .foregroundStyle(.tertiary)
                            .padding(.horizontal, 17)
                            .padding(.vertical, 8)
                            .allowsHitTesting(false)
                            .accessibilityHidden(true)
                    }
                }
            }
            .background { MistBackground() }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                SheetCloseItem { if isDirty { isAskingToDiscard = true } else { dismiss() } }
                SheetSaveItem(label: "Save", isEnabled: !isGone && excess == nil, identifier: saveIdentifier) {
                    if isDirty { onSave(text, before) }
                    dismiss()
                }
            }
        }
        // Once there is something to lose, a swipe down does not throw it away.
        .interactiveDismissDisabled(isDirty)
        .discardConfirmation(isPresented: $isAskingToDiscard) { dismiss() }
        .onAppear { controller.textView?.becomeFirstResponder() }
    }
}

extension View {
    /// Asks before closing something with changes that have not been saved.
    func discardConfirmation(isPresented: Binding<Bool>, onDiscard: @escaping () -> Void) -> some View {
        alert("Discard the changes?", isPresented: isPresented) {
            Button("Discard", role: .destructive, action: onDiscard)
            Button("Keep editing", role: .cancel) { }
        } message: {
            Text("What you have written will be lost.")
        }
    }
}
