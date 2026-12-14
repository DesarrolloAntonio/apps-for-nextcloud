import SwiftUI

/// The accent colour, accessible without dragging the `ThemeManager` into every view.
///
/// Outside News everything used a hand-written `Color.nextcloudBlue`, so the picker in Settings
/// changed nothing visible. It is resolved **through the environment** and not through
/// `ThemeManager.shared` on purpose: a static read would give the right colour but would not
/// invalidate views already drawn, and changing the accent in Settings would repaint nothing until
/// you left and re-entered the screen.
///
/// Two ways, depending on what the call site needs:
/// - **`ShapeStyle`**, the normal case: `.foregroundStyle(.tint)`. The `.tint(...)` is set once at
///   the root, so nothing needs to be declared in the view.
/// - **a real `Color`** (opacities, gradients, ternaries, default parameters):
///   `@Environment(\.appAccent) private var accent`.
private struct AppAccentKey: EnvironmentKey {
    /// The brand blue: exactly what was drawn before this existed, so a view left outside the
    /// environment does not change appearance.
    static let defaultValue: Color = AppColors.nextcloudBlue
}

extension EnvironmentValues {
    /// Accent colour chosen by the user in Settings.
    var appAccent: Color {
        get { self[AppAccentKey.self] }
        set { self[AppAccentKey.self] = newValue }
    }
}
