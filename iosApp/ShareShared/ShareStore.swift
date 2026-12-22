import Foundation

/// What the app and the share extension have in common: two JSON files and some preferences in the
/// App Group container. This file is in both targets.
///
/// The extension does **not** link the Kotlin framework, open Room or read the keychain (an extension
/// has little memory and has to open instantly), so it cannot store anything by itself:
/// - `share-destinations.json` is written by the app (`ShareExtensionBridge`) with the cached boards,
///   lists, cards, categories, notes and folders, so the sheet can show them without network.
/// - `share-queue.json` is written by the extension with what the user saves, and the app moves it
///   into Room when it returns to the foreground; from there the usual offline queue uploads it.
///
/// The format is that of `ShareExtensionContract.kt` (core/domain): if a field changes here, it
/// changes there, and its test (`ShareExtensionContractTest`) uses these same JSON files.
enum ShareStore {

    static let appGroup = "group.com.desarrollodroide.nextcloudapps"

    static var container: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroup)
    }

    static var defaults: UserDefaults? { UserDefaults(suiteName: appGroup) }

    private static var destinationsURL: URL? { container?.appendingPathComponent("share-destinations.json") }
    private static var queueURL: URL? { container?.appendingPathComponent("share-queue.json") }

    // MARK: - Destinations (written by the app, read by the extension)

    enum Target: String, CaseIterable, Codable, Identifiable {
        case deck, notes, bookmarks
        var id: String { rawValue }

        var title: String {
            switch self {
            case .deck: String(localized: "Deck")
            case .notes: String(localized: "Notes")
            case .bookmarks: String(localized: "Bookmarks")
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

    /// `nil` = no session: it is deleted, and the extension asks to open the app to sign in.
    static func writeDestinations(json: String?) {
        guard let url = destinationsURL else { return }
        if let json, let data = json.data(using: .utf8) {
            try? data.write(to: url, options: .atomic)
        } else {
            try? FileManager.default.removeItem(at: url)
        }
    }

    // MARK: - Queue (written by the extension, emptied by the app)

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

    /// What is in the queue right now.
    static func queuedItems() -> [QueueItem] {
        guard let url = queueURL else { return [] }
        var items: [QueueItem] = []
        coordinate(url, writing: false) { url in
            items = (try? Data(contentsOf: url)).flatMap { try? JSONDecoder().decode(Queue.self, from: $0) }?.items ?? []
        }
        return items
    }

    /// A single element with the queue's shape, to import it on its own.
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

    /// The app and the extension are two processes: without coordination, one write could overwrite the other.
    private static func coordinate(_ url: URL, writing: Bool, _ block: (URL) -> Void) {
        let coordinator = NSFileCoordinator()
        var error: NSError?
        if writing {
            coordinator.coordinate(writingItemAt: url, options: .forMerging, error: &error, byAccessor: block)
        } else {
            coordinator.coordinate(readingItemAt: url, options: [], error: &error, byAccessor: block)
        }
    }

    // MARK: - Preferences

    /// Which destinations appear in the sheet (Settings > Share from other apps). All by default.
    static func isEnabled(_ target: Target) -> Bool {
        defaults?.object(forKey: "share.enabled.\(target.rawValue)") as? Bool ?? true
    }

    static func setEnabled(_ target: Target, _ enabled: Bool) {
        defaults?.set(enabled, forKey: "share.enabled.\(target.rawValue)")
    }

    /// The last destination used for each one: the sheet opens with it selected, as on Android.
    static func lastInt(_ key: String) -> Int? {
        defaults?.object(forKey: "share.last.\(key)") as? Int
    }

    static func lastString(_ key: String) -> String? {
        defaults?.string(forKey: "share.last.\(key)")
    }

    static func remember(_ key: String, _ value: Any?) {
        defaults?.set(value, forKey: "share.last.\(key)")
    }

    /// On sign-out: the sheet cannot keep offering the boards of that account, nor the last one used. Its id may be
    /// somebody else's board on another server.
    static func forgetAccount() {
        writeDestinations(json: nil)
        for key in ["deck.board", "deck.stack", "notes.category", "bookmarks.folder", "target"] {
            defaults?.removeObject(forKey: "share.last.\(key)")
        }
    }
}
