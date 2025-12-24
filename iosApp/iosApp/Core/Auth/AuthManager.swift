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

    private var uiStateCancellable: Cancellable?
    private var checkTask: Task<Void, Never>?

    init() {
        checkAuthState()
    }

    // MARK: - Public API

    /// Call when login succeeds
    func onLoginSuccess() {
        state = .loggedIn
    }

    /// Call when logout completes
    func onLogout() {
        state = .loggedOut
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
            }

            // Subscribe to state changes
            uiStateCancellable = uiStateWrapper.watch { [weak self] newState in
                Task { @MainActor in
                    guard let self = self else { return }

                    if newState is LoginUiState.Success {
                        self.state = .loggedIn
                    } else if newState is LoginUiState.Empty || newState is LoginUiState.Error {
                        if self.state == .loading {
                            self.state = .loggedOut
                        }
                    }
                }
            }

            // Brief delay for ViewModel to check saved session
            try? await Task.sleep(nanoseconds: 500_000_000)

            // Default to logged out if still loading
            if self.state == .loading {
                self.state = .loggedOut
            }
        }
    }

    /// Logout and clear session
    func logout() async {
        KoinIOSHelperKt.koinHelper.logout { [weak self] in
            Task { @MainActor in
                self?.state = .loggedOut
            }
        }
    }

    deinit {
        checkTask?.cancel()
        uiStateCancellable?.cancel()
    }
}
