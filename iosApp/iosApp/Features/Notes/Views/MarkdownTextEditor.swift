import SwiftUI
import UIKit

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
struct MarkdownTextView: UIViewRepresentable {
    @Binding var text: String
    let controller: MarkdownEditorController

    func makeUIView(context: Context) -> UITextView {
        let tv = UITextView()
        tv.delegate = context.coordinator
        tv.font = UIFont.preferredFont(forTextStyle: .body)
        tv.adjustsFontForContentSizeCategory = true
        tv.backgroundColor = .clear
        tv.textContainerInset = UIEdgeInsets(top: 8, left: 12, bottom: 8, right: 12)
        tv.text = text
        controller.textView = tv
        return tv
    }

    func updateUIView(_ uiView: UITextView, context: Context) {
        if uiView.text != text {
            uiView.text = text
        }
        controller.textView = uiView
    }

    func makeCoordinator() -> Coordinator { Coordinator(text: $text) }

    final class Coordinator: NSObject, UITextViewDelegate {
        let text: Binding<String>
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
