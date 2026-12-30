import SwiftUI

/// Five stars to touch; the one that is set takes the rating away.
struct RatingInput: View {
    @Environment(\.colorScheme) private var colorScheme
    let rating: Int
    let onRate: (Int) -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 0) {
            ForEach(1...5, id: \.self) { star in
                Button {
                    onRate(star)
                } label: {
                    Image(systemName: star <= rating ? "star.fill" : "star")
                        .font(.system(size: 19))
                        .foregroundStyle(star <= rating ? s.accent(.gold).fg : s.secondary)
                        .frame(width: 32, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(String(localized: "\(star) stars"))
                .accessibilityAddTraits(star == rating ? .isSelected : [])
                .accessibilityIdentifier("tb_star_\(star)")
            }
        }
    }
}
