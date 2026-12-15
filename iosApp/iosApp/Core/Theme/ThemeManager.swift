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

    /// Applies the current theme mode to every window of the foreground scenes.
    ///
    /// `connectedScenes.first` and `windows.first` are not enough: the scenes have no guaranteed order
    /// and can include background ones, and the first window can be a keyboard or an auxiliary one. On
    /// iPad there can also be several windows of the app, and all of them must match.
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
