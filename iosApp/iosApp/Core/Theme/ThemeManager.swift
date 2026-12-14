import SwiftUI
import Combine

// MARK: - Theme Mode

enum ThemeMode: String, CaseIterable {
    case light
    case dark
    case system

    var icon: String {
        switch self {
        case .light: return "sun.max.fill"
        case .dark: return "moon.fill"
        case .system: return "gearshape"
        }
    }

    var title: String {
        switch self {
        case .light: return "Light"
        case .dark: return "Dark"
        case .system: return "System"
        }
    }

    var userInterfaceStyle: UIUserInterfaceStyle {
        switch self {
        case .light: return .light
        case .dark: return .dark
        case .system: return .unspecified
        }
    }
}

// MARK: - Theme Manager

/// Manages the app theme including accent color and appearance mode
/// Use as @EnvironmentObject to access theme settings throughout the app
class ThemeManager: ObservableObject {
    /// Shared instance for use where @EnvironmentObject is not available
    static let shared = ThemeManager()

    /// The selected accent color hex string stored in UserDefaults
    @AppStorage("selectedAccentColor") var accentColorHex: String = "0082c9" {
        didSet {
            objectWillChange.send()
        }
    }

    /// The selected theme mode stored in UserDefaults
    @AppStorage("selectedThemeMode") var themeMode: ThemeMode = .system {
        didSet {
            objectWillChange.send()
            applyTheme()
        }
    }

    /// The selected accent color as a SwiftUI Color
    var accentColor: Color {
        Color(hex: accentColorHex)
    }

    /// Background gradient colors based on the accent color
    var gradientColors: [Color] {
        // Create a subtle gradient based on the accent color
        let baseColor = Color(hex: accentColorHex)
        return [
            baseColor.opacity(0.08),
            baseColor.opacity(0.04),
            baseColor.opacity(0.02)
        ]
    }

    /// Lighter shade of accent color for backgrounds
    var accentColorLight: Color {
        Color(hex: accentColorHex).opacity(0.15)
    }

    /// Apply the current theme mode to the app window.
    ///
    /// It used to take `connectedScenes.first` and `scene.windows.first`. Neither is necessarily
    /// the window you are looking at: `connectedScenes` has no guaranteed order and can include
    /// background or disconnected scenes, and `windows.first` can be a keyboard or an auxiliary
    /// window. On iPhone it worked by chance (one scene, one window), but on iPad the app stayed
    /// light with the setting on dark: the override was being applied to the wrong window.
    ///
    /// It is applied to ALL the windows of the foreground scenes, not only the main one: on iPad
    /// there can be more than one window of the same app, and it makes no sense for one to be light
    /// and the other dark.
    func applyTheme(animated: Bool = true) {
        let style = themeMode.userInterfaceStyle
        let windows = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .filter { $0.activationState == .foregroundActive || $0.activationState == .foregroundInactive }
            .flatMap(\.windows)

        guard !windows.isEmpty else { return }

        for window in windows {
            if animated {
                UIView.transition(with: window, duration: 0.3, options: .transitionCrossDissolve) {
                    window.overrideUserInterfaceStyle = style
                }
            } else {
                window.overrideUserInterfaceStyle = style
            }
        }
    }
}
