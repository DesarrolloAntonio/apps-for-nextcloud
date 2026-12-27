import SwiftUI

/// A capsule that chooses something: a tag, a filter.
struct FilterChip: View {
    enum Size {
        case small
        /// For the filters that are always in view, under the title of a screen.
        case regular
    }

    @Environment(\.appAccent) private var accent
    @Environment(\.colorScheme) private var colorScheme
    private var mist: MistScheme { MistScheme.current(colorScheme) }
    let text: String
    let isSelected: Bool
    var systemImage: String? = nil
    var size: Size = .small
    let onTap: () -> Void

    var body: some View {
        Button {
            onTap()
        } label: {
            HStack(spacing: 4) {
                if let systemImage {
                    Image(systemName: systemImage)
                        .font(size == .small ? .caption2 : .footnote)
                }
                Text(text)
                    .font(size == .small ? .caption : .subheadline)
                    .fontWeight(size == .regular && isSelected ? .semibold : .medium)
            }
            .foregroundStyle(isSelected ? selected.fg : mist.label)
            .padding(.horizontal, size == .small ? 12 : 14)
            .padding(.vertical, 6)
            .frame(minHeight: size == .small ? nil : 36)
            .background(Capsule().fill(isSelected ? AnyShapeStyle(selected.bg) : AnyShapeStyle(mist.fieldBg)))
            .overlay { Capsule().strokeBorder(isSelected ? .clear : mist.cardRim, lineWidth: 0.5) }
        }
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private var selected: MistAccentPair {
        size == .small ? MistAccentPair(bg: accent, fg: .white) : mist.inkPair(accent)
    }
}
