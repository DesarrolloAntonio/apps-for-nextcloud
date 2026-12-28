import SwiftUI

/// The apps that can be opened from the home screen.
enum NextcloudApp: String, CaseIterable, Identifiable {
    case deck
    case bookmarks
    case news
    case notes
    case tripbook
    case tasks

    var id: String { rawValue }

    /// Identifier for the UI tests: `home_tile_deck`, `home_tile_bookmarks`… The same ones as on Android.
    var testIdentifier: String { "home_tile_\(rawValue)" }

    var displayName: String {
        switch self {
        case .deck: return String(localized: "Deck")
        case .bookmarks: return String(localized: "Bookmarks")
        case .news: return String(localized: "News")
        case .notes: return String(localized: "Notes")
        case .tripbook: return String(localized: "Tripbook")
        case .tasks: return String(localized: "Tasks")
        }
    }

    var description: String {
        switch self {
        case .deck: return String(localized: "Kanban project management")
        case .bookmarks: return String(localized: "Save your favorite links")
        case .news: return String(localized: "RSS feed reader")
        case .notes: return String(localized: "Markdown notes")
        case .tripbook: return String(localized: "Places and trips")
        case .tasks: return String(localized: "To-dos, also offline")
        }
    }

    var icon: String {
        switch self {
        case .deck: return "rectangle.stack.fill"
        case .bookmarks: return "bookmark.fill"
        case .news: return "newspaper.fill"
        case .notes: return "note.text"
        case .tripbook: return "suitcase.rolling.fill"
        case .tasks: return "checklist"
        }
    }
}
