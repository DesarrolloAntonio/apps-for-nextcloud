import Foundation

/// «1 member», no «1 members». El gemelo de `core/common/.../utils/Plurals.kt`.
///
/// De la pasada de QA del 2026-08-11: 16 sitios entre los dos sistemas concatenaban el contador con
/// el plural fijo, así que con un solo elemento salía «1 members», «1 cards»,
/// «1 items waiting to sync»…
///
/// Sólo cubre el plural regular del inglés. Cuando se internacionalice hay que pasar a un
/// `stringsdict`, que es lo único que sabe de idiomas con más de dos formas.
///
/// - Parameter plural: para los irregulares — `countOf(1, "entry", "entries")`.
func pluralize(_ count: Int, _ singular: String, _ plural: String? = nil) -> String {
    count == 1 ? singular : (plural ?? singular + "s")
}

/// El caso de siempre: el número y su sustantivo. `countOf(1, "member")` → «1 member».
func countOf(_ count: Int, _ singular: String, _ plural: String? = nil) -> String {
    "\(count) \(pluralize(count, singular, plural))"
}
