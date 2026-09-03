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

    /// Sufijo del identificador de test: `bm_sort_option_<esto>`.
    ///
    /// Sale del `rawValue`, que ya **es** el nombre del enum de Kotlin (`LAST_MODIFIED`, …), así que
    /// coincide con lo que hace Compose (`sort.name.lowercase()`) sin tener que mantener dos listas
    /// a mano. Un orden nuevo se etiqueta solo en las dos plataformas.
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
    /// Marcadores sin ninguna etiqueta — el «Untagged» de la web. Existía en el enum de Kotlin y
    /// en toda la pila (API → repositorio → ViewModel), pero iOS **no lo pintaba**: la barra
    /// lateral tenía 8 filtros donde Android tiene 9 (visto en el simulador el 2026-09-02).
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

    /// Identificador estable para los tests de UI.
    ///
    /// **Tiene que coincidir carácter a carácter con el `testTag` de Compose** (Android usa estos
    /// mismos nombres en `BookmarksSidebarPaneContent.kt`), para que un caso del plan de test se
    /// escriba una vez y valga en las dos plataformas. Ver `docs/testplans/BOOKMARKS.md` §Fase 0.
    ///
    /// Se deriva del enum a posta: un filtro nuevo obliga al compilador a nombrarlo aquí, en vez de
    /// quedarse sin identificador y dejar ciego al test sin que nadie se entere.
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
