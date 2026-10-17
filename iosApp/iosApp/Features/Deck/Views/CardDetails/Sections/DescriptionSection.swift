import SwiftUI
// `CardChecklistKt` / `ChecklistLine` viven en `core/model`, o sea en el framework de Kotlin: sin
// este import no se ven. Antes no hacía falta porque aquí sólo se manejaban String de Swift.
import ComposeApp

/// La descripción de la tarjeta: el bloque que de verdad se lee y se escribe.
///
/// Qué cambió (2026-08-23), y por qué:
///
/// - **Se entra a editar tocando la descripción**, no sólo con un lápiz de 20 pt en la esquina. El
///   texto vacío ponía «Tap edit to add a description…», que invita a tocar… y no pasaba nada.
/// - **Guardar y descartar son botones con su nombre**, no un ✓ y una ✕ sueltos.
/// - El editor es el mismo `MarkdownTextView` que usa Notes, así que la barra de markdown inserta
///   **donde está el cursor** y envuelve lo seleccionado. El de aquí hacía `text += "**bold text**"`:
///   escribieras donde escribieras, el resultado aterrizaba al final del texto.
struct DescriptionSection: View {
    let cardId: Int32
    let description: String
    let isArchived: Bool
    let onDescriptionChange: (String) -> Void
    /// Sube a la pantalla de detalle si hay texto sin guardar, para que el «atrás» pueda avisar.
    @Binding var hasUnsavedChanges: Bool

    /// El borrador vive fuera (en `DetailsTab`) porque Cancelar/Guardar van en una barra pegada
    /// abajo de la pantalla, fuera del `ScrollView`: ver `DescriptionEditBar`.
    @ObservedObject var draft: DescriptionDraft
    @StateObject private var editorController = MarkdownEditorController()

    private var isEditing: Bool { draft.isEditing }
    private var isDirty: Bool { draft.isDirty(comparedTo: description) }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            header

            if isEditing && !isArchived {
                editor
            } else {
                reader
            }
        }
        .onChange(of: isDirty) { _, dirty in
            hasUnsavedChanges = dirty
        }
        .onDisappear { hasUnsavedChanges = false }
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

            if !isArchived && !isEditing {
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

    // MARK: - Lectura

    private var reader: some View {
        CardSection {
            if !description.isEmpty {
                // Las casillas se pintan aquí, no en `MarkdownText`: ese componente lo comparte
                // Notes y no tiene por qué saber de tareas de Deck.
                TaskListMarkdownText(
                    content: description,
                    onToggle: isArchived ? nil : { newContent in
                        onDescriptionChange(newContent)
                    }
                )
                .frame(maxWidth: .infinity, alignment: .leading)
                // La descripción se lee mucho más de lo que se edita: hay que poder copiarla.
                .textSelection(.enabled)
            } else {
                HStack(spacing: 8) {
                    if !isArchived {
                        Image(systemName: "plus.circle")
                            .foregroundStyle(.tint)
                    }
                    Text(isArchived ? "No description" : "Add a description…")
                        .foregroundStyle(.secondary)
                    Spacer()
                }
                .font(.body)
            }
        }
        // Tocar el texto entra a editar; las casillas de tarea siguen mandando sobre este gesto
        // porque son botones y se llevan el toque antes.
        .contentShape(Rectangle())
        .onTapGesture {
            guard !isArchived, !isEditing else { return }
            startEditing()
        }
    }

    // MARK: - Edición

    private var editor: some View {
        VStack(spacing: 0) {
            MarkdownFormattingToolbar(controller: editorController)

            Divider()

            MarkdownTextView(
                text: $draft.text,
                documentId: "deck-card-\(cardId)",
                controller: editorController,
                // Dentro del `ScrollView` del detalle: que scrollee la página, no el editor.
                scrollsInternally: false,
                minHeight: 220
            )
        }
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    // MARK: - Acciones

    private func startEditing() {
        draft.start(from: description)
    }
}

// MARK: - Borrador y barra de Cancelar/Guardar

/// El texto que se está editando, compartido entre `DescriptionSection` (el editor) y
/// `DescriptionEditBar` (los botones).
final class DescriptionDraft: ObservableObject {
    @Published var isEditing = false
    @Published var text = ""
    @Published var showDiscardDialog = false

    /// Hay algo que perder: se está editando y el texto ya no es el guardado.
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

/// Cancelar y Guardar, pegados al borde de abajo mientras se edita la descripción.
///
/// 2026-10-17: iban debajo del editor, dentro del `ScrollView`. Con una descripción larga quedaban
/// a varias pantallas de distancia y no se veía cómo guardar. Ahora `DetailsTab` los pone en un
/// `safeAreaInset`: siempre a la vista y, con el teclado abierto, justo encima de él.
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
