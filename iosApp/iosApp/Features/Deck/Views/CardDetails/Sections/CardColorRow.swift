import SwiftUI

/// Deck's standard card/label palette (hex without '#').
/// Kept in sync with `cardColorPalette` in the Android `CardColorSection.kt`.
let cardColorPalette: [String] = [
    "31CC7C", // Green
    "317CCC", // Blue
    "FF7A66", // Red/Coral
    "F1DB50", // Yellow
    "7C31CC", // Purple
    "CC317C", // Pink
    "31CCC7", // Cyan
    "CC7C31", // Orange
    "808080", // Gray
    "000000"  // Black
]

/// El color de la tarjeta (Deck 1.18.0+), como una fila con la muestra puesta.
///
/// Antes eran once círculos de 40 pt en una rejilla siempre desplegada: el atributo menos
/// importante de la tarjeta se llevaba el trozo más grande de la pantalla. Ahora la fila enseña el
/// color elegido y la paleta se abre en un popover.
///
/// `onColorChange(nil)` quita el color. En el lado compartido eso es `Patch.Set(null)`, que el
/// repositorio distingue de «no toques el color» — ver CARD-PUT-001.
struct CardColorRow: View {
    let color: String?
    let isArchived: Bool
    let onColorChange: (String?) -> Void
    /// Sin color, píldora «Add color» (como Android y como la fila «Color»; el lienzo dice
    /// «colour», en británico). La paleta es la misma.
    var asPill: Bool = false

    @State private var showPalette = false

    private var hasNoColor: Bool { (color ?? "").isEmpty }

    var body: some View {
        Button {
            showPalette = true
        } label: {
            if asPill {
                MistAddPill("Add color")
            } else {
                CardPropertyRow(icon: "paintpalette", title: "Color", showsChevron: !isArchived) {
                    if hasNoColor {
                        CardPropertyPlaceholder("None")
                    } else {
                        Circle()
                            .fill(Color(hex: color ?? ""))
                            .frame(width: 22, height: 22)
                            .overlay(Circle().stroke(Color.primary.opacity(0.15), lineWidth: 1))
                    }
                }
            }
        }
        .buttonStyle(.plain)
        .disabled(isArchived)
        .popover(isPresented: $showPalette) {
            palette
                .presentationCompactAdaptation(.popover)
        }
    }

    private var palette: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Card color")
                .font(.subheadline.bold())

            LazyVGrid(
                columns: [GridItem(.adaptive(minimum: 44), spacing: 12, alignment: .leading)],
                alignment: .leading,
                spacing: 12
            ) {
                swatch(
                    fill: Color(.tertiarySystemFill),
                    isSelected: hasNoColor,
                    systemImage: "slash.circle",
                    accessibilityLabel: "No color"
                ) {
                    onColorChange(nil)
                    showPalette = false
                }

                ForEach(cardColorPalette, id: \.self) { hex in
                    swatch(
                        fill: Color(hex: hex),
                        isSelected: color?.caseInsensitiveCompare(hex) == .orderedSame,
                        systemImage: nil,
                        accessibilityLabel: "Color \(hex)"
                    ) {
                        onColorChange(hex)
                        showPalette = false
                    }
                }
            }
            .frame(width: 244)
        }
        .padding()
    }

    private func swatch(
        fill: Color,
        isSelected: Bool,
        systemImage: String?,
        accessibilityLabel: String,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Circle()
                .fill(fill)
                .frame(width: 40, height: 40)
                .overlay {
                    if let systemImage {
                        Image(systemName: systemImage)
                            .font(.system(size: 18))
                            .foregroundStyle(.secondary)
                    }
                }
                .overlay {
                    // La muestra «sin color» ya lleva su icono: dos símbolos encima del mismo
                    // círculo no se leen. Ahí la selección la marca sólo el borde.
                    if isSelected && systemImage == nil {
                        Image(systemName: "checkmark")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(.white)
                            .shadow(radius: 1)
                    }
                }
                .overlay(
                    Circle().stroke(
                        isSelected ? Color.accentColor : Color.gray.opacity(0.3),
                        lineWidth: isSelected ? 3 : 1
                    )
                )
        }
        .buttonStyle(.plain)
        .accessibilityLabel(accessibilityLabel)
    }
}
