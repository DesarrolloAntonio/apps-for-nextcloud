import SwiftUI

// MARK: - App Background Gradient

/// Standard background gradient used across the app.
/// Automatically adapts to dark/light mode.
///
/// Usage:
/// ```swift
/// ZStack {
///     AppBackgroundGradient()
///     // Your content
/// }
/// ```
struct AppBackgroundGradient: View {
    @Environment(\.colorScheme) private var colorScheme

    /// IOS-63: sin esto el degradado por defecto era una paleta azul fija (`backgroundLight*`), así
    /// que las secciones que no pasaban `accentColor` se quedaban azules por mucho que cambiaras el
    /// acento — y encima desentonaban con las que sí lo tiñen (Notes usa `gradientColors`).
    @Environment(\.appAccent) private var accent

    /// Optional custom light mode colors (uses default if nil)
    var lightColors: [Color]?

    /// Optional accent color to tint the gradient. `nil` = el acento del tema.
    var accentColor: Color?

    var body: some View {
        LinearGradient(
            colors: gradientColors,
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
    }

    private var gradientColors: [Color] {
        if colorScheme == .dark {
            return [
                AppColors.backgroundDarkPrimary,
                AppColors.backgroundDarkSecondary
            ]
        } else if let lightColors = lightColors {
            return lightColors
        } else {
            // Mismo escalonado que `ThemeManager.gradientColors`, para que una pantalla que use
            // este componente y otra que tire del ThemeManager se vean iguales.
            let tint = accentColor ?? accent
            return [
                tint.opacity(0.08),
                tint.opacity(0.04),
                tint.opacity(0.02)
            ]
        }
    }
}

// MARK: - Board Tinted Background

/// Background gradient tinted with a board's color
struct BoardTintedBackgroundGradient: View {
    @Environment(\.colorScheme) private var colorScheme
    let boardColor: String

    var body: some View {
        LinearGradient(
            colors: gradientColors,
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
    }

    private var gradientColors: [Color] {
        if colorScheme == .dark {
            return [
                Color(hex: boardColor).opacity(0.15),
                AppColors.backgroundDarkSecondary,
                AppColors.backgroundDarkPrimary
            ]
        } else {
            return [
                Color(hex: boardColor).opacity(0.1),
                AppColors.backgroundLightSecondary,
                AppColors.backgroundLightPrimary
            ]
        }
    }
}

// MARK: - Settings Background

/// Slightly different background for settings screens
struct SettingsBackgroundGradient: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        LinearGradient(
            colors: colorScheme == .dark ? [
                AppColors.backgroundDarkPrimary,
                AppColors.backgroundDarkSecondary
            ] : [
                AppColors.backgroundLightQuaternary,
                AppColors.backgroundLightPrimary
            ],
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
    }
}

// MARK: - Previews

#Preview("Light Mode") {
    AppBackgroundGradient()
        .preferredColorScheme(.light)
}

#Preview("Dark Mode") {
    AppBackgroundGradient()
        .preferredColorScheme(.dark)
}

#Preview("Tinted") {
    AppBackgroundGradient(accentColor: .blue)
        .preferredColorScheme(.light)
}

#Preview("Board Tinted") {
    BoardTintedBackgroundGradient(boardColor: "E91E63")
        .preferredColorScheme(.light)
}
