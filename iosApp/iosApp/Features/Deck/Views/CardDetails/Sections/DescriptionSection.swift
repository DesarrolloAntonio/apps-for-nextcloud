import SwiftUI
// `CardChecklistKt` / `ChecklistLine` viven en `core/model`, o sea en el framework de Kotlin: sin
// este import no se ven. Antes no hacía falta porque aquí sólo se manejaban String de Swift.
import ComposeApp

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
                                .foregroundStyle(.tint)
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
                    // Las casillas se pintan aquí, no en `MarkdownText`: ese componente lo comparte
                    // Notes y no tiene por qué saber de tareas de Deck.
                    TaskListMarkdownText(
                        content: description,
                        onToggle: isArchived ? nil : { newContent in
                            onDescriptionChange(newContent)
                        }
                    )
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
                .foregroundStyle(.tint)
                .frame(width: 32, height: 32)
                .background(Color(.systemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 6))
        }
        .help(tooltip)
    }
}

// MARK: - Descripción con casillas de verdad

/// Markdown de lectura con las casillas de tarea **clicables**, el gemelo de `TaskListMarkdown` de
/// Android.
///
/// QA 2026-08-12: aquí se pintaba `MarkdownText(description)` a secas. Ese componente ya dibujaba
/// las casillas (`square` / `checkmark.square.fill`), así que **parecían** botones… y no hacían
/// nada. Peor que no pintarlas: invitan a tocar y no pasa nada. En Android se marcan desde 2026-07,
/// y en la web de Deck también.
///
/// El reparto es el mismo que en Android: las líneas de tarea las pinta esta vista, y los tramos
/// que no lo son se acumulan y se mandan de una vez a `MarkdownText` — un `MarkdownText` por línea
/// partiría párrafos, tablas y bloques de código.
///
/// - Parameter onToggle: `nil` = sólo lectura (tarjeta archivada), igual que Android.
struct TaskListMarkdownText: View {
    let content: String
    var onToggle: ((String) -> Void)?

    var body: some View {
        let segments = Self.segments(of: content)

        if segments.contains(where: \.isTask) {
            VStack(alignment: .leading, spacing: 4) {
                ForEach(segments) { segment in
                    switch segment.kind {
                    case .markdown(let text):
                        MarkdownText(text)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    case .task(let lineIndex, let checked, let label, let indent):
                        taskRow(lineIndex: lineIndex, checked: checked, label: label, indent: indent)
                    }
                }
            }
        } else {
            // Sin casillas no hay nada que interceptar: el markdown de siempre.
            MarkdownText(content)
        }
    }

    @ViewBuilder
    private func taskRow(lineIndex: Int, checked: Bool, label: String, indent: Int) -> some View {
        let row = HStack(alignment: .top, spacing: 8) {
            if indent > 0 {
                Spacer().frame(width: CGFloat(indent) * 8)
            }
            Image(systemName: checked ? "checkmark.square.fill" : "square")
                .font(.body)
                .foregroundStyle(checked ? Color.accentColor : .secondary)
            Text(label)
                .font(.body)
                .strikethrough(checked, color: .secondary)
                .foregroundStyle(checked ? .secondary : .primary)
                .frame(maxWidth: .infinity, alignment: .leading)
        }

        if let onToggle {
            Button {
                onToggle(CardChecklistKt.toggleTaskAt(content: content, lineIndex: Int32(lineIndex)))
            } label: {
                row
            }
            // `.plain` y no `.borderless`: el segundo tiñe la etiqueta con el color de acento y el
            // texto de la tarea saldría azul, en vez del primary/secondary que le toca.
            .buttonStyle(.plain)
        } else {
            row
        }
    }

    // MARK: Troceado

    fileprivate struct Segment: Identifiable {
        enum Kind {
            case markdown(String)
            case task(lineIndex: Int, checked: Bool, label: String, indent: Int)
        }
        let id: Int
        let kind: Kind

        var isTask: Bool {
            if case .task = kind { return true }
            return false
        }
    }

    /// Parte el texto en tramos de markdown y líneas de tarea, conservando el orden.
    ///
    /// Qué línea es una casilla lo decide `checklistLinesOf` (Kotlin, `core/model`), que es la misma
    /// función que usa Android: así no hay dos parsers que puedan discrepar.
    fileprivate static func segments(of content: String) -> [Segment] {
        let lines = content.components(separatedBy: "\n")
        var tasksByLine: [Int: ChecklistLine] = [:]
        for task in CardChecklistKt.checklistLinesOf(content: content) {
            tasksByLine[Int(task.lineIndex)] = task
        }

        var result: [Segment] = []
        var pending: [String] = []

        func flush() {
            let text = pending.joined(separator: "\n").trimmingCharacters(in: .newlines)
            pending.removeAll()
            if !text.isEmpty {
                result.append(Segment(id: result.count, kind: .markdown(text)))
            }
        }

        for (index, line) in lines.enumerated() {
            guard let task = tasksByLine[index] else {
                pending.append(line)
                continue
            }
            flush()
            let indent = line.prefix { $0 == " " || $0 == "\t" }.count
            result.append(
                Segment(
                    id: result.count,
                    kind: .task(
                        lineIndex: index,
                        checked: task.checked,
                        label: task.label,
                        indent: indent
                    )
                )
            )
        }
        flush()
        return result
    }
}
