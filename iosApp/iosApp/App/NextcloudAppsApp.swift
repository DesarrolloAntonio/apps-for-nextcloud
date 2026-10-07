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

        // Subida de lo que quedó sin red en segundo plano. Apple exige registrarla antes de acabar
        // el arranque; ver PendingSyncCoordinator.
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
                // IOS-63: el acento se reparte desde aquí por las dos vías. `themeManager` es un
                // `@StateObject`, así que al cambiarlo en Ajustes este `body` se reevalúa y los dos
                // valores bajan al árbol; sin esto, cada vista tendría que observarlo por su cuenta.
                // El tinte, en su versión legible (`mistControlTint`): con un acento claro, como el
                // amarillo, los controles nativos que se tiñen de aquí no se leían en claro. El
                // `appAccent` va sin tocar: lo usan los rellenos, donde el color exacto sí importa.
                .tint(themeManager.accentColor.mistControlTint)
                .environment(\.appAccent, themeManager.accentColor)
        }
        // Lo que quedó sin red sube al volver a primer plano, sin abrir cada sección; al irse a
        // segundo plano con algo pendiente se le pide a iOS que lo intente con red.
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .active: PendingSyncCoordinator.syncNow()
            case .background: PendingSyncCoordinator.scheduleIfPending()
            default: break
            }
        }
    }
}
