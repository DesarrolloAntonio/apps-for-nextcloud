import SwiftUI

/// A SwiftUI view that renders Markdown text with support for strikethrough (~~text~~)
/// and other standard Markdown features like headings, bold, italic, links, etc.
struct MarkdownText: View {
    @Environment(\.appAccent) private var accent
    private let content: String

    init(_ content: String) {
        self.content = content
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(Array(parseBlocks().enumerated()), id: \.offset) { _, block in
                renderBlock(block)
            }
        }
    }

    // MARK: - Block Types

    private enum Block {
        case heading(level: Int, text: String)
        case paragraph(text: String)
        case bulletList(items: [String])
        case numberedList(items: [String])
        case checkboxList(items: [(checked: Bool, text: String)])
        case blockquote(text: String)
        case codeBlock(code: String)
        case horizontalRule
    }

    // MARK: - Block Parsing

    /// The text of a numbered list item, or `nil` if the line is not one.
    ///
    /// It is the only judge of what a numbered item is: the check that starts a list and the one that takes its lines
    /// have to agree, or a line that starts a list and is never taken leaves `parseBlocks` turning forever.
    private func numberedItem(_ trimmedLine: String) -> String? {
        trimmedLine.firstMatch(of: /^\d+\.\s+(.+)$/).map { String($0.1) }
    }

    /// Every pass of the outer loop has to take at least one line, or it spins forever on the main thread.
    private func parseBlocks() -> [Block] {
        var blocks: [Block] = []
        // By any line break, not only "\n": a description can come from Windows or be pasted with Unicode separators,
        // and one left inside a line is something `.` does not match.
        let lines = content
            .replacingOccurrences(of: "\r\n", with: "\n")
            .components(separatedBy: .newlines)
        var i = 0

        while i < lines.count {
            let line = lines[i]
            let trimmed = line.trimmingCharacters(in: .whitespaces)

            // Empty line
            if trimmed.isEmpty {
                i += 1
                continue
            }

            // Horizontal rule
            if trimmed.allSatisfy({ $0 == "-" || $0 == "*" || $0 == "_" }) && trimmed.count >= 3 {
                blocks.append(.horizontalRule)
                i += 1
                continue
            }

            // Heading
            if let headingMatch = trimmed.firstMatch(of: /^(#{1,6})\s+(.+)$/) {
                let level = headingMatch.1.count
                let text = String(headingMatch.2)
                blocks.append(.heading(level: level, text: text))
                i += 1
                continue
            }

            // Code block
            if trimmed.hasPrefix("```") {
                var codeLines: [String] = []
                i += 1
                while i < lines.count && !lines[i].trimmingCharacters(in: .whitespaces).hasPrefix("```") {
                    codeLines.append(lines[i])
                    i += 1
                }
                blocks.append(.codeBlock(code: codeLines.joined(separator: "\n")))
                i += 1
                continue
            }

            // Blockquote
            if trimmed.hasPrefix(">") {
                var quoteLines: [String] = []
                while i < lines.count {
                    let quoteLine = lines[i].trimmingCharacters(in: .whitespaces)
                    guard quoteLine.hasPrefix(">") else { break }
                    quoteLines.append(String(quoteLine.dropFirst()).trimmingCharacters(in: .whitespaces))
                    i += 1
                }
                blocks.append(.blockquote(text: quoteLines.joined(separator: "\n")))
                continue
            }

            // Checkbox list
            if trimmed.hasPrefix("- [ ]") || trimmed.hasPrefix("- [x]") || trimmed.hasPrefix("- [X]") {
                var items: [(checked: Bool, text: String)] = []
                while i < lines.count {
                    let itemLine = lines[i].trimmingCharacters(in: .whitespaces)
                    if itemLine.hasPrefix("- [ ]") {
                        items.append((false, String(itemLine.dropFirst(5)).trimmingCharacters(in: .whitespaces)))
                        i += 1
                    } else if itemLine.hasPrefix("- [x]") || itemLine.hasPrefix("- [X]") {
                        items.append((true, String(itemLine.dropFirst(5)).trimmingCharacters(in: .whitespaces)))
                        i += 1
                    } else {
                        break
                    }
                }
                blocks.append(.checkboxList(items: items))
                continue
            }

            // Bullet list
            if trimmed.hasPrefix("- ") || trimmed.hasPrefix("* ") {
                var items: [String] = []
                while i < lines.count {
                    let itemLine = lines[i].trimmingCharacters(in: .whitespaces)
                    if itemLine.hasPrefix("- ") {
                        items.append(String(itemLine.dropFirst(2)))
                        i += 1
                    } else if itemLine.hasPrefix("* ") {
                        items.append(String(itemLine.dropFirst(2)))
                        i += 1
                    } else {
                        break
                    }
                }
                blocks.append(.bulletList(items: items))
                continue
            }

            // Numbered list
            if numberedItem(trimmed) != nil {
                var items: [String] = []
                while i < lines.count, let item = numberedItem(lines[i].trimmingCharacters(in: .whitespaces)) {
                    items.append(item)
                    i += 1
                }
                blocks.append(.numberedList(items: items))
                continue
            }

            // Paragraph (collect consecutive non-empty lines)
            var paragraphLines: [String] = []
            while i < lines.count {
                let pLine = lines[i]
                let pTrimmed = pLine.trimmingCharacters(in: .whitespaces)
                if pTrimmed.isEmpty || pTrimmed.hasPrefix("#") || pTrimmed.hasPrefix("-") ||
                   pTrimmed.hasPrefix("*") || pTrimmed.hasPrefix(">") || pTrimmed.hasPrefix("```") ||
                   numberedItem(pTrimmed) != nil {
                    break
                }
                paragraphLines.append(pLine)
                i += 1
            }
            if paragraphLines.isEmpty {
                // The branches above need "- " / "* " WITH a space, but this collector stops at "-", "*" and "#"
                // WITHOUT one: lines such as `**Bold**`, `#tag` or `-dash` get here with `paragraphLines` empty and
                // `i` unchanged. They are emitted as is, as a paragraph.
                blocks.append(.paragraph(text: line))
                i += 1
            } else {
                // With a line break, not a space: the Deck web shows each line on its own. Joined with a space, a list
                // of links, one per line, would come out as a single run-on paragraph.
                blocks.append(.paragraph(text: paragraphLines.joined(separator: "\n")))
            }
        }

        return blocks
    }

    // MARK: - Block Rendering

    @ViewBuilder
    private func renderBlock(_ block: Block) -> some View {
        switch block {
        case .heading(let level, let text):
            Text(Self.inline(text))
                .font(fontForHeading(level))
                .fontWeight(.bold)

        case .paragraph(let text):
            Text(Self.inline(text))
                .font(.body)

        case .bulletList(let items):
            VStack(alignment: .leading, spacing: 4) {
                ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                    HStack(alignment: .top, spacing: 8) {
                        Text("•")
                            .font(.body)
                        Text(Self.inline(item))
                            .font(.body)
                    }
                }
            }

        case .numberedList(let items):
            VStack(alignment: .leading, spacing: 4) {
                ForEach(Array(items.enumerated()), id: \.offset) { index, item in
                    HStack(alignment: .top, spacing: 8) {
                        Text("\(index + 1).")
                            .font(.body)
                            .foregroundStyle(.secondary)
                        Text(Self.inline(item))
                            .font(.body)
                    }
                }
            }

        case .checkboxList(let items):
            VStack(alignment: .leading, spacing: 4) {
                ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                    HStack(alignment: .top, spacing: 8) {
                        Image(systemName: item.checked ? "checkmark.square.fill" : "square")
                            .font(.body)
                            .foregroundStyle(item.checked ? accent : .secondary)
                        Text(Self.inline(item.text))
                            .font(.body)
                            .strikethrough(item.checked, color: .secondary)
                            .foregroundStyle(item.checked ? .secondary : .primary)
                    }
                }
            }

        case .blockquote(let text):
            HStack(spacing: 8) {
                Rectangle()
                    .fill(Color.secondary.opacity(0.3))
                    .frame(width: 3)
                Text(Self.inline(text))
                    .font(.body)
                    .italic()
                    .foregroundStyle(.secondary)
            }
            .padding(.leading, 8)

        case .codeBlock(let code):
            Text(code)
                .font(.system(.body, design: .monospaced))
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Color(.tertiarySystemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 8))

        case .horizontalRule:
            Divider()
                .padding(.vertical, 8)
        }
    }

    private func fontForHeading(_ level: Int) -> Font {
        switch level {
        case 1: return .title
        case 2: return .title2
        case 3: return .title3
        case 4: return .headline
        case 5: return .subheadline
        default: return .body
        }
    }

    // MARK: - Inline Text Rendering

    /// The **inline** markdown (bold, italic, code, strikethrough, links) is parsed by the system; here only the
    /// blocks are split, which `Text` cannot do. Apple's parser also handles `<https://…>` links (what the Deck
    /// web stores when pasting a URL) and leaves `snake_case` alone.
    static func inline(_ text: String) -> AttributedString {
        // `PreservingWhitespace`: the paragraph arrives with its line breaks and they must be kept.
        let options = AttributedString.MarkdownParsingOptions(
            interpretedSyntax: .inlineOnlyPreservingWhitespace
        )
        guard let attributed = try? AttributedString(markdown: text, options: options) else {
            return AttributedString(text)
        }
        return attributed
    }
}

// MARK: - Preview

#Preview("Markdown Examples") {
    ScrollView {
        VStack(alignment: .leading, spacing: 20) {
            MarkdownText("""
            # Heading 1
            ## Heading 2
            ### Heading 3

            This is a paragraph with **bold**, *italic*, and ~~strikethrough~~ text.

            - Bullet item 1
            - Bullet item 2
            - Bullet item 3

            1. Numbered item
            2. Another item
            3. Third item

            - [ ] Unchecked task
            - [x] Checked task

            > This is a blockquote

            Here is some `inline code` in a sentence.

            ```
            Code block example
            let x = 42
            ```

            [Link to Apple](https://apple.com)
            """)
        }
        .padding()
    }
}
