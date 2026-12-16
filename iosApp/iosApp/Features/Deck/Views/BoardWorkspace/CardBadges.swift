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

    /// Computed by `UserColorsKt.userColorHex` (`core/model`), the same function Android uses, so a person has
    /// the same colour on both platforms. `string.hashValue` would not work: in Swift it carries a random
    /// per-process seed and the colour would change on every launch.
    private func stringToColor(_ string: String) -> String {
        UserColorsKt.userColorHex(uid: string)
    }
}
