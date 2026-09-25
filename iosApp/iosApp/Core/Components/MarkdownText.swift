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

    private func parseBlocks() -> [Block] {
        var blocks: [Block] = []
        let lines = content.components(separatedBy: "\n")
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
                    if quoteLine.hasPrefix(">") {
                        let text = String(quoteLine.dropFirst()).trimmingCharacters(in: .whitespaces)
                        quoteLines.append(text)
                        i += 1
                    } else if quoteLine.isEmpty && !quoteLines.isEmpty {
                        break
                    } else {
                        break
                    }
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
            if let _ = trimmed.firstMatch(of: /^\d+\.\s+/) {
                var items: [String] = []
                while i < lines.count {
                    let itemLine = lines[i].trimmingCharacters(in: .whitespaces)
                    if let match = itemLine.firstMatch(of: /^\d+\.\s+(.+)$/) {
                        items.append(String(match.1))
                        i += 1
                    } else {
                        break
                    }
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
                   pTrimmed.firstMatch(of: /^\d+\.\s+/) != nil {
                    break
                }
                paragraphLines.append(pLine)
                i += 1
            }
            if paragraphLines.isEmpty {
                // IOS-1: sin esto la app SE CONGELA.
                //
                // Las viñetas se detectan con "- " / "* " (CON espacio), pero este recolector corta
                // con "-", "*" y "#" (SIN espacio). Una línea como `**Bold**`, `#tag` o `-guion` no
                // encaja en ninguna rama de bloque, llega aquí, corta el párrafo en la primera
                // vuelta y deja `paragraphLines` vacío… sin haber incrementado `i`. El bucle
                // exterior vuelve a la misma línea para siempre y el hilo principal se queda
                // girando: pantalla congelada, hay que matar la app.
                //
                // La regla es simple: cada vuelta tiene que consumir al menos una línea. Si ninguna
                // rama la reclamó, se emite tal cual como párrafo.
                blocks.append(.paragraph(text: line))
                i += 1
            } else {
                blocks.append(.paragraph(text: paragraphLines.joined(separator: " ")))
            }
        }

        return blocks
    }

    // MARK: - Block Rendering

    @ViewBuilder
    private func renderBlock(_ block: Block) -> some View {
        switch block {
        case .heading(let level, let text):
            renderInlineText(text)
                .font(fontForHeading(level))
                .fontWeight(.bold)

        case .paragraph(let text):
            renderInlineText(text)
                .font(.body)

        case .bulletList(let items):
            VStack(alignment: .leading, spacing: 4) {
                ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                    HStack(alignment: .top, spacing: 8) {
                        Text("•")
                            .font(.body)
                        renderInlineText(item)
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
                        renderInlineText(item)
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
                        renderInlineText(item.text)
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
                renderInlineText(text)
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

    private func renderInlineText(_ text: String) -> Text {
        parseInlineElements(text)
    }

    private func parseInlineElements(_ text: String) -> Text {
        var result = Text("")
        var remaining = text

        while !remaining.isEmpty {
            // Try to find the next inline element
            var foundMatch = false

            // Strikethrough ~~text~~
            if let range = remaining.range(of: "~~") {
                let prefix = String(remaining[..<range.lowerBound])
                if !prefix.isEmpty {
                    result = Text("\(result)\(parseBasicInline(prefix))")
                }

                let afterOpen = String(remaining[range.upperBound...])
                if let closeRange = afterOpen.range(of: "~~") {
                    let strikeText = String(afterOpen[..<closeRange.lowerBound])
                    result = Text("\(result)\(parseBasicInline(strikeText).strikethrough())")
                    remaining = String(afterOpen[closeRange.upperBound...])
                    foundMatch = true
                } else {
                    result = Text("\(result)\(Text("~~"))")
                    remaining = afterOpen
                    foundMatch = true
                }
            }

            if !foundMatch {
                result = Text("\(result)\(parseBasicInline(remaining))")
                break
            }
        }

        return result
    }

    private func parseBasicInline(_ text: String) -> Text {
        var result = Text("")
        var remaining = text

        while !remaining.isEmpty {
            var foundMatch = false

            // Bold **text** or __text__
            if let match = remaining.firstMatch(of: /\*\*(.+?)\*\*/) {
                let prefix = String(remaining[..<match.range.lowerBound])
                if !prefix.isEmpty {
                    result = Text("\(result)\(parseInlineCode(prefix))")
                }
                result = Text("\(result)\(Text(String(match.1)).bold())")
                remaining = String(remaining[match.range.upperBound...])
                foundMatch = true
            } else if let match = remaining.firstMatch(of: /__(.+?)__/) {
                let prefix = String(remaining[..<match.range.lowerBound])
                if !prefix.isEmpty {
                    result = Text("\(result)\(parseInlineCode(prefix))")
                }
                result = Text("\(result)\(Text(String(match.1)).bold())")
                remaining = String(remaining[match.range.upperBound...])
                foundMatch = true
            }
            // Inline code `code`
            else if let match = remaining.firstMatch(of: /`([^`]+)`/) {
                let prefix = String(remaining[..<match.range.lowerBound])
                if !prefix.isEmpty {
                    result = Text("\(result)\(Text(prefix))")
                }
                result = Text("\(result)\(Text(String(match.1)))")
                    .font(.system(.body, design: .monospaced))
                    .foregroundColor(.secondary)
                remaining = String(remaining[match.range.upperBound...])
                foundMatch = true
            }
            // Link [text](url)
            else if let match = remaining.firstMatch(of: /\[([^\]]+)\]\(([^)]+)\)/) {
                let prefix = String(remaining[..<match.range.lowerBound])
                if !prefix.isEmpty {
                    result = Text("\(result)\(Text(prefix))")
                }
                let linkText = String(match.1)
                let urlString = String(match.2)
                if let url = URL(string: urlString) {
                    result = Text("\(result)\(Text(.init("[\(linkText)](\(url.absoluteString))")))")
                } else {
                    result = Text("\(result)\(Text(linkText).foregroundColor(.blue))")
                }
                remaining = String(remaining[match.range.upperBound...])
                foundMatch = true
            }
            // Italic *text* - single asterisk (checked after bold to avoid conflicts)
            else if let match = remaining.firstMatch(of: /\*([^*]+)\*/) {
                let prefix = String(remaining[..<match.range.lowerBound])
                if !prefix.isEmpty {
                    result = Text("\(result)\(Text(prefix))")
                }
                result = Text("\(result)\(Text(String(match.1)).italic())")
                remaining = String(remaining[match.range.upperBound...])
                foundMatch = true
            }
            // Italic _text_ - single underscore
            else if let match = remaining.firstMatch(of: /_([^_]+)_/) {
                let prefix = String(remaining[..<match.range.lowerBound])
                if !prefix.isEmpty {
                    result = Text("\(result)\(Text(prefix))")
                }
                result = Text("\(result)\(Text(String(match.1)).italic())")
                remaining = String(remaining[match.range.upperBound...])
                foundMatch = true
            }

            if !foundMatch {
                result = Text("\(result)\(Text(remaining))")
                break
            }
        }

        return result
    }

    private func parseInlineCode(_ text: String) -> Text {
        var result = Text("")
        var remaining = text

        while !remaining.isEmpty {
            if let match = remaining.firstMatch(of: /`([^`]+)`/) {
                let prefix = String(remaining[..<match.range.lowerBound])
                if !prefix.isEmpty {
                    result = Text("\(result)\(Text(prefix))")
                }
                result = Text("\(result)\(Text(String(match.1)))")
                    .font(.system(.body, design: .monospaced))
                    .foregroundColor(.secondary)
                remaining = String(remaining[match.range.upperBound...])
            } else {
                result = Text("\(result)\(Text(remaining))")
                break
            }
        }

        return result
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
