import SwiftUI
import UIKit
import UniformTypeIdentifiers

/// La entrada «NextcloudApps» de la hoja de compartir de iOS. Recoge lo compartido (una URL, un
/// texto o los dos, con el título de la página si Safari lo manda) y enseña `ShareSheetView`.
///
/// Es la pareja de las tres hojas de Android (`ShareTo*Activity`), pero en iOS una app sólo tiene
/// una entrada en la hoja del sistema, así que el destino (Deck, Notes, Bookmarks) se elige dentro.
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

/// Lo que llega en la hoja, ya separado: la primera URL, el texto y el título si lo hay.
struct SharedContent {
    var url: String?
    var text: String
    var subject: String?

    /// El mejor título: el de la página; si no, lo que acompaña a la URL; si no, la primera línea.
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

    /// Lo que va al cuerpo de la nota o la descripción de la tarjeta: el texto, y la URL si no iba en él.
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
        // Hay apps que mandan la URL sólo dentro del texto.
        if url == nil, let match = text.range(of: #"https?://\S+"#, options: .regularExpression) {
            url = String(text[match]).trimmingCharacters(in: CharacterSet(charactersIn: ".,;:!?)]\"'"))
        }
        // Sin parámetros de seguimiento, en la URL y dentro del texto (ver `withoutTracking`).
        if let raw = url {
            let cleanURL = withoutTracking(raw)
            text = text.replacingOccurrences(of: raw, with: cleanURL)
            url = cleanURL
        }
        if text.isEmpty, let url { text = url }
        return SharedContent(url: url, text: text, subject: subject)
    }

    /// La URL sin `utm_*`, `fbclid`… Safari añade `utm_campaign=safari_share_1` a todo lo que
    /// comparte, y acababa guardado en la tarjeta o el marcador. Igual que `withoutTracking` de
    /// Android (`SharedText.kt`).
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

/// El título de una página cuando la app de origen no lo manda. Nunca hace esperar: 2,5 s como
/// mucho, y cualquier fallo es `nil` (ver `fetchLinkTitle` en Android).
enum LinkTitle {
    static func fetch(_ urlString: String) async -> String? {
        guard let url = URL(string: urlString), url.scheme?.hasPrefix("http") == true else { return nil }
        var request = URLRequest(url: url, timeoutInterval: 2.5)
        request.setValue("text/html", forHTTPHeaderField: "Accept")
        guard let (data, response) = try? await URLSession.shared.data(for: request),
              (response as? HTTPURLResponse)?.statusCode ?? 0 < 300,
              let html = String(data: data.prefix(128 * 1024), encoding: .utf8)
                ?? String(data: data.prefix(128 * 1024), encoding: .isoLatin1) else { return nil }
        return extract(from: html)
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

    /// Las entidades HTML a mano: `NSAttributedString` con HTML sólo se puede usar en el hilo
    /// principal, y esto corre fuera.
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
