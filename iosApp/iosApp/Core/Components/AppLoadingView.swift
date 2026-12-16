import SwiftUI

// MARK: - App Loading View

/// Standard loading indicator used across the app.
/// Displays a centered progress indicator with an optional message.
///
/// Usage:
/// ```swift
/// if isLoading {
///     AppLoadingView(message: "Loading boards...")
/// }
/// ```
struct AppLoadingView: View {
    /// Optional message to display below the spinner
    var message: String?

    /// Scale of the progress indicator (default: 1.2)
    var scale: CGFloat = AppDimensions.loadingIndicatorScale

    var body: some View {
        VStack(spacing: AppDimensions.spacingLarge) {
            ProgressView()
                .scaleEffect(scale)

            if let message = message {
                Text(message)
                    .foregroundStyle(.secondary)
            }
        }
    }
}

// MARK: - Previews

#Preview("Standard") {
    AppLoadingView(message: "Loading...")
}

#Preview("No Message") {
    AppLoadingView()
}
