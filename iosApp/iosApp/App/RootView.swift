import SwiftUI
import ComposeApp

/// Root view that handles authentication state and navigation.
/// Uses AuthManager via @EnvironmentObject (injected from @main App).
struct RootView: View {
    @EnvironmentObject private var authManager: AuthManager
    @EnvironmentObject private var themeManager: ThemeManager

    var body: some View {
        Group {
            switch authManager.state {
            case .loading:
                LoadingView()
            case .loggedOut:
                LoginView()
            case .loggedIn:
                HomeView()
            }
        }
        .animation(.easeInOut, value: authManager.state)
        .onAppear {
            themeManager.applyTheme(animated: false)
        }
    }
}

// MARK: - Loading View

struct LoadingView: View {
    @State private var animate = false

    var body: some View {
        ZStack {
            // Background gradient
            LinearGradient(
                colors: [
                    Color.nextcloudBlue.opacity(0.8),
                    Color.nextcloudDarkBlue
                ],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            VStack(spacing: 24) {
                // Animated cloud icon
                Image(systemName: "cloud.fill")
                    .font(.system(size: 80))
                    .foregroundStyle(.white)
                    .scaleEffect(animate ? 1.1 : 1.0)
                    .opacity(animate ? 1.0 : 0.7)

                Text("Apps for Nextcloud")
                    .font(.title)
                    .fontWeight(.bold)
                    .foregroundStyle(.white)

                ProgressView()
                    .tint(.white)
                    .scaleEffect(1.2)
            }
        }
        .onAppear {
            withAnimation(.easeInOut(duration: 1.0).repeatForever(autoreverses: true)) {
                animate = true
            }
        }
    }
}
