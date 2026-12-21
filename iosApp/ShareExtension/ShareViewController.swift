import SwiftUI
import UIKit
import UniformTypeIdentifiers

/// The "NextcloudApps" entry in the iOS share sheet. It collects what is shared (a URL, a
/// text or both, with the page title if Safari sends it) and shows `ShareSheetView`.
///
/// It is the counterpart of the three Android sheets (`ShareTo*Activity`), but on iOS an app has only
/// one entry in the system sheet, so the destination (Deck, Notes, Bookmarks) is chosen inside.
final class ShareViewController: UIViewController {

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
        Task { @MainActor [weak self] in
            guard let self else { return }
            let shared = await SharedContent.load(from: extensionContext)
            let model = ShareSheetModel(shared: shared, destinations: ShareStore.readDestinations())
            let root = ShareSheetView(model: model, onDone: { [weak self] in self?.finish() })
            let host = UIHostingController(rootView: root)
            addChild(host)
            host.view.frame = view.bounds
            host.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            view.addSubview(host.view)
            host.didMove(toParent: self)
        }
    }

    private func finish() {
        extensionContext?.completeRequest(returningItems: nil)
    }
}

/// What arrives in the sheet, already separated: the first URL, the text and the title if there is one.
struct SharedContent {
    var url: String?
    var text: String
    var subject: String?

    /// The best title: the page's; otherwise what accompanies the URL; otherwise the first line.
    var suggestedTitle: String {
        if let subject, !subject.isEmpty { return subject }
        let rest = textWithoutURL
        if !rest.isEmpty { return String(rest.split(separator: "\n").first ?? "") }
        return url ?? String(text.split(separator: "\n").first ?? "")
    }

    var textWithoutURL: String {
        guard let url else { return text }
        return text.replacingOccurrences(of: url, with: "")
            .trimmingCharacters(in: CharacterSet.whitespacesAndNewlines.union(CharacterSet(charactersIn: ":-–—()")))
    }

    /// What goes into the note body or the card description: the text, and the URL if it was not in it.
    var body: String {
        guard let url, !text.contains(url) else { return text }
        return text.isEmpty ? url : "\(text)\n\(url)"
    }

    var isEmpty: Bool { url == nil && text.isEmpty }

    static func load(from context: NSExtensionContext?) async -> SharedContent {
        var url: String?
        var texts: [String] = []
        var subject: String?
        let items = (context?.inputItems as? [NSExtensionItem]) ?? []
        for item in items {
            if subject == nil, let title = item.attributedContentText?.string, !title.isEmpty, !title.hasPrefix("http") {
                subject = title
            }
            for provider in item.attachments ?? [] {
                if url == nil, provider.hasItemConformingToTypeIdentifier(UTType.url.identifier),
                   let value = try? await provider.loadItem(forTypeIdentifier: UTType.url.identifier),
                   let found = (value as? URL) ?? (value as? String).flatMap(URL.init(string:)),
                   !found.isFileURL {
                    url = found.absoluteString
                } else if provider.hasItemConformingToTypeIdentifier(UTType.plainText.identifier),
                          let value = try? await provider.loadItem(forTypeIdentifier: UTType.plainText.identifier),
                          let text = value as? String {
                    texts.append(text)
                }
            }
        }
        var text = texts.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
        // Some apps send the URL only inside the text.
        if url == nil, let match = text.range(of: #"https?://\S+"#, options: .regularExpression) {
            url = withoutSentencePunctuation(String(text[match]))
        }
        // Without tracking parameters, in the URL and inside the text (see `withoutTracking`).
        if let raw = url {
            let cleanURL = withoutTracking(raw)
            text = text.replacingOccurrences(of: raw, with: cleanURL)
            url = cleanURL
        }
        if text.isEmpty, let url { text = url }
        return SharedContent(url: url, text: text, subject: subject)
    }

    /// Without the punctuation stuck to the end, which belongs to the sentence and not to the link. A closing bracket
    /// is of the link if it was opened in it: `…/wiki/Blade_Runner_(film)`. Same as Android (`SharedText.kt`).
    static func withoutSentencePunctuation(_ raw: String) -> String {
        var url = raw
        while let last = url.last {
            let belongsToSentence = switch last {
            case ")": url.filter { $0 == ")" }.count > url.filter { $0 == "(" }.count
            case "]": url.filter { $0 == "]" }.count > url.filter { $0 == "[" }.count
            default: ".,;:!?\"'".contains(last)
            }
            guard belongsToSentence else { break }
            url.removeLast()
        }
        return url
    }

