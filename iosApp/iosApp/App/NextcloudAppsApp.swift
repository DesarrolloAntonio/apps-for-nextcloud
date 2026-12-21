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
        #if DEBUG
        // Both before Koin initialization.
        resetDeckPreferencesIfNeeded()
        OfflineSimulation.configureIfNeeded()
        #endif

        // Initialize Koin when app starts
        KoinInitKt.doInitKoin(forgetShareDestinations: { ShareStore.forgetAccount() })

        // Upload of whatever was left without network, in the background. Apple requires registering it
        // before the end of launch; see PendingSyncCoordinator.
        PendingSyncCoordinator.register()
    }

    #if DEBUG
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
    #endif

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(authManager)
                .environmentObject(themeManager)
                // The accent reaches the tree from here by both routes: `themeManager` is a `@StateObject`, so a
                // change in Settings re-evaluates this `body` and both values flow down.
                // `.tint` takes the readable version (`mistControlTint`), because native controls in a light
                // accent, such as yellow, are hard to read on light backgrounds. `appAccent` goes in untouched:
                // fills need the exact colour.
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
