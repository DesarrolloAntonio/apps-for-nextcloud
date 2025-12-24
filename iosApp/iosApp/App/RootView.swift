import SwiftUI
import ComposeApp

/// Root view that handles authentication state and navigation
struct RootView: View {
    @StateObject private var authState = AuthStateObserver()

    var body: some View {
        Group {
            switch authState.state {
            case .loading:
                LoadingView()
            case .loggedOut:
                LoginView()
            case .loggedIn:
                MainTabView()
            }
        }
        .animation(.easeInOut, value: authState.state)
    }
}

// MARK: - Auth State

enum AuthState: Equatable {
    case loading
    case loggedOut
    case loggedIn
}

@MainActor
class AuthStateObserver: ObservableObject {
    @Published var state: AuthState = .loading

    private var task: Task<Void, Never>?
    private let loginViewModel: LoginViewModel
    private var uiStateCancellable: Cancellable?

    init() {
        self.loginViewModel = KoinHelper.shared.getLoginViewModel()
        setupNotificationObservers()
        checkAuthState()
    }

    private func setupNotificationObservers() {
        NotificationCenter.default.addObserver(
            forName: .userDidLogin,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                self?.onLoginSuccess()
            }
        }

        NotificationCenter.default.addObserver(
            forName: .userDidLogout,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                self?.onLogout()
            }
        }
    }

    func checkAuthState() {
        task?.cancel()
        task = Task {
            // Observe the LoginViewModel's UI state to check for existing session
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
                guard let self = self else { return }

                if newState is LoginUiState.Success {
                    self.state = .loggedIn
                } else if newState is LoginUiState.Empty || newState is LoginUiState.Error {
                    if self.state == .loading {
                        self.state = .loggedOut
                    }
                }
            }

            // Brief delay to let ViewModel check for saved session
            try? await Task.sleep(nanoseconds: 500_000_000)

            // If still loading, default to logged out
            if self.state == .loading {
                self.state = .loggedOut
            }
        }
    }

    func onLoginSuccess() {
        state = .loggedIn
    }

    func onLogout() {
        state = .loggedOut
    }

    deinit {
        task?.cancel()
        uiStateCancellable?.cancel()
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

                Text("Nextcloud Apps")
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
