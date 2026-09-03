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
        // Las mismas cadenas que Android (`NoteSortBy` en NotesContentPaneContent.kt): eran
        // "A→Z" aquí y "A-Z" allí, y no hay razón para que difieran.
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
