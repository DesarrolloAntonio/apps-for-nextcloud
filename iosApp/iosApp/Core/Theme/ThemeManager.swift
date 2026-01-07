import SwiftUI
import Combine

/// Manages the app theme including accent color
/// Use as @EnvironmentObject to access the selected accent color throughout the app
class ThemeManager: ObservableObject {
    /// Shared instance for use where @EnvironmentObject is not available
    static let shared = ThemeManager()

    /// The selected accent color hex string stored in UserDefaults
    @AppStorage("selectedAccentColor") var accentColorHex: String = "0082c9" {
        didSet {
            objectWillChange.send()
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
}
