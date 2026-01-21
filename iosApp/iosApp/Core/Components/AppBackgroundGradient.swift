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

    /// Optional custom light mode colors (uses default if nil)
    var lightColors: [Color]?

    /// Optional accent color to tint the gradient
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
        } else if let accentColor = accentColor {
            // Tinted gradient based on accent color
            return [
                accentColor.opacity(0.08),
                accentColor.opacity(0.04),
                accentColor.opacity(0.02)
            ]
        } else {
            return [
                AppColors.backgroundLightSecondary,
                AppColors.backgroundLightTertiary.opacity(0.5),
                AppColors.backgroundLightPrimary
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