    /// The URL without `utm_*`, `fbclid`... Safari adds `utm_campaign=safari_share_1` to everything it
    /// shares, and that must not be saved in the card or the bookmark. Same as Android's
    /// `withoutTracking` (`SharedText.kt`).
    static func withoutTracking(_ url: String) -> String {
        let tracking: Set<String> = ["fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid", "igshid"]
        let parts = url.split(separator: "#", maxSplits: 1, omittingEmptySubsequences: false)
        let beforeHash = String(parts[0])
        let fragment = parts.count > 1 ? "#" + parts[1] : ""
        guard let queryAt = beforeHash.firstIndex(of: "?") else { return url }
        let base = String(beforeHash[..<queryAt])
        let kept = beforeHash[beforeHash.index(after: queryAt)...].split(separator: "&").filter { param in
            let name = param.split(separator: "=", maxSplits: 1).first.map { $0.lowercased() } ?? ""
            return !name.hasPrefix("utm_") && !tracking.contains(name)
        }
        return (kept.isEmpty ? base : base + "?" + kept.joined(separator: "&")) + fragment
    }
}

/// The title of a page when the source app does not send it. It never makes the user wait: 2.5 s at
/// most, and any failure is `nil` (see `fetchLinkTitle` on Android).
enum LinkTitle {
    private static let maxBytes = 128 * 1024
    private static let maxWait: TimeInterval = 2.5

    static func fetch(_ urlString: String) async -> String? {
        guard let url = URL(string: urlString), url.scheme?.hasPrefix("http") == true else { return nil }
        var request = URLRequest(url: url, timeoutInterval: maxWait)
        request.setValue("text/html", forHTTPHeaderField: "Accept")
        guard let (bytes, response) = try? await URLSession.shared.bytes(for: request) else { return nil }
        // Whatever is left is not downloaded: the link may be a film, and an extension has very little memory.
        defer { bytes.task.cancel() }
        guard (response as? HTTPURLResponse)?.statusCode ?? 0 < 300, response.mimeType?.contains("html") ?? true
        else { return nil }
        let data = await readHead(of: bytes)
        guard let html = String(data: data, encoding: .utf8) ?? String(data: data, encoding: .isoLatin1)
        else { return nil }
        return extract(from: html)
    }

    /// Up to `</head>`, which is where the title is. `timeoutInterval` only counts the time with nothing arriving.
    private static func readHead(of bytes: URLSession.AsyncBytes) async -> Data {
        let deadline = Date().addingTimeInterval(maxWait)
        let end = Data("</head>".utf8)
        var data = Data()
        do {
            for try await byte in bytes {
                data.append(byte)
                if data.count >= maxBytes || Date() > deadline { break }
                if byte == UInt8(ascii: ">"), data.suffix(end.count) == end { break }
            }
        } catch {
            // What has arrived may already have it.
        }
        return data
    }

    static func extract(from html: String) -> String? {
        let patterns = [
            #"<meta[^>]+property\s*=\s*["']og:title["'][^>]*content\s*=\s*["']([^"']*)["']"#,
            #"<meta[^>]+content\s*=\s*["']([^"']*)["'][^>]*property\s*=\s*["']og:title["']"#,
            #"<title[^>]*>([\s\S]*?)</title>"#
        ]
        for pattern in patterns {
            guard let regex = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive),
                  let match = regex.firstMatch(in: html, range: NSRange(html.startIndex..., in: html)),
                  let range = Range(match.range(at: 1), in: html) else { continue }
            let title = decode(String(html[range]))
                .replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
                .trimmingCharacters(in: .whitespacesAndNewlines)
            if !title.isEmpty { return title }
        }
        return nil
    }

    /// HTML entities by hand: `NSAttributedString` with HTML can only be used on the main thread,
    /// and this runs off it.
    private static func decode(_ text: String) -> String {
        guard text.contains("&"),
              let regex = try? NSRegularExpression(pattern: "&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp);")
        else { return text }
        var result = ""
        var last = text.startIndex
        for match in regex.matches(in: text, range: NSRange(text.startIndex..., in: text)) {
            guard let whole = Range(match.range, in: text), let name = Range(match.range(at: 1), in: text) else { continue }
            result += text[last..<whole.lowerBound]
            let entity = String(text[name])
            let named = ["amp": "&", "lt": "<", "gt": ">", "quot": "\"", "apos": "'", "nbsp": " "]
            if let value = named[entity] {
                result += value
            } else {
                let code = entity.hasPrefix("#x") ? UInt32(entity.dropFirst(2), radix: 16) : UInt32(entity.dropFirst())
                result += code.flatMap(Unicode.Scalar.init).map { String(Character($0)) } ?? String(text[whole])
            }
            last = whole.upperBound
        }
        return result + text[last...]
    }
}
