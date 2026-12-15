import SwiftUI

/// The apps that can be opened from the home screen.
enum NextcloudApp: String, CaseIterable, Identifiable {
    case deck
    case bookmarks
    case news
    case notes

    var id: String { rawValue }

    /// Identifier for the UI tests: `home_tile_deck`, `home_tile_bookmarks`… The same ones as on Android.
    var testIdentifier: String { "home_tile_\(rawValue)" }

    var displayName: String {
        switch self {
        case .deck: return "Deck"
        case .bookmarks: return "Bookmarks"
        case .news: return "News"
        case .notes: return "Notes"
        }
    }

    var description: String {
        switch self {
        case .deck: return "Kanban project management"
        case .bookmarks: return "Save your favorite links"
        case .news: return "RSS feed reader"
        case .notes: return "Markdown notes"
        }
    }

    var icon: String {
        switch self {
        case .deck: return "rectangle.stack.fill"
        case .bookmarks: return "bookmark.fill"
        case .news: return "newspaper.fill"
        case .notes: return "note.text"
        }
    }
}
