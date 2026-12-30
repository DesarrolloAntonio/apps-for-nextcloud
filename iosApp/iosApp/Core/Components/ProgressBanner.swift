import SwiftUI

/// Something that takes a while, said large: what is being done and how far it is.
struct ProgressBanner: View {
    let title: String
    var subtitle: String? = nil

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 14) {
            ProgressView()
                .controlSize(.large)
                .tint(accent)
            VStack(alignment: .leading, spacing: 3) {
                Text(title)
                    .font(.headline)
                    .foregroundStyle(s.label)
                if let subtitle {
                    Text(subtitle)
                        .font(.subheadline)
                        .monospacedDigit()
                        .foregroundStyle(s.secondary)
                        .contentTransition(.numericText())
                }
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 18)
        .padding(.horizontal, 20)
        .mistCard()
        .accessibilityElement(children: .combine)
    }
}
