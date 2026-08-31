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

/// A card's colour (Deck 1.18.0+): a "no colour" swatch followed by the predefined palette.
///
/// `onColorChange(nil)` removes the colour. On the shared side that becomes `Patch.Set(null)`,
/// which the repository distinguishes from "leave the colour alone" — see CARD-PUT-001.
struct ColorSection: View {
    let color: String?
    let isArchived: Bool
    let onColorChange: (String?) -> Void

    private let columns = [GridItem(.adaptive(minimum: 44), spacing: 12, alignment: .leading)]

    private var hasNoColor: Bool {
        (color ?? "").isEmpty
    }

    var body: some View {
        CardSection {
            HStack {
                Label("Color", systemImage: "paintpalette")
                    .font(.subheadline.bold())

                Spacer()
            }

            LazyVGrid(columns: columns, alignment: .leading, spacing: 12) {
                swatch(
                    fill: Color(.tertiarySystemFill),
                    isSelected: hasNoColor,
                    systemImage: "slash.circle",
                    accessibilityLabel: "No color"
                ) {
                    onColorChange(nil)
                }

                ForEach(cardColorPalette, id: \.self) { hex in
                    swatch(
                        fill: Color(hex: hex),
                        isSelected: color?.caseInsensitiveCompare(hex) == .orderedSame,
                        systemImage: nil,
                        accessibilityLabel: "Color \(hex)"
                    ) {
                        onColorChange(hex)
                    }
                }
            }
            .padding(.top, 4)
        }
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
                .overlay(
                    Circle().stroke(
                        isSelected ? Color.accentColor : Color.gray.opacity(0.3),
                        lineWidth: isSelected ? 3 : 1
                    )
                )
        }
        .buttonStyle(.plain)
        .disabled(isArchived)
        .accessibilityLabel(accessibilityLabel)
    }
}
