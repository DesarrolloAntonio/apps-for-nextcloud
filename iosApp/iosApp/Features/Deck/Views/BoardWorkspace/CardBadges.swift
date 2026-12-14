import SwiftUI
import ComposeApp

struct LabelBadgeView: View {
    let label: ComposeApp.Label

    var body: some View {
        Text(label.title)
            .font(.caption2)
            .fontWeight(.medium)
            .foregroundStyle(.white)
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(
                Capsule().fill(Color(hex: label.color))
            )
    }
}

struct UserAvatarView: View {
    let user: Owner
    var size: CGFloat = 28

    var body: some View {
        ZStack {
            Circle()
                .fill(Color(hex: stringToColor(user.uid)))

            // Same initial as Android: if there is no visible name, the one from the `uid`.
            Text(UserColorsKt.userInitial(displayName: user.displayname, uid: user.uid))
                .font(.system(size: size * 0.45, weight: .semibold))
                .foregroundStyle(.white)
        }
        .frame(width: size, height: size)
        .overlay(
            Circle()
                .stroke(Color(.systemBackground), lineWidth: 2)
        )
    }

    /// This used to use `string.hashValue` with its own 8-colour palette, which had two
    /// problems: it did not match Android's **and**, worse, in Swift `hashValue` carries a
    /// **random per-process seed**, so a person's colour changed on every launch
    /// of the app. A colour that changes does not identify anyone.
    ///
    /// It is now computed by `UserColorsKt.userColorHex` (`core/model`), the same function
    /// Android uses: same palette, same hash, same colour for the same person on both platforms.
    private func stringToColor(_ string: String) -> String {
        UserColorsKt.userColorHex(uid: string)
    }
}

// MARK: - Card Flow Layout (for wrapping labels)

struct CardFlowLayout: Layout {
    var spacing: CGFloat = 4

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let result = flowResult(in: proposal.width ?? 0, subviews: subviews)
        return result.size
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let result = flowResult(in: bounds.width, subviews: subviews)
        for (index, subview) in subviews.enumerated() {
            subview.place(
                at: CGPoint(x: bounds.minX + result.positions[index].x,
                           y: bounds.minY + result.positions[index].y),
                proposal: .unspecified
            )
        }
    }

    private func flowResult(in maxWidth: CGFloat, subviews: Subviews) -> (size: CGSize, positions: [CGPoint]) {
        var positions: [CGPoint] = []
        var x: CGFloat = 0
        var y: CGFloat = 0
        var rowHeight: CGFloat = 0
        var maxX: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x + size.width > maxWidth && x > 0 {
                x = 0
                y += rowHeight + spacing
                rowHeight = 0
            }
            positions.append(CGPoint(x: x, y: y))
            rowHeight = max(rowHeight, size.height)
            x += size.width + spacing
            maxX = max(maxX, x)
        }

        return (CGSize(width: maxX, height: y + rowHeight), positions)
    }
}
