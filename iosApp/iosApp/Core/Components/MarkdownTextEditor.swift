import SwiftUI
import UIKit

// Editor de markdown compartido. Vivía en `Features/Notes/`, pero lo usan Notes **y** la
// descripción de una tarjeta de Deck, así que su sitio es `Core/Components/` (CLAUDE.md).

/// Bridges a `UITextView` to SwiftUI so the markdown toolbar can insert syntax at the
/// caret (or wrap the current selection) — something SwiftUI's `TextEditor` can't do
/// because it doesn't expose the selection. Mirrors Android's `MarkdownToolbar`.
final class MarkdownEditorController: ObservableObject {
    weak var textView: UITextView?

    /// Insert markdown around the caret.
    /// - If `wrap` is provided and there is a selection, wraps the selected text.
    /// - Otherwise inserts `template`; if `placeholder` is found inside it, that word is
    ///   left selected so the user can type over it.
    func insert(template: String, placeholder: String? = nil, wrap: (String, String)? = nil) {
        guard let tv = textView else { return }
        let current = tv.text as NSString
        let sel = tv.selectedRange

        let newText: NSString
        let newSelection: NSRange

        if let (pre, post) = wrap, sel.length > 0 {
            let selected = current.substring(with: sel)
            let replacement = pre + selected + post
            newText = current.replacingCharacters(in: sel, with: replacement) as NSString
            // caret right after the wrapped text
            newSelection = NSRange(location: sel.location + replacement.utf16.count, length: 0)
        } else {
            newText = current.replacingCharacters(in: sel, with: template) as NSString
            if let ph = placeholder {
                let phRange = (template as NSString).range(of: ph)
                if phRange.location != NSNotFound {
                    newSelection = NSRange(location: sel.location + phRange.location, length: phRange.length)
                } else {
                    newSelection = NSRange(location: sel.location + (template as NSString).length, length: 0)
                }
            } else {
                newSelection = NSRange(location: sel.location + (template as NSString).length, length: 0)
            }
        }

        tv.text = newText as String
        tv.selectedRange = newSelection
        // Propagate to the SwiftUI binding.
        tv.delegate?.textViewDidChange?(tv)
        tv.becomeFirstResponder()
    }
}

/// A `UITextView`-backed multiline editor bound to a SwiftUI `String`.
///
/// IOS-30: **mientras el usuario escribe, el `UITextView` es la fuente de la verdad.**
///
/// El texto no va directo al binding: sube al ViewModel de Kotlin y vuelve por un `watch` que salta
/// al `@MainActor`, o sea con un retardo. `updateUIView` cogía ese valor de vuelta y, si no
/// coincidía, **reescribía el `UITextView` entero**. Teclea rápido: mandas "abc", tecleas la "d", y
/// entonces llega el eco de "abc" — el editor se reescribía a "abc" y la "d" desaparecía. Y aunque
/// no se perdiera ninguna letra, asignar `.text` **manda el cursor al final**, así que lo siguiente
/// que escribías se colaba en otro sitio.
///
/// Ahora sólo se escribe en la vista cuando el cambio viene de fuera de verdad: o el usuario no está
/// escribiendo, o ha cambiado la nota que se edita ([documentId]), que es el caso legítimo —abrir
/// otra nota con el editor abierto en el iPad—.
struct MarkdownTextView: UIViewRepresentable {
    @Binding var text: String
    /// Identidad de lo que se edita. Al cambiar, la vista se resincroniza a la fuerza.
    let documentId: String
    let controller: MarkdownEditorController
    /// `false` = el editor **no** scrollea por su cuenta: crece con el texto y deja scrollear al
    /// contenedor. Es lo que hace falta cuando va metido dentro de un `ScrollView` de SwiftUI (el
    /// detalle de una tarjeta de Deck) — dos scrolls anidados se pelean por el dedo. En Notes
    /// ocupa la pantalla entera y sí scrollea él.
    var scrollsInternally: Bool = true
    /// Alto mínimo del propio `UITextView` cuando no scrollea (`scrollsInternally == false`). Tiene
    /// que ser él quien lo ocupe, no un `.frame` por fuera: si no, con poco texto el hueco de abajo
    /// no es editor y tocarlo no lleva el cursor a ninguna parte.
    var minHeight: CGFloat = 0

