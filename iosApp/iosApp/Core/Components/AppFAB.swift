import SwiftUI

/// Standard floating action button used across the app.
///
/// 56×56 circle, white SF Symbol, configurable tint with a subtle drop shadow.
/// Used by Bookmarks (`+`), Notes (`square.and.pencil`), Deck (board-tinted `+` for new stack).
///
/// `accessibilityLabel` is required so VoiceOver announces something more useful
/// than "Image" — pass the action verb (e.g. "New bookmark", "New note", "Add stack").
///
/// Usage:
/// ```swift
/// AppFAB(icon: "plus", accessibilityLabel: "New bookmark") { showCreateSheet = true }
/// AppFAB(icon: "square.and.pencil", accessibilityLabel: "New note") { startNewNote() }
/// ```
struct AppFAB: View {
    let icon: String
    let accessibilityLabel: String
    var tint: Color = AppColors.nextcloudBlue
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.title2.weight(.semibold))
                .foregroundStyle(.white)
                .frame(width: 56, height: 56)
                .background(
                    Circle()
                        .fill(tint)
                        .shadow(color: tint.opacity(0.4), radius: 8, x: 0, y: 4)
                )
        }
        .accessibilityLabel(accessibilityLabel)
    }
}

// MARK: - Previews

#Preview("Plus") {
    AppFAB(icon: "plus", accessibilityLabel: "New bookmark") { }
        .padding()
}

#Preview("Note") {
    AppFAB(icon: "square.and.pencil", accessibilityLabel: "New note") { }
        .padding()
}

#Preview("Custom tint") {
    AppFAB(icon: "plus", accessibilityLabel: "Add stack", tint: .orange) { }
        .padding()
}
