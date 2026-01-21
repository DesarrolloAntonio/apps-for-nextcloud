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

// MARK: - Full Screen Loading View

/// Loading view that takes the full available space
struct FullScreenLoadingView: View {
    var message: String?

    var body: some View {
        VStack {
            Spacer()
            AppLoadingView(message: message)
            Spacer()
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

// MARK: - List Loading Row

/// Loading view styled for use inside a List
struct ListLoadingView: View {
    var message: String?

    var body: some View {
        AppLoadingView(message: message)
            .frame(maxWidth: .infinity)
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
    }
}

// MARK: - Previews

#Preview("Standard") {
    AppLoadingView(message: "Loading...")
}

#Preview("No Message") {
    AppLoadingView()
}

#Preview("Full Screen") {
    FullScreenLoadingView(message: "Loading boards...")
}

#Preview("In List") {
    List {
        ListLoadingView(message: "Loading items...")
    }
}
