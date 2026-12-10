import SwiftUI
import ComposeApp

/// Authentication state for the app
enum AuthState: Equatable {
    case loading
    case loggedOut
    case loggedIn
}

/// Centralized authentication manager using @EnvironmentObject pattern.
/// Created once in @main App and shared throughout the view hierarchy.
@MainActor
final class AuthManager: ObservableObject {
    /// F36 (QA 2026-11-13): cambios hechos sin red que aún no han subido. Cerrar sesión borra las
    /// bases locales y con ellas estos cambios; Android lo avisaba y iOS no.
    @Published private(set) var pendingOfflineChanges: Int = 0
    @Published private(set) var state: AuthState = .loading

    private var loginStateCancellable: Cancellable?
    private var settingsStateCancellable: Cancellable?
    private var checkTask: Task<Void, Never>?
    private var diagnosticsTask: Task<Void, Never>?

    /// Safety watchdog — if the LoginUiState StateFlow never resolves within
    /// this window, assume something went wrong in the Kotlin bridge and
    /// surface a logged-out state instead of leaving the user on a blank
    /// loading screen forever. Chosen to be well above the expected
    /// keychain-read + session-validate budget (<1 s on real devices, <3 s
    /// on cold-start simulators).
    private let loadingSafetyNetSeconds: UInt64 = 10

    init() {
        checkAuthState()
        observeSettingsState()
    }

    // MARK: - Private

    private func checkAuthState() {
        checkTask?.cancel()
        // `[weak self]` también fuera: los cierres de dentro ya la piden débil, y si el `Task` la
        // capturaba fuerte por debajo, esa debilidad no servía de nada (aviso de Swift 6).
        checkTask = Task { [weak self] in
            guard let self else { return }
            // Observe LoginViewModel's UI state
            let uiStateWrapper = KoinIOSHelperKt.koinHelper.observeLoginUiState()

            // Check current state immediately — if Kotlin already finished the
            // session check (e.g. VM was warm from a previous session), we
            // skip the loading phase entirely.
            if let currentState = uiStateWrapper.currentValue() {
                if currentState is LoginUiState.Success {
                    self.state = .loggedIn
                    return
                }
                if currentState is LoginUiState.Empty || currentState is LoginUiState.Error {
                    self.state = .loggedOut
                    return
                }
            }

            // Subscribe to login state changes. LoginViewModel is guaranteed
            // to emit either Success or Empty/Error once it finishes reading
            // the saved session from the Keychain and optionally validating
            // it against the server, so this subscription is the source of
            // truth. We no longer time out aggressively — showing the
            // LoadingView for a second on a slow device is strictly better
            // UX than flashing the Login screen and then bouncing to Home.
            loginStateCancellable = uiStateWrapper.watch { [weak self] newState in
                Task { @MainActor in
                    guard let self = self else { return }

                    if newState is LoginUiState.Success {
                        self.state = .loggedIn
                        self.diagnosticsTask?.cancel()
                    } else if newState is LoginUiState.Empty || newState is LoginUiState.Error {
                        self.state = .loggedOut
                        self.diagnosticsTask?.cancel()
                    }
                    // Any other state (Loading, CheckingServer, …) keeps us
                    // in `.loading`; RootView shows LoadingView meanwhile.
                }
            }

            // Watchdog: if after ~10 s we're still in `.loading`, something in
            // the Kotlin→Swift bridge has failed (the ViewModel should
            // always resolve). Log + default to logged-out so the user can
            // at least try to sign in manually.
            diagnosticsTask?.cancel()
            let timeoutSeconds = self.loadingSafetyNetSeconds
            diagnosticsTask = Task { [weak self] in
                try? await Task.sleep(nanoseconds: timeoutSeconds * 1_000_000_000)
                guard let self = self else { return }
                if self.state == .loading {
                    debugLog("⚠️ [AuthManager] LoginUiState did not resolve within \(timeoutSeconds)s — defaulting to loggedOut. This indicates a bug in the Kotlin session-check path.")
                    self.state = .loggedOut
                }
            }
        }
    }

    /// Observe SettingsViewModel for logout (same as Android)
    private func observeSettingsState() {
        let settingsWrapper = KoinIOSHelperKt.koinHelper.observeSettingsState()
        settingsStateCancellable = settingsWrapper.watch { [weak self] (settingsState: SettingsSettingsState) in
            Task { @MainActor in
                guard let self = self else { return }
                self.pendingOfflineChanges = Int(settingsState.pendingOfflineChanges)
                // SettingsViewModel sets shouldNavigateToLogin = true after logout
                if settingsState.shouldNavigateToLogin {
                    debugLog("🍎 [AuthManager] Logout detected, reloading login credentials...")
                    // El flag es un evento: si no se baja, la siguiente emisión de Ajustes (p. ej.
                    // crear una tarjeta cambia los pendientes) vuelve a echar al usuario al login.
                    KoinIOSHelperKt.koinHelper.consumeLogoutNavigation()
                    // IOS-3: los VM de features cachean la cuenta en su init y el helper es un
                    // singleton de proceso. Sin esto, entrar con otra cuenta del mismo servidor
                    // sin matar la app dejaba a Bookmarks evaluando la propiedad de las carpetas
                    // contra el usuario anterior. Aquí el logout ya ha terminado.
                    KoinIOSHelperKt.koinHelper.resetFeatureViewModels()
                    // Reload saved credentials in LoginViewModel for "remember me" functionality
                    KoinIOSHelperKt.koinHelper.reloadLoginCredentials()
                    self.state = .loggedOut
                }
            }
        }
    }

    /// Logout using SettingsViewModel (same as Android)
    func logout() {
        // La hoja de compartir no puede seguir ofreciendo los tableros de esta cuenta.
        ShareExtensionBridge.clearDestinations()
        KoinIOSHelperKt.koinHelper.logout()
    }

    deinit {
        checkTask?.cancel()
        diagnosticsTask?.cancel()
        loginStateCancellable?.cancel()
        settingsStateCancellable?.cancel()
    }
}
