import SwiftUI

/// The card description.
///
/// - Editing starts by tapping the text, not only with the "Edit" button.
/// - The editor is the same `MarkdownTextView` Notes uses, so the markdown bar inserts at the cursor
///   and wraps the selection.
struct DescriptionSection: View {
    let cardId: Int32
    let description: String
    /// Archived card or read-only board.
    let isReadOnly: Bool
    let onDescriptionChange: (String) -> Void

    /// The draft lives outside, in `CardDetailsView`: it has to survive changing tabs, "back" has to warn about it,
    /// and Cancel/Save sit in a bar outside the `ScrollView` (see `DescriptionEditBar`).
    @ObservedObject var draft: DescriptionDraft
    @StateObject private var editorController = MarkdownEditorController()

    private var isEditing: Bool { draft.isEditing }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            header

            if isEditing && !isReadOnly {
                editor
            } else {
                reader
            }
        }
        .confirmationDialog(
            "Discard changes?",
            isPresented: $draft.showDiscardDialog,
            titleVisibility: .visible
        ) {
            Button("Discard", role: .destructive) { draft.stop(restoring: description) }
            Button("Keep editing", role: .cancel) { }
        } message: {
            Text("The description has changes that haven't been saved.")
        }
    }

    // MARK: - Header

    private var header: some View {
        HStack {
            SwiftUI.Label("Description", systemImage: "text.alignleft")
                .font(.subheadline.bold())
                .foregroundStyle(.primary)

            Spacer()

            if !isReadOnly && !isEditing {
                Button {
                    startEditing()
                } label: {
                    SwiftUI.Label("Edit", systemImage: "pencil")
                        .font(.subheadline)
                        .labelStyle(.titleAndIcon)
                }
            }
        }
    }

    // MARK: - Reading

    private var reader: some View {
        CardSection {
            if !description.isEmpty {
                // The checkboxes are drawn here, not in `MarkdownText`: that component only draws
                // markdown and has no business knowing about Deck tasks.
                TaskListMarkdownText(
                    content: description,
                    onToggle: isReadOnly ? nil : { newContent in
                        onDescriptionChange(newContent)
                    }
                )
                .frame(maxWidth: .infinity, alignment: .leading)
                // The description is read far more than it is edited: it must be copyable.
                .textSelection(.enabled)
            } else {
                HStack(spacing: 8) {
                    if !isReadOnly {
                        Image(systemName: "plus.circle")
                            .foregroundStyle(.tint)
                    }
                    Text(isReadOnly ? "No description" : "Add a description…")
                        .foregroundStyle(.secondary)
                    Spacer()
                }
                .font(.body)
            }
        }
        // Tapping the text starts editing; task checkboxes still take priority over this gesture
        // because they are buttons and get the tap first.
        .contentShape(Rectangle())
        .onTapGesture {
            guard !isReadOnly, !isEditing else { return }
            startEditing()
        }
    }

    // MARK: - Editing

    private var editor: some View {
        VStack(spacing: 0) {
            MarkdownFormattingToolbar(controller: editorController)

            Divider()

            MarkdownTextView(
                text: $draft.text,
                documentId: "deck-card-\(cardId)",
                controller: editorController,
                // Inside the detail `ScrollView`: the page scrolls, not the editor.
                scrollsInternally: false,
                minHeight: 220
            )
        }
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    // MARK: - Actions

    private func startEditing() {
        draft.start(from: description)
    }
}

// MARK: - Draft and Cancel/Save bar

/// The text being edited, shared between `DescriptionSection` (the editor) and
/// `DescriptionEditBar` (the buttons).
final class DescriptionDraft: ObservableObject {
    @Published var isEditing = false
    @Published var text = ""
    @Published var showDiscardDialog = false

    /// There is something to lose: it is being edited and the text is no longer the saved one.
    func isDirty(comparedTo saved: String) -> Bool { isEditing && text != saved }

    func start(from saved: String) {
        text = saved
        isEditing = true
    }

    func stop(restoring saved: String) {
        text = saved
        isEditing = false
    }
}

/// Cancel and Save, pinned to the bottom edge while the description is edited.
///
/// `DetailsTab` puts them in a `safeAreaInset`: always visible and, with the keyboard open, right
/// above it. Inside the `ScrollView`, a long description would push them several screens away.
struct DescriptionEditBar: View {
    @ObservedObject var draft: DescriptionDraft
    let description: String
    let onDescriptionChange: (String) -> Void

    private var isDirty: Bool { draft.isDirty(comparedTo: description) }

    var body: some View {
        HStack(spacing: 12) {
            Button(role: .cancel) {
                if isDirty {
                    draft.showDiscardDialog = true
                } else {
                    draft.stop(restoring: description)
                }
            } label: {
                Text("Cancel")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.bordered)

            Button {
                if draft.text != description {
                    onDescriptionChange(draft.text)
                }
                draft.stop(restoring: description)
            } label: {
                Text("Save")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.borderedProminent)
            .disabled(!isDirty)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .frame(maxWidth: 720)
        .frame(maxWidth: .infinity)
        .background(.bar)
    }
}
