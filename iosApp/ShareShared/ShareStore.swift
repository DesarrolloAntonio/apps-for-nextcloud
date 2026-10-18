import Foundation

/// Lo que comparten la app y la extensión de compartir: dos ficheros JSON y unas preferencias en el
/// contenedor del App Group. Este fichero está en los dos targets.
///
/// La extensión **no** enlaza el framework de Kotlin, ni abre Room, ni lee el llavero —una extensión
/// tiene poca memoria y tiene que abrirse al momento—, así que no puede guardar nada por sí misma:
/// - `share-destinations.json` lo escribe la app (`ShareExtensionBridge`) con los tableros, listas,
///   tarjetas, categorías, notas y carpetas de la caché, para que la hoja los enseñe sin red.
/// - `share-queue.json` lo escribe la extensión con lo que el usuario guarda, y la app lo pasa a
///   Room al volver a primer plano; desde ahí lo sube la cola offline de siempre.
///
/// El formato es el de `ShareExtensionContract.kt` (core/domain): si se cambia un campo aquí, se
/// cambia allí, y su test (`ShareExtensionContractTest`) usa estos mismos JSON.
enum ShareStore {

    static let appGroup = "group.com.desarrollodroide.nextcloudapps"

    static var container: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroup)
    }

    static var defaults: UserDefaults? { UserDefaults(suiteName: appGroup) }

    private static var destinationsURL: URL? { container?.appendingPathComponent("share-destinations.json") }
    private static var queueURL: URL? { container?.appendingPathComponent("share-queue.json") }

    // MARK: - Destinos (los escribe la app, los lee la extensión)

    enum Target: String, CaseIterable, Codable, Identifiable {
        case deck, notes, bookmarks
        var id: String { rawValue }

        var title: String {
            switch self {
            case .deck: "Deck"
            case .notes: "Notes"
            case .bookmarks: "Bookmarks"
            }
        }

        var systemImage: String {
            switch self {
            case .deck: "rectangle.split.3x1.fill"
            case .notes: "note.text"
            case .bookmarks: "bookmark.fill"
            }
        }
    }

    struct Ref: Codable, Hashable, Identifiable {
        let id: Int
        let title: String
    }

    struct Stack: Codable, Hashable, Identifiable {
        let id: Int
        let title: String
        let cards: [Ref]
    }

    struct Board: Codable, Hashable, Identifiable {
        let id: Int
        let title: String
        let color: String?
        let stacks: [Stack]
    }

    struct NoteRef: Codable, Hashable, Identifiable {
        let id: Int
        let title: String
        let category: String
    }

    struct Folder: Codable, Hashable, Identifiable {
        let id: Int
        let title: String
        let depth: Int
    }

    struct Destinations: Codable {
        let account: String
        let boards: [Board]
        let categories: [String]
        let notes: [NoteRef]
        let folders: [Folder]
    }

    static func readDestinations() -> Destinations? {
        guard let url = destinationsURL, let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(Destinations.self, from: data)
    }

    /// `nil` = sin sesión: se borra, y la extensión pide abrir la app para entrar.
    static func writeDestinations(json: String?) {
        guard let url = destinationsURL else { return }
        if let json, let data = json.data(using: .utf8) {
            try? data.write(to: url, options: .atomic)
        } else {
            try? FileManager.default.removeItem(at: url)
        }
    }

    // MARK: - Cola (la escribe la extensión, la vacía la app)

    struct QueueItem: Codable, Identifiable {
        var id = UUID().uuidString
        let account: String
        let target: String
        var append = false
        var title = ""
        var text = ""
        var url: String?
        var boardId: Int?
        var stackId: Int?
        var cardId: Int?
        var category = ""
        var noteId: Int?
        var folderId: Int?
    }

    private struct Queue: Codable {
        var items: [QueueItem]
    }

    static func enqueue(_ item: QueueItem) throws {
        try updateQueue { $0.append(item) }
    }

    /// Lo que hay en la cola ahora mismo.
    static func queuedItems() -> [QueueItem] {
        guard let url = queueURL else { return [] }
        var items: [QueueItem] = []
        coordinate(url, writing: false) { url in
            items = (try? Data(contentsOf: url)).flatMap { try? JSONDecoder().decode(Queue.self, from: $0) }?.items ?? []
        }
        return items
    }

    /// Un solo elemento con la forma de la cola, para importarlo por separado.
    static func queueJSON(of item: QueueItem) -> String? {
        (try? JSONEncoder().encode(Queue(items: [item]))).flatMap { String(data: $0, encoding: .utf8) }
    }

    static func removeFromQueue(ids: Set<String>) {
        guard !ids.isEmpty else { return }
        try? updateQueue { items in items.removeAll { ids.contains($0.id) } }
    }

    private static func updateQueue(_ change: (inout [QueueItem]) -> Void) throws {
        guard let url = queueURL else { throw CocoaError(.fileNoSuchFile) }
        var failure: Error?
        coordinate(url, writing: true) { url in
            var queue = (try? Data(contentsOf: url)).flatMap { try? JSONDecoder().decode(Queue.self, from: $0) }
                ?? Queue(items: [])
            change(&queue.items)
            do {
                try JSONEncoder().encode(queue).write(to: url, options: .atomic)
            } catch {
                failure = error
            }
        }
        if let failure { throw failure }
    }

    /// La app y la extensión son dos procesos: sin coordinar, una escritura podía pisar a la otra.
    private static func coordinate(_ url: URL, writing: Bool, _ block: (URL) -> Void) {
        let coordinator = NSFileCoordinator()
        var error: NSError?
        if writing {
            coordinator.coordinate(writingItemAt: url, options: .forMerging, error: &error, byAccessor: block)
        } else {
            coordinator.coordinate(readingItemAt: url, options: [], error: &error, byAccessor: block)
        }
    }

    // MARK: - Preferencias

    /// Qué destinos salen en la hoja (Ajustes › Share from other apps). Por defecto, todos.
    static func isEnabled(_ target: Target) -> Bool {
        defaults?.object(forKey: "share.enabled.\(target.rawValue)") as? Bool ?? true
    }

    static func setEnabled(_ target: Target, _ enabled: Bool) {
        defaults?.set(enabled, forKey: "share.enabled.\(target.rawValue)")
    }

    /// El último destino usado en cada uno: la hoja abre con él marcado, como en Android.
    static func lastInt(_ key: String) -> Int? {
        defaults?.object(forKey: "share.last.\(key)") as? Int
    }

    static func lastString(_ key: String) -> String? {
        defaults?.string(forKey: "share.last.\(key)")
    }

    static func remember(_ key: String, _ value: Any?) {
        defaults?.set(value, forKey: "share.last.\(key)")
    }
}
