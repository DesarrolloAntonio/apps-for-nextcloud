import Foundation

// MARK: - Sort Options

/// Swift-side mirror of the Kotlin `BookmarkSortBy` enum.
/// Kept here (and not in the wrapper) so views can reference it directly.
enum BookmarkSortOption: String, CaseIterable {
    case lastModified = "LAST_MODIFIED"
    case title = "TITLE"
    case url = "URL"
    case clickCount = "CLICK_COUNT"
    case added = "ADDED"

    var displayName: String {
        switch self {
        case .lastModified: return "Last Modified"
        case .title: return "Title"
        case .url: return "URL"
        case .clickCount: return "Most Visited"
        case .added: return "Date Added"
        }
    }
}

// MARK: - Filter Options

/// Swift-side mirror of the Kotlin `BookmarkFilter` enum.
enum BookmarkFilterOption: String, CaseIterable {
    case all = "ALL"
    /// Bookmarks in the root ("No folder") — not filed under any folder.
    case noFolder = "ROOT"
    case recent = "RECENT"
    case frequentlyClicked = "FREQUENTLY_CLICKED"
    case sharedWithYou = "SHARED_WITH_YOU"
    case archived = "ARCHIVED"
    case duplicated = "DUPLICATED"
    case brokenLinks = "BROKEN_LINKS"
    case trash = "TRASH"

    var displayName: String {
        switch self {
        case .all: return "All"
        case .noFolder: return "No folder"
        case .recent: return "Recent"
        case .frequentlyClicked: return "Frequently Clicked"
        case .sharedWithYou: return "Shared with You"
        case .archived: return "Archived"
        case .duplicated: return "Duplicated"
        case .brokenLinks: return "Broken Links"
        case .trash: return "Trash"
        }
    }

    /// SF Symbol for the sidebar / filter UI.
    var icon: String {
        switch self {
        case .all: return "bookmark.fill"
        case .noFolder: return "folder.badge.minus"
        case .recent: return "clock.fill"
        case .frequentlyClicked: return "chart.line.uptrend.xyaxis"
        case .sharedWithYou: return "person.2.fill"
        case .archived: return "archivebox.fill"
        case .duplicated: return "doc.on.doc.fill"
        case .brokenLinks: return "link.badge.plus"
        case .trash: return "trash.fill"
        }
    }
}
