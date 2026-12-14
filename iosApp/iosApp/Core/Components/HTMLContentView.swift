import SwiftUI

/// A view that renders HTML content using iOS native NSAttributedString for text
/// and AsyncImage for images
struct HTMLContentView: View {
    let html: String
    /// URLs that the header is already drawing and that must be removed from the body.
    ///
    /// It is a **list**, not a single URL: the server injects the `enclosure` preferentially and only falls back
    /// to `media:thumbnail`, while the client prefers the `thumbnail` for the header. If the article carries both
    /// and they differ, comparing against only one did not match and they showed up stacked: header
    /// (thumbnail) + injected image (enclosure).
    var featuredImageURLs: [String] = []

    /// Parsed content segments (text blocks and images)
    private var segments: [ContentSegment] {
        ContentSegment.parse(html, removingFeaturedImages: featuredImageURLs)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            ForEach(segments.indices, id: \.self) { index in
                switch segments[index] {
                case .text(let htmlBlock):
                    NativeHTMLText(html: htmlBlock)

                case .image(let url, let alt):
                    if isValidContentImage(url) {
                        AsyncImage(url: URL(string: url)) { phase in
                            switch phase {
                            case .empty:
                                Rectangle()
                                    .fill(Color.gray.opacity(0.1))
                                    .aspectRatio(16/9, contentMode: .fit)
                                    .overlay { ProgressView() }
                                    .clipShape(RoundedRectangle(cornerRadius: 8))
                            case .success(let image):
                                image
                                    .resizable()
                                    .aspectRatio(contentMode: .fit)
                                    .clipShape(RoundedRectangle(cornerRadius: 8))
                            case .failure:
                                if let altText = alt, !altText.isEmpty {
                                    Text(altText)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                        .italic()
                                } else {
                                    EmptyView()
                                }
                            @unknown default:
                                EmptyView()
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 4)
                    }
                }
            }
        }
    }

    /// Filter out tracking pixels
    private func isValidContentImage(_ url: String) -> Bool {
        let lowercaseUrl = url.lowercased()
        let invalidPatterns = [
            "tracking", "pixel", "beacon", "analytics",
            "1x1", "spacer", "blank", "transparent",
            "feedburner", "feedproxy", "stat", "counter"
        ]
        for pattern in invalidPatterns {
            if lowercaseUrl.contains(pattern) { return false }
        }
        return lowercaseUrl.hasPrefix("http")
    }
}

// MARK: - Native HTML Text View

/// Uses iOS native NSAttributedString to render HTML with full formatting support
struct NativeHTMLText: View {
    let html: String

    @Environment(\.colorScheme) private var colorScheme
    @State private var attributedString: AttributedString?
    @State private var isLoading = true

