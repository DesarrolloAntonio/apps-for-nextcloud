import SwiftUI
import UIKit

// Shared markdown editor, used by Notes and by the Deck card description.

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
/// The text goes up to the Kotlin ViewModel and comes back through a `watch` that hops to the
/// `@MainActor`, so with a delay. Writing that echo into the view would lose the letters typed
/// meanwhile, and assigning `.text` also sends the cursor to the end.
///
/// So the view is only written when the change comes from outside: either the user is not typing,
/// or the edited note changed ([documentId]), for example when opening another note with the
/// editor open on the iPad.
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

        // Typing: do not touch. Anything that arrives here is the echo of what was just sent, and
        // applying it would eat letters.
        guard !uiView.isFirstResponder else { return }

        if uiView.text != text {
            uiView.text = text
        }
    }

    /// Without its own scroll, the `intrinsicContentSize` of a `UITextView` is the whole text on a
    /// single line: with that width the editor runs off both sides of the screen and the detail
    /// `ScrollView` stops responding. Here the proposed width is imposed and only the height needed
    /// at that width is computed.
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
                button("bold", String(localized: "Bold")) {
                    controller.insert(template: "**\(text)**", placeholder: text, wrap: ("**", "**"))
                }
                button("italic", String(localized: "Italic")) {
                    controller.insert(template: "*\(text)*", placeholder: text, wrap: ("*", "*"))
                }
                button("strikethrough", String(localized: "Strikethrough")) {
                    controller.insert(template: "~~\(text)~~", placeholder: text, wrap: ("~~", "~~"))
                }
                button("textformat.size", String(localized: "Heading")) {
                    controller.insert(template: "\n# \(heading)\n", placeholder: heading)
                }
                button("list.bullet", String(localized: "Bullet list")) {
                    controller.insert(template: "\n- \(item)\n", placeholder: item)
                }
                button("list.number", String(localized: "Numbered list")) {
                    controller.insert(template: "\n1. \(item)\n", placeholder: item)
                }
                button("checklist", String(localized: "Checkbox")) {
                    controller.insert(template: "\n- [ ] \(task)\n", placeholder: task)
                }
                button("curlybraces", String(localized: "Code")) {
                    controller.insert(template: "`\(code)`", placeholder: code, wrap: ("`", "`"))
                }
                button("link", String(localized: "Link")) {
                    controller.insert(template: "[\(text)](url)", placeholder: text)
                }
            }
            .padding(.horizontal, 8)
        }
        .frame(height: 44)
        .background(Color(uiColor: .secondarySystemBackground).opacity(0.6))
    }

    // What is written when there is no selection, already selected so that typing replaces it.
    private var text: String { String(localized: "text", comment: "Placeholder inside bold, italic or a link") }
    private var heading: String { String(localized: "Heading") }
    private var item: String { String(localized: "Item", comment: "Placeholder of a list") }
    private var task: String { String(localized: "Task", comment: "Placeholder of a checkbox") }
    private var code: String { String(localized: "code", comment: "Placeholder of the code format") }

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
