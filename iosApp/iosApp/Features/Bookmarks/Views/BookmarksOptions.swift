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

    /// Suffix of the test identifier: `bm_sort_option_<this>`.
    ///
    /// It comes from the `rawValue`, which already **is** the name of the Kotlin enum (`LAST_MODIFIED`, …), so it
    /// matches what Compose does (`sort.name.lowercase()`) without keeping two lists by hand. A new sort order
    /// gets labeled on both platforms automatically.
    var testIdentifierSuffix: String { rawValue.lowercased() }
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
    /// Bookmarks with no tag at all, the web's "Untagged". It existed in the Kotlin enum and across the whole
    /// stack (API → repository → ViewModel), but iOS **did not draw it**: the sidebar had 8 filters where
    /// Android has 9.
    case untagged = "UNTAGGED"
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
        case .untagged: return "Untagged"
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
        case .untagged: return "tag.slash.fill"
        case .trash: return "trash.fill"
        }
    }

    /// Stable identifier for UI tests.
    ///
    /// **It must match the Compose `testTag` character by character** (Android uses these same names in
    /// `BookmarksSidebarPaneContent.kt`), so a test case is written once and holds on both platforms.
    ///
    /// It is derived from the enum on purpose: a new filter forces the compiler to name it here, instead of
    /// being left without an identifier and blinding the test without anyone noticing.
    var testIdentifier: String {
        switch self {
        case .all: return "bm_filter_all"
        case .noFolder: return "bm_filter_root"
        case .recent: return "bm_filter_recent"
        case .frequentlyClicked: return "bm_filter_frequent"
        case .sharedWithYou: return "bm_filter_shared"
        case .archived: return "bm_filter_archived"
        case .duplicated: return "bm_filter_duplicated"
        case .brokenLinks: return "bm_filter_broken"
        case .untagged: return "bm_filter_untagged"
        case .trash: return "bm_filter_trash"
        }
    }
}
