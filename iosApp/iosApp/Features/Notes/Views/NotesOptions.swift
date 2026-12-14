import Foundation

// MARK: - Sort Options

/// Swift-side mirror of the Kotlin `NoteSortBy` enum.
enum NoteSortOption: String, CaseIterable, Identifiable {
    case lastModified = "LAST_MODIFIED"
    case titleAsc = "TITLE_ASC"
    case titleDesc = "TITLE_DESC"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .lastModified: return "Last Modified"
        // The same strings as Android (`NoteSortBy` in NotesContentPaneContent.kt): "A→Z" here and "A-Z"
        // there would be a pointless difference.
        case .titleAsc: return "Title (A-Z)"
        case .titleDesc: return "Title (Z-A)"
        }
    }

    var icon: String {
        switch self {
        case .lastModified: return "clock.arrow.circlepath"
        case .titleAsc: return "arrow.up"
        case .titleDesc: return "arrow.down"
        }
    }
}
