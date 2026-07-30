import SwiftUI

struct DescriptionSection: View {
    let description: String
    let isArchived: Bool
    let onDescriptionChange: (String) -> Void
    /// Sube a la pantalla de detalle si hay texto sin guardar, para que el «atrás» pueda avisar.
    @Binding var hasUnsavedChanges: Bool

    @State private var isEditing = false
    @State private var editingDescription: String = ""
    @State private var showDiscardDialog = false

    /// Hay algo que perder: se está editando y el texto ya no es el guardado.
    private var isDirty: Bool { isEditing && editingDescription != description }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Label("Description", systemImage: "doc.text")
                    .font(.subheadline.bold())

                Spacer()

                if !isArchived {
                    HStack(spacing: 4) {
                        if isEditing {
                            Button {
                                // Avisar antes de tirar lo escrito: la X descartaba en silencio.
                                if isDirty {
                                    showDiscardDialog = true
                                } else {
                                    editingDescription = description
                                    isEditing = false
                                }
                            } label: {
                                Image(systemName: "xmark")
                                    .font(.caption)
                                    .foregroundStyle(.red)
                                    .padding(8)
                            }
                        }

                        Button {
                            if isEditing {
                                if editingDescription != description {
                                    onDescriptionChange(editingDescription)
                                }
                                isEditing = false
                            } else {
                                editingDescription = description
                                isEditing = true
                            }
                        } label: {
                            Image(systemName: isEditing ? "checkmark" : "pencil")
                                .font(.caption)
                                .foregroundStyle(Color.nextcloudBlue)
                                .padding(8)
                        }
                    }
                }
            }

            CardSection {
                if isEditing && !isArchived {
                    VStack(spacing: 8) {
                        MarkdownToolbar(text: $editingDescription)

                        TextEditor(text: $editingDescription)
                            .frame(minHeight: 150)
                            .font(.body)
                    }
                } else if !description.isEmpty {
                    MarkdownText(description)
                        .frame(maxWidth: .infinity, alignment: .leading)
                } else {
                    Text(isArchived ? "No description" : "Tap edit to add a description...")
                        .font(.body)
                        .foregroundStyle(.secondary)
                        .italic()
                }
            }
        }
        .onChange(of: isDirty) { _, dirty in
            hasUnsavedChanges = dirty
        }
        .onDisappear { hasUnsavedChanges = false }
        .confirmationDialog(
            "Discard changes?",
            isPresented: $showDiscardDialog,
            titleVisibility: .visible
        ) {
            Button("Discard", role: .destructive) {
                editingDescription = description
                isEditing = false
            }
            Button("Keep editing", role: .cancel) { }
        } message: {
            Text("The description has changes that haven't been saved.")
        }
    }
}

// MARK: - Markdown Toolbar

struct MarkdownToolbar: View {
    @Binding var text: String

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 4) {
                MarkdownButton(icon: "bold", tooltip: "Bold") {
                    insertMarkdown(prefix: "**", suffix: "**", placeholder: "bold text")
                }

                MarkdownButton(icon: "italic", tooltip: "Italic") {
                    insertMarkdown(prefix: "_", suffix: "_", placeholder: "italic text")
                }

                MarkdownButton(icon: "strikethrough", tooltip: "Strikethrough") {
                    insertMarkdown(prefix: "~~", suffix: "~~", placeholder: "strikethrough")
                }

                Divider()
                    .frame(height: 20)

                MarkdownButton(icon: "number", tooltip: "Heading") {
                    insertMarkdown(prefix: "# ", suffix: "", placeholder: "Heading")
                }

                MarkdownButton(icon: "list.bullet", tooltip: "List") {
                    insertMarkdown(prefix: "- ", suffix: "", placeholder: "List item")
                }

                MarkdownButton(icon: "list.number", tooltip: "Numbered List") {
                    insertMarkdown(prefix: "1. ", suffix: "", placeholder: "List item")
                }

                MarkdownButton(icon: "checklist", tooltip: "Checkbox") {
                    insertMarkdown(prefix: "- [ ] ", suffix: "", placeholder: "Task")
                }

                Divider()
                    .frame(height: 20)

                MarkdownButton(icon: "link", tooltip: "Link") {
                    insertMarkdown(prefix: "[", suffix: "](url)", placeholder: "link text")
                }

                MarkdownButton(icon: "text.quote", tooltip: "Quote") {
                    insertMarkdown(prefix: "> ", suffix: "", placeholder: "quote")
                }

                MarkdownButton(icon: "chevron.left.forwardslash.chevron.right", tooltip: "Code") {
                    insertMarkdown(prefix: "`", suffix: "`", placeholder: "code")
                }
            }
            .padding(.horizontal, 4)
        }
        .padding(.vertical, 4)
        .background(Color(.tertiarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }

    private func insertMarkdown(prefix: String, suffix: String, placeholder: String) {
        text += prefix + placeholder + suffix
    }
}

struct MarkdownButton: View {
    let icon: String
    let tooltip: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 14))
                .foregroundStyle(Color.nextcloudBlue)
                .frame(width: 32, height: 32)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 6))
        }
        .help(tooltip)
    }
}
