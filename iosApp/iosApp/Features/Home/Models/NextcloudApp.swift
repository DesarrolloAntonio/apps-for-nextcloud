import SwiftUI

/// Represents a Nextcloud app available in the suite
enum NextcloudApp: String, CaseIterable, Identifiable {
    case deck
    case bookmarks
    case notes
    case tasks
    case files
    case photos
    case calendar
    case talk
    case mail
    case contacts
    case music
    case news

    var id: String { rawValue }

    /// Primary accent color for this app (uses Nextcloud blue for consistency)
    var accentColor: Color {
        .nextcloudBlue
    }

    /// Background gradient colors for this app's views
    var gradientColors: [Color] {
        // All apps use the same Nextcloud blue-tinted gradient for consistency
        [
            Color(hex: "F3F6FF"),
            Color(hex: "EDF1FF"),
            Color(hex: "F5F7FF")
        ]
    }

    var displayName: String {
        switch self {
        case .deck: return "Deck"
        case .bookmarks: return "Bookmarks"
        case .notes: return "Notes"
        case .tasks: return "Tasks"
        case .files: return "Files"
        case .photos: return "Photos"
        case .calendar: return "Calendar"
        case .talk: return "Talk"
        case .mail: return "Mail"
        case .contacts: return "Contacts"
        case .music: return "Music"
        case .news: return "News"
        }
    }

    var description: String {
        switch self {
        case .deck: return "Kanban project management"
        case .bookmarks: return "Save your favorite links"
        case .notes: return "Markdown notes"
        case .tasks: return "Manage your to-dos"
        case .files: return "Cloud storage"
        case .photos: return "Photo gallery"
        case .calendar: return "Events & appointments"
        case .talk: return "Chat & video calls"
        case .mail: return "Email client"
        case .contacts: return "Address book"
        case .music: return "Stream your music"
        case .news: return "RSS feed reader"
        }
    }

    var icon: String {
        switch self {
        case .deck: return "rectangle.stack"
        case .bookmarks: return "bookmark"
        case .notes: return "note.text"
        case .tasks: return "checkmark.circle"
        case .files: return "folder"
        case .photos: return "photo"
        case .calendar: return "calendar"
        case .talk: return "bubble.left.and.bubble.right"
        case .mail: return "envelope"
        case .contacts: return "person.crop.circle"
        case .music: return "music.note"
        case .news: return "newspaper"
        }
    }

    var iconFilled: String {
        switch self {
        case .deck: return "rectangle.stack.fill"
        case .bookmarks: return "bookmark.fill"
        case .notes: return "note.text"
        case .tasks: return "checkmark.circle.fill"
        case .files: return "folder.fill"
        case .photos: return "photo.fill"
        case .calendar: return "calendar"
        case .talk: return "bubble.left.and.bubble.right.fill"
        case .mail: return "envelope.fill"
        case .contacts: return "person.crop.circle.fill"
        case .music: return "music.note"
        case .news: return "newspaper.fill"
        }
    }

    var isAvailable: Bool {
        switch self {
        case .deck: return true
        case .news: return true
        case .bookmarks: return true
        case .notes: return true
        default: return false
        }
    }

    var isComingSoon: Bool {
        !isAvailable
    }

    var category: AppCategory {
        switch self {
        case .deck, .notes, .tasks, .calendar: return .productivity
        case .talk, .mail: return .communication
        case .files: return .storage
        case .photos, .music: return .media
        case .bookmarks, .contacts, .news: return .tools
        }
    }

    static var availableApps: [NextcloudApp] {
        allCases.filter { $0.isAvailable }
    }

    static var comingSoonApps: [NextcloudApp] {
        allCases.filter { $0.isComingSoon }
    }
}

enum AppCategory: String, CaseIterable {
    case productivity = "Productivity"
    case communication = "Communication"
    case storage = "Storage"
    case media = "Media"
    case tools = "Tools"
}
