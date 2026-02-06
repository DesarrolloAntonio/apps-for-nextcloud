import SwiftUI
import ComposeApp

@main
struct NextcloudAppsApp: App {
    /// AuthManager is created once here and shared via EnvironmentObject
    @StateObject private var authManager = AuthManager()
    /// ThemeManager for app-wide theming
    @StateObject private var themeManager = ThemeManager()

    init() {
        // Configure offline simulation for E2E tests (no-op in production)
        OfflineSimulation.configureIfNeeded()

        // Initialize Koin when app starts
        MainViewControllerKt.doInitKoin()
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(authManager)
                .environmentObject(themeManager)
        }
    }
}
