import Foundation

/// "1 member", not "1 members". The twin of `core/common/.../utils/Plurals.kt`.
///
/// It only covers the regular English plural. Internationalising the app means moving this to a `stringsdict`,
/// the only thing that knows about languages with more than two forms.
///
/// - Parameter plural: for irregular nouns, `countOf(1, "entry", "entries")`.
func pluralize(_ count: Int, _ singular: String, _ plural: String? = nil) -> String {
    count == 1 ? singular : (plural ?? singular + "s")
}

/// The usual case: the number and its noun. `countOf(1, "member")` → "1 member".
func countOf(_ count: Int, _ singular: String, _ plural: String? = nil) -> String {
    "\(count) \(pluralize(count, singular, plural))"
}
