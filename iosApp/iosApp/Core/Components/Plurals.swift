import Foundation

/// "1 member", not "1 members". The twin of `core/common/.../utils/Plurals.kt`.
///
/// Many places on both platforms concatenated the counter with a fixed plural, so with a single element it
/// came out as "1 members", "1 cards", "1 items waiting to sync"…
///
/// It only covers the regular English plural. When the app gets internationalised this has to move to a
/// `stringsdict`, which is the only thing that knows about languages with more than two forms.
///
/// - Parameter plural: for irregular nouns, `countOf(1, "entry", "entries")`.
func pluralize(_ count: Int, _ singular: String, _ plural: String? = nil) -> String {
    count == 1 ? singular : (plural ?? singular + "s")
}

/// The usual case: the number and its noun. `countOf(1, "member")` → "1 member".
func countOf(_ count: Int, _ singular: String, _ plural: String? = nil) -> String {
    "\(count) \(pluralize(count, singular, plural))"
}