    func makeUIView(context: Context) -> UITextView {
        let tv = UITextView()
        tv.delegate = context.coordinator
        tv.font = UIFont.preferredFont(forTextStyle: .body)
        tv.adjustsFontForContentSizeCategory = true
        tv.backgroundColor = .clear
        tv.textContainerInset = UIEdgeInsets(top: 8, left: 12, bottom: 8, right: 12)
        tv.text = text
        tv.isScrollEnabled = scrollsInternally
        if !scrollsInternally {
            // Sin scroll propio, el `UITextView` tiene que poder crecer: si cede a la compresión
            // vertical, SwiftUI lo deja en una línea.
            tv.setContentCompressionResistancePriority(.required, for: .vertical)
            tv.setContentHuggingPriority(.defaultLow, for: .vertical)
            // Y a lo ancho cede siempre: el ancho lo manda el contenedor (ver `sizeThatFits`).
            tv.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        }
        context.coordinator.documentId = documentId
        controller.textView = tv
        return tv
    }

    func updateUIView(_ uiView: UITextView, context: Context) {
        controller.textView = uiView

        // Cambio de nota: hay que traer el texto nuevo aunque el editor tenga el foco.
        if context.coordinator.documentId != documentId {
            context.coordinator.documentId = documentId
            uiView.text = text
            uiView.selectedRange = NSRange(location: (text as NSString).length, length: 0)
            return
        }

        // Escribiendo: no tocar. Cualquier cosa que llegue aquí es el eco de lo que acabamos de
        // mandar, y aplicarlo es justo lo que comía letras.
        guard !uiView.isFirstResponder else { return }

        if uiView.text != text {
            uiView.text = text
        }
    }

    /// Sin scroll propio, el `intrinsicContentSize` de un `UITextView` es **el texto entero en una
    /// sola línea**: SwiftUI le daba ese ancho, el editor se salía de la pantalla por los dos lados
    /// (cada párrafo, una línea sin partir) y el `ScrollView` del detalle dejaba de responder. Aquí
    /// se le impone el ancho propuesto y se mide el alto que necesita a ese ancho.
    func sizeThatFits(_ proposal: ProposedViewSize, uiView: UITextView, context: Context) -> CGSize? {
        guard !scrollsInternally, let width = proposal.width, width.isFinite, width > 0 else { return nil }
        let fitting = uiView.sizeThatFits(CGSize(width: width, height: .greatestFiniteMagnitude))
        return CGSize(width: width, height: max(ceil(fitting.height), minHeight))
    }

    func makeCoordinator() -> Coordinator { Coordinator(text: $text) }

    final class Coordinator: NSObject, UITextViewDelegate {
        let text: Binding<String>
        var documentId: String?
        init(text: Binding<String>) { self.text = text }
        func textViewDidChange(_ textView: UITextView) {
            text.wrappedValue = textView.text
        }
    }
}

/// Horizontal markdown formatting toolbar. Same actions/templates as Android's
/// `MarkdownToolbar` in `NoteEditor.kt`.
struct MarkdownFormattingToolbar: View {
    let controller: MarkdownEditorController

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 2) {
                button("bold", "Bold") {
                    controller.insert(template: "**text**", placeholder: "text", wrap: ("**", "**"))
                }
                button("italic", "Italic") {
                    controller.insert(template: "*text*", placeholder: "text", wrap: ("*", "*"))
                }
                button("strikethrough", "Strikethrough") {
                    controller.insert(template: "~~text~~", placeholder: "text", wrap: ("~~", "~~"))
                }
                button("textformat.size", "Heading") {
                    controller.insert(template: "\n# Heading\n", placeholder: "Heading")
                }
                button("list.bullet", "Bullet list") {
                    controller.insert(template: "\n- Item\n", placeholder: "Item")
                }
                button("list.number", "Numbered list") {
                    controller.insert(template: "\n1. Item\n", placeholder: "Item")
                }
                button("checklist", "Checkbox") {
                    controller.insert(template: "\n- [ ] Task\n", placeholder: "Task")
                }
                button("curlybraces", "Code") {
                    controller.insert(template: "`code`", placeholder: "code", wrap: ("`", "`"))
                }
                button("link", "Link") {
                    controller.insert(template: "[text](url)", placeholder: "text")
                }
            }
            .padding(.horizontal, 8)
        }
        .frame(height: 44)
        .background(Color(uiColor: .secondarySystemBackground).opacity(0.6))
    }

    private func button(_ systemImage: String, _ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: 18))
                .frame(width: 40, height: 40)
        }
        .buttonStyle(.plain)
        .foregroundStyle(Color.primary)
        .accessibilityLabel(label)
    }
}
