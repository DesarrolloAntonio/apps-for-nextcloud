import SwiftUI
import UIKit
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
    /// Changes made offline that haven't been uploaded yet. Logging out deletes the local databases
    /// and these changes with them, so Settings warns about it first.
    @Published private(set) var pendingOfflineChanges: Int = 0
    @Published private(set) var state: AuthState = .loading {
        didSet { askToSignInAgainIfNeeded() }
    }

    private var loginStateCancellable: Cancellable?
    private var settingsStateCancellable: Cancellable?
    private var sessionRejectedCancellable: Cancellable?
    private var checkTask: Task<Void, Never>?
    private var diagnosticsTask: Task<Void, Never>?

    /// The server no longer accepts the stored session: its app password was revoked or has expired.
    private var isSessionRejected = false
    /// The dialog has already been shown for this session. "Not now" is an answer: what is on the device can still
    /// be read.
    private var hasAskedToSignInAgain = false

    /// Safety watchdog — if the LoginUiState StateFlow never resolves within
    /// this window, assume something went wrong in the Kotlin bridge and
    /// surface a logged-out state instead of leaving the user on a blank
    /// loading screen forever. Resolving it only takes reading the keychain: the server is
    /// asked afterwards, so one that does not answer never gets here.
    private let loadingSafetyNetSeconds: UInt64 = 10

    init() {
        checkAuthState()
        observeSettingsState()
        observeSessionRejected()
    }

    // MARK: - Private

    private func checkAuthState() {
        checkTask?.cancel()
        // `[weak self]` on the outer closure too: if the `Task` captured it strongly, the weak captures of
        // the closures inside would be useless (Swift 6 warns about it).
        checkTask = Task { [weak self] in
            guard let self else { return }
            // Observe LoginViewModel's UI state
            let uiStateWrapper = KoinIOSHelperKt.koinHelper.observeLoginUiState()

            // Subscribe to login state changes. LoginViewModel always emits either
            // Success or Empty/Error once it has read the saved session from the
            // Keychain, so this subscription is the source of truth. There is no short
            // timeout on purpose: showing the LoadingView for a second on a slow device is
            // better than flashing the Login screen and then bouncing to Home.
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
                    // The flag is an event: if it isn't reset, the next Settings emission (e.g. creating a card
                    // changes the pending count) would throw the user back to the login again.
                    KoinIOSHelperKt.koinHelper.consumeLogoutNavigation()
                    self.goToLogin()
                }
            }
        }
    }

    /// To the login screen, once the session has ended.
    private func goToLogin() {
        // These ViewModels cache the account in their init and the helper is a process-wide
        // singleton. Without this, signing in with another account of the same server without killing
        // the app would leave Bookmarks evaluating folder ownership against the previous user.
        KoinIOSHelperKt.koinHelper.resetFeatureViewModels()
        // Reload saved credentials in LoginViewModel for "remember me" functionality
        KoinIOSHelperKt.koinHelper.reloadLoginCredentials()
        state = .loggedOut
    }

    // MARK: - Rejected session

    private func observeSessionRejected() {
        let wrapper = KoinIOSHelperKt.koinHelper.observeSessionRejected()
        sessionRejectedCancellable = wrapper.watch { [weak self] rejected in
            Task { @MainActor in
                guard let self = self else { return }
                self.isSessionRejected = rejected.boolValue
                if !self.isSessionRejected { self.hasAskedToSignInAgain = false }
                self.askToSignInAgainIfNeeded()
            }
        }
    }

    /// No "Retry" will fix a rejected session, so the dialog says what is happening. Only with the app open: on the
    /// login screen the 401 is about the credentials being tried, and it already has its own message.
    private func askToSignInAgainIfNeeded() {
        guard isSessionRejected, state == .loggedIn, !hasAskedToSignInAgain else { return }
        hasAskedToSignInAgain = true

        let alert = UIAlertController(
            title: "Your session has ended",
            message: "The server no longer accepts this device's sign-in: its app password was revoked "
                + "or has expired. Sign in again to keep syncing. Nothing on this device is deleted, "
                + "unless you sign in with another account.",
            preferredStyle: .alert
        )
        alert.addAction(UIAlertAction(title: "Not now", style: .cancel))
        alert.addAction(UIAlertAction(title: "Sign in again", style: .default) { [weak self] _ in
            self?.signInAgain()
        })
        // From UIKit and not with `.alert`, which is presented by the view that declares it: on the iPad that view
        // is under the `fullScreenCover` of the open section, and anywhere it can be under a sheet.
        Task { await URLUtils.presentOnTop(alert) }
    }

    /// Drops only the session. The local data stays, changes not uploaded included, for when the same account signs
    /// in again.
    private func signInAgain() {
        Task {
            do {
                try await KoinIOSHelperKt.koinHelper.signInAgain()
                goToLogin()
            } catch {
                debugLog("🍎 [AuthManager] Could not drop the rejected session: \(error)")
            }
        }
    }

    /// Logout using SettingsViewModel (same as Android)
    func logout() {
        // The share sheet must not keep offering this account's boards.
        ShareExtensionBridge.clearDestinations()
        KoinIOSHelperKt.koinHelper.logout()
    }

    deinit {
        checkTask?.cancel()
        diagnosticsTask?.cancel()
        loginStateCancellable?.cancel()
        settingsStateCancellable?.cancel()
        sessionRejectedCancellable?.cancel()
    }
}