    var body: some View {
        Group {
            if let attributed = attributedString {
                Text(attributed)
                    .lineSpacing(6)
                    .fixedSize(horizontal: false, vertical: true)
            } else if isLoading {
                Text(stripHTML(html))
                    .lineSpacing(6)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        // This is where it is really needed: it is the default render of a note body and of the News detail. The
        // `.textSelection` of the plain `Text` in NoteEditorView only applies to the "View source" mode, which
        // almost nobody opens.
        .textSelection(.enabled)
        // The key used to be only the color scheme, so if the HTML changed (the News detail first draws the
        // truncated body from the list and then the full one arrives) the first parse stayed on screen: the article
        // stayed on its first sentence.
        .task(id: "\(colorScheme)|\(html.hashValue)") {
            attributedString = await parseHTML(html, isDarkMode: colorScheme == .dark)
            isLoading = false
        }
    }

    /// Parse HTML using iOS native NSAttributedString on background thread
    private func parseHTML(_ html: String, isDarkMode: Bool) async -> AttributedString? {
        // Colors based on color scheme
        let textColor = isDarkMode ? "#FFFFFF" : "#000000"
        let secondaryTextColor = isDarkMode ? "#A0A0A0" : "#666666"
        let codeBackground = isDarkMode ? "#2C2C2E" : "#F5F5F5"
        let linkColor = "#007AFF"
        let borderColor = isDarkMode ? "#555555" : "#888888"

        // Wrap in basic HTML structure with styling
        let styledHTML = """
        <html>
        <head>
        <style>
        body {
            font-family: -apple-system, system-ui;
            font-size: 17px;
            line-height: 1.6;
            color: \(textColor);
        }
        h1 { font-size: 28px; font-weight: bold; margin: 20px 0 12px 0; }
        h2 { font-size: 22px; font-weight: bold; margin: 28px 0 12px 0; }
        h3 { font-size: 20px; font-weight: 600; margin: 16px 0 8px 0; }
        h4, h5, h6 { font-size: 17px; font-weight: 600; margin: 14px 0 6px 0; }
        p { margin: 0 0 16px 0; }
        br { display: block; margin: 8px 0; content: ""; }
        a { color: \(linkColor); }
        blockquote {
            border-left: 3px solid \(borderColor);
            padding-left: 12px;
            margin: 8px 0;
            color: \(secondaryTextColor);
        }
        pre, code {
            font-family: Menlo, monospace;
            font-size: 15px;
            background-color: \(codeBackground);
        }
        ul, ol { margin: 8px 0 24px 0; padding-left: 20px; }
        li { margin: 4px 0; }
        </style>
        </head>
        <body>\(html)</body>
        </html>
        """

        return await Task.detached {
            // Preprocess: add line breaks before headers to simulate margins
            let processedHTML = styledHTML
                .replacingOccurrences(of: "<h1", with: "<br><br><h1")
                .replacingOccurrences(of: "<h2", with: "<br><br><h2")
                .replacingOccurrences(of: "<h3", with: "<br><h3")

            guard let data = processedHTML.data(using: .utf8) else { return nil }

            do {
                let nsAttributed = try NSAttributedString(
                    data: data,
                    options: [
                        .documentType: NSAttributedString.DocumentType.html,
                        .characterEncoding: String.Encoding.utf8.rawValue
                    ],
                    documentAttributes: nil
                )

                return AttributedString(nsAttributed)
            } catch {
                return nil
            }
        }.value
    }

    private func stripHTML(_ html: String) -> String {
        html.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            .replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&amp;", with: "&")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

// MARK: - Content Segment

enum ContentSegment {
    case text(String)
    case image(url: String, alt: String?)

    /// Parse HTML into segments, separating images from text.
    /// Optionally removes the first image matching any of the featured image URLs.
    static func parse(_ html: String, removingFeaturedImages featuredImageURLs: [String] = []) -> [ContentSegment] {
        var segments: [ContentSegment] = []

        let imgPattern = try? NSRegularExpression(
            pattern: "<img[^>]+src\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>",
            options: [.caseInsensitive, .dotMatchesLineSeparators]
        )

        guard let regex = imgPattern else {
            return [.text(html)]
        }

        let nsString = html as NSString
        let range = NSRange(location: 0, length: nsString.length)
        let matches = regex.matches(in: html, options: [], range: range)

        var lastIndex = 0

        for match in matches {
            // Add text before this image
            if match.range.location > lastIndex {
                let textRange = NSRange(location: lastIndex, length: match.range.location - lastIndex)
                let textBefore = nsString.substring(with: textRange)
                let trimmed = textBefore.trimmingCharacters(in: .whitespacesAndNewlines)
                if !trimmed.isEmpty && !isEmptyHTML(trimmed) {
                    segments.append(.text(textBefore))
                }
            }

            // Extract image URL and alt
            if match.numberOfRanges > 1 {
                let urlRange = match.range(at: 1)
                let imageUrl = nsString.substring(with: urlRange)

                // Extract alt text
                let matchString = nsString.substring(with: match.range)
                let alt = extractAttribute(from: matchString, name: "alt")

                segments.append(.image(url: imageUrl, alt: alt))
            }

            lastIndex = match.range.location + match.range.length
        }

        // Add remaining text after last image
        if lastIndex < nsString.length {
            let remainingText = nsString.substring(from: lastIndex)
            let trimmed = remainingText.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmed.isEmpty && !isEmptyHTML(trimmed) {
                segments.append(.text(remainingText))
            }
        }

        // If no images found, return the whole HTML as text
        if segments.isEmpty {
            segments.append(.text(html))
        }

        // Remove duplicate featured image from body
        let featuredPaths = Set(
            featuredImageURLs.filter { !$0.isEmpty }.map { extractImagePath($0) }
        )
        if !featuredPaths.isEmpty {
            if let firstImageIndex = segments.firstIndex(where: {
                if case .image = $0 { return true }
                return false
            }) {
                if case .image(let url, _) = segments[firstImageIndex],
                   featuredPaths.contains(extractImagePath(url)) {
                    segments.remove(at: firstImageIndex)
                }
            }
        }

        return segments
    }

    /// Extracts path from URL ignoring query params and protocol for comparison
    private static func extractImagePath(_ url: String) -> String {
        var path = url
        if let range = path.range(of: "://") {
            path = String(path[range.upperBound...])
        }
        if let queryIndex = path.firstIndex(of: "?") {
            path = String(path[..<queryIndex])
        }
        if let hashIndex = path.firstIndex(of: "#") {
            path = String(path[..<hashIndex])
        }
        while path.hasSuffix("/") { path.removeLast() }
        return path.lowercased()
    }

    private static func extractAttribute(from tag: String, name: String) -> String? {
        let pattern = "\(name)\\s*=\\s*[\"']([^\"']+)[\"']"
        guard let regex = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive),
              let match = regex.firstMatch(in: tag, range: NSRange(tag.startIndex..., in: tag)),
              match.numberOfRanges >= 2,
              let valueRange = Range(match.range(at: 1), in: tag) else {
            return nil
        }
        return String(tag[valueRange])
    }

    private static func isEmptyHTML(_ html: String) -> Bool {
        let stripped = html
            .replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            .replacingOccurrences(of: "&nbsp;", with: " ")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return stripped.isEmpty
    }
}

// MARK: - Preview

#Preview {
    ScrollView {
        HTMLContentView(html: """
            <h1>Main Title</h1>
            <p>This is a paragraph with <strong>bold</strong> and <em>italic</em> text.</p>
            <p>Here's a paragraph with a <a href="https://example.com">link</a> in it.</p>
            <img src="https://picsum.photos/800/400" alt="Sample image">
            <h2>Section Header</h2>
            <p>More content after the image.</p>
            <ul>
                <li>First item</li>
                <li>Second item</li>
            </ul>
            <blockquote>This is a quote.</blockquote>
        """)
        .padding()
    }
}
