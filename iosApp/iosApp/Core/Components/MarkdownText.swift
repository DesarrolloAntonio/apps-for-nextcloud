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
                // Con salto, no con espacio: la web de Deck enseña cada línea en la suya. Unidas con
                // espacio, una lista de enlaces de uno por línea salía como un solo párrafo corrido.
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

    /// El markdown **en línea** (negrita, cursiva, código, tachado, enlaces) lo pinta el propio
    /// sistema; aquí sólo se separan los bloques, que `Text` no sabe hacer.
    ///
    /// Antes esto era un parser a mano con expresiones regulares, y fallaba en lo que el de Apple
    /// resuelve solo: los enlaces `<https://…>` (lo que guarda la web de Deck al pegar una URL)
    /// salían en crudo, las URLs sueltas no se podían pulsar, un enlace seguido de una negrita se
    /// pintaba con sus corchetes y `snake_case` salía en cursiva.
    private func renderInlineText(_ text: String) -> Text {
        // `PreservingWhitespace`: el párrafo llega con sus saltos de línea y hay que respetarlos.
        let options = AttributedString.MarkdownParsingOptions(
            interpretedSyntax: .inlineOnlyPreservingWhitespace
        )
        guard let attributed = try? AttributedString(markdown: text, options: options) else {
            return Text(text)
        }
        return Text(attributed)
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
