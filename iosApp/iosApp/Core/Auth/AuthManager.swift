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
    @Published private(set) var state: AuthState = .loading

    private var loginStateCancellable: Cancellable?
    private var settingsStateCancellable: Cancellable?
    private var checkTask: Task<Void, Never>?

    init() {
        checkAuthState()
        observeSettingsState()
    }

    // MARK: - Private

    private func checkAuthState() {
        checkTask?.cancel()
        checkTask = Task {
            // Observe LoginViewModel's UI state
            let uiStateWrapper = KoinIOSHelperKt.koinHelper.observeLoginUiState()

            // Check current state immediately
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

            // Subscribe to login state changes
            loginStateCancellable = uiStateWrapper.watch { [weak self] newState in
                Task { @MainActor in
                    guard let self = self else { return }

                    if newState is LoginUiState.Success {
                        self.state = .loggedIn
                    } else if newState is LoginUiState.Empty || newState is LoginUiState.Error {
                        self.state = .loggedOut
                    }
                }
            }

            // Wait for ViewModel to finish checking saved session
            try? await Task.sleep(nanoseconds: 1_500_000_000)

            // Fallback: if still loading after timeout, assume no session
            if self.state == .loading {
                self.state = .loggedOut
            }
        }
    }

    /// Observe SettingsViewModel for logout (same as Android)
    private func observeSettingsState() {
        let settingsWrapper = KoinIOSHelperKt.koinHelper.observeSettingsState()
        settingsStateCancellable = settingsWrapper.watch { [weak self] (settingsState: SettingsSettingsState) in
            Task { @MainActor in
                guard let self = self else { return }
                // SettingsViewModel sets shouldNavigateToLogin = true after logout
                if settingsState.shouldNavigateToLogin {
                    print("🍎 [AuthManager] Logout detected, reloading login credentials...")
                    // Reload saved credentials in LoginViewModel for "remember me" functionality
                    KoinIOSHelperKt.koinHelper.reloadLoginCredentials()
                    self.state = .loggedOut
                }
            }
        }
    }

    /// Logout using SettingsViewModel (same as Android)
    func logout() {
        KoinIOSHelperKt.koinHelper.logout()
    }

    deinit {
        checkTask?.cancel()
        loginStateCancellable?.cancel()
        settingsStateCancellable?.cancel()
    }
}
