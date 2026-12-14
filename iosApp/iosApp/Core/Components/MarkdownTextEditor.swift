import SwiftUI
import UIKit

// Shared markdown editor. It used to live in `Features/Notes/`, but Notes **and** the
// Deck card description both use it, so it belongs in `Core/Components/`.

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
/// While the user types, the `UITextView` is the source of truth.
///
/// The text does not go straight to the binding: it goes up to the Kotlin ViewModel and comes back
/// through a `watch` that hops to the `@MainActor`, so with a delay. `updateUIView` used to take that
/// value back and, if it did not match,
/// **rewrite the whole `UITextView`**. Type fast: you send "abc", type the "d",
/// and then the echo of "abc" arrives, the editor was rewritten to "abc" and the "d" vanished. Even if
/// no letter was lost, assigning `.text` **sends the cursor to the end**, so whatever you typed next
/// ended up somewhere else.
///
/// Now the view is only written when the change really comes from outside: either the user is not
/// typing, or the edited note changed ([documentId]), which is the legitimate case (opening
/// another note with the editor open on the iPad).
struct MarkdownTextView: UIViewRepresentable {
    @Binding var text: String
    /// Identity of what is being edited. When it changes, the view is force-resynced.
    let documentId: String
    let controller: MarkdownEditorController
    /// `false` = the editor does **not** scroll on its own: it grows with the text and lets the
    /// container scroll. This is what is needed when it sits inside a SwiftUI `ScrollView` (the
    /// Deck card detail), since two nested scrolls fight over the finger. In Notes
    /// it fills the whole screen and does scroll itself.
    var scrollsInternally: Bool = true
    /// Minimum height of the `UITextView` itself when it does not scroll (`scrollsInternally == false`). It
    /// has to be the one that fills the space, not an outer `.frame`: otherwise, with little text, the gap below
    /// is not editor and tapping it does not put the cursor anywhere.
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
            // Without its own scroll, the `UITextView` must be able to grow: if it yields to vertical
            // compression, SwiftUI leaves it at one line.
            tv.setContentCompressionResistancePriority(.required, for: .vertical)
            tv.setContentHuggingPriority(.defaultLow, for: .vertical)
            // And horizontally it always yields: the container dictates the width (see `sizeThatFits`).
            tv.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        }
        context.coordinator.documentId = documentId
        controller.textView = tv
        return tv
    }

    func updateUIView(_ uiView: UITextView, context: Context) {
        controller.textView = uiView

        // Note change: the new text must be loaded even if the editor has focus.
        if context.coordinator.documentId != documentId {
            context.coordinator.documentId = documentId
            uiView.text = text
            uiView.selectedRange = NSRange(location: (text as NSString).length, length: 0)
            return
        }

        // Typing: do not touch. Anything that arrives here is the echo of what we just
        // sent, and applying it is exactly what ate letters.
        guard !uiView.isFirstResponder else { return }

        if uiView.text != text {
            uiView.text = text
        }
    }

    /// Without its own scroll, the `intrinsicContentSize` of a `UITextView` is **the whole text on a
    /// single line**: SwiftUI gave it that width, the editor ran off both sides of the screen
    /// (each paragraph one unbroken line) and the detail `ScrollView` stopped responding. Here
    /// the proposed width is imposed and the height needed at that width is measured.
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
