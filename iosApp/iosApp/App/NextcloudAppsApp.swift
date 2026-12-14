import SwiftUI
import ComposeApp

@main
struct NextcloudAppsApp: App {
    /// AuthManager is created once here and shared via EnvironmentObject
    @StateObject private var authManager = AuthManager()
    /// ThemeManager for app-wide theming
    @StateObject private var themeManager = ThemeManager()
    @Environment(\.scenePhase) private var scenePhase

    init() {
        // Reset Deck preferences for E2E tests (before Koin initialization)
        resetDeckPreferencesIfNeeded()

        // Configure offline simulation for E2E tests (no-op in production)
        OfflineSimulation.configureIfNeeded()

        // Initialize Koin when app starts
        MainViewControllerKt.doInitKoin()

        // Upload of whatever was left without network, in the background. Apple requires registering it
        // before the end of launch; see PendingSyncCoordinator.
        PendingSyncCoordinator.register()
    }

    /// Resets Deck view preferences when launched with --reset-deck-prefs argument.
    /// Used by E2E tests to ensure consistent initial state.
    private func resetDeckPreferencesIfNeeded() {
        let args = ProcessInfo.processInfo.arguments
        if args.contains("--reset-deck-prefs") {
            let defaults = UserDefaults.standard
            // Keys from DeckPreferencesRepositoryImpl.kt
            defaults.removeObject(forKey: "deck_show_archived")
            defaults.removeObject(forKey: "deck_compact_mode")
            defaults.removeObject(forKey: "deck_show_cover_images")
            defaults.synchronize()
            debugLog("🧹 [E2E] Reset Deck preferences to defaults")
        }
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(authManager)
                .environmentObject(themeManager)
                // The accent is distributed from here by both routes. `themeManager` is a
                // `@StateObject`, so when it changes in Settings this `body` is re-evaluated and both
                // values flow down the tree; without this, every view would have to observe it on its own.
                // The tint, in its readable version (`mistControlTint`): with a light accent, such as
                // yellow, the native controls tinted from here were hard to read on light backgrounds. The
                // `appAccent` goes in untouched: fills use it, where the exact colour does matter.
                .tint(themeManager.accentColor.mistControlTint)
                .environment(\.appAccent, themeManager.accentColor)
        }
        // What was left without network uploads when returning to the foreground, without opening each
        // section; on going to the background with something pending, iOS is asked to try it with network.
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .active: PendingSyncCoordinator.syncNow()
            case .background: PendingSyncCoordinator.scheduleIfPending()
            default: break
            }
        }
    }
}
