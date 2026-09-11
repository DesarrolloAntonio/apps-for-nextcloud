import SwiftUI
import ComposeApp

// MARK: - Sidebar Category Row

/// Single row in the iPad sidebar for a note category.
struct NotesSidebarCategoryRow: View {
    @Environment(\.appAccent) private var accent
    let category: String
    let isSelected: Bool
    let count: Int
    /// La fila «Uncategorized» usa otro icono para que no parezca una categoría más.
    var icon: String = "tag.fill"
    /// La separa de la fila de arriba dentro del grupo de cristal. Va **antes** de `onSelect`
    /// porque el init por miembros exige el orden de declaración.
    var showsTopSeparator: Bool = true
    let onSelect: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        MistGlyphRow(title: category,
                     systemImage: icon,
                     isSelected: isSelected,
                     selectionColor: accent,
                     showsTopSeparator: showsTopSeparator,
                     action: onSelect) {
            if count > 0 {
                Text("\(count)")
                    .font(.system(size: 15))
                    .foregroundStyle(MistScheme.current(colorScheme).tertiary)
            }
            MistDisclosure()
        }
    }
}
