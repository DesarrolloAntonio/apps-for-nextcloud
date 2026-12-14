import SwiftUI
import WebKit
import ComposeApp

/// Login screen for authenticating with Nextcloud server
struct LoginView: View {
    @EnvironmentObject private var authManager: AuthManager
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    @StateObject private var viewModel = LoginViewModelWrapper()
    @State private var showManualLogin = false
    @State private var showQrScanner = false
    @FocusState private var focusedField: LoginField?
    /// The eye button on the password field, as on Android.
    @State private var isPasswordVisible = false

    enum LoginField {
        case serverUrl, username, password
    }

    var body: some View {
        GeometryReader { geometry in
            ZStack {
                // The Mist wash. The animated blue gradient and the floating clouds are gone: they were
                // tied to the blue and do not fit on the lavender (the design does not have them either).
                MistBackground()

                // Main content
                ScrollView {
                    VStack(spacing: 0) {
                        Spacer(minLength: geometry.size.height * 0.05)

                        // Logo section
                        logoSection
                            .padding(.bottom, 30)

                        // Login card - limit width on iPad for better layout
                        loginCard
                            .frame(maxWidth: horizontalSizeClass == .regular ? 500 : .infinity)
                            .padding(.horizontal, 24)

                        Spacer(minLength: 40)

                        // Footer
                        footerSection
                            .padding(.bottom, 20)
                    }
                    .frame(minHeight: geometry.size.height)
                }
            }
            .onTapGesture {
                focusedField = nil
            }
        }
        .sheet(item: $viewModel.webViewURL) { urlItem in
            NextcloudWebViewSheet(
                url: urlItem.url,
                onCancel: {
                    viewModel.cancelLogin()
                }
            )
        }
        .fullScreenCover(isPresented: $showQrScanner) {
            QRScannerView(
                onScanned: { scanned in
                    // Close it BEFORE processing: if the code is good the login starts right away, and
                    // if not, the warning has to show on the login screen and not behind the camera.
                    showQrScanner = false
                    viewModel.loginWithScannedLink(scanned)
                },
                onDismiss: { showQrScanner = false }
            )
        }
        .alert("Error", isPresented: $viewModel.showError) {
            Button("OK") { viewModel.clearError() }
        } message: {
            Text(viewModel.error ?? "Unknown error")
        }
        // Note: Login success is auto-detected by AuthManager via LoginUiState watcher
    }

    // MARK: - Logo Section

    private var logoSection: some View {
        let s = MistScheme.current(colorScheme)
        return VStack(spacing: 14) {
            // The design's mark: a 92 pt square with the hero gradient, not a loose icon with a
            // halo. On the lavender the white halo was not visible.
            Image(systemName: "cloud.fill")
                .font(.system(size: 46, weight: .medium))
                .foregroundStyle(.white)
                .frame(width: 92, height: 92)
                .background { MistHeroSurface(tint: accent, radius: 30) }

            VStack(spacing: 6) {
                Text("Apps for Nextcloud")
                    .font(.system(size: 35, weight: .bold))
                    .tracking(-1.1)
                    .foregroundStyle(s.label)

                Text("Deck · Bookmarks · News · Notes")
                    .font(.system(size: 15))
                    .foregroundStyle(s.secondary)
            }
        }
    }

    /// The design's field: a 52 pt pill with `fieldBg` and a card edge.
    private func mistField<Content: View>(
        systemImage: String,
        isFocused: Bool,
        hasError: Bool,
        @ViewBuilder content: () -> Content
    ) -> some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 10) {
            Image(systemName: systemImage)
                .font(.system(size: 17))
                .foregroundStyle(accent)
            content()
        }
        .padding(.horizontal, 16)
        .frame(height: 52)
        .background(Capsule().fill(s.fieldBg))
        .overlay {
            Capsule().strokeBorder(
                hasError ? s.error : (isFocused ? accent : s.cardRim),
                lineWidth: hasError || isFocused ? 1.5 : 0.5
            )
        }
    }

    // MARK: - Login Card

    private var loginCard: some View {
        VStack(spacing: 20) {
            // Card header
            VStack(spacing: 6) {
                Text("Connect to Server")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(MistScheme.current(colorScheme).label)

                Text("Enter your Nextcloud server address")
                    .font(.system(size: 13))
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
                    .multilineTextAlignment(.center)
            }

            // Server URL input
            serverUrlField

            if showManualLogin {
                // Username field
                usernameField

                // Password field
                passwordField

                // Remember me toggle
                // The change is pushed to Kotlin RIGHT AWAY, not when Connect is tapped.
                //
                // The Toggle used to write only to Swift's `@Published` and the value was sent to
                // Kotlin on login (`performLogin`). Meanwhile, the state observer does an "always sync"
                // from Kotlin on EVERY emission (and the state emits when typing the username or
                // password), so it put the toggle back: you unchecked it, typed a letter and it was
                // checked again. It was impossible to sign in without remembering the session.
                Toggle(isOn: Binding(
                    get: { viewModel.rememberSession },
                    set: { newValue in
                        viewModel.rememberSession = newValue
                        viewModel.updateRememberSession(remember: newValue)
                    }
                )) {
                    // The label used to say just "Remember me" and looked broken ("the password is not
                    // remembered"). It is not: the password is **deliberately not stored** (the session
                    // uses a revocable app password; the primary password opens mail, files and
                    // settings). Only the label was wrong.
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Remember username and server")
                            .font(.subheadline)
                        // Do not over-promise: the keychain stores it **if the user accepts** when iOS
                        // offers it. The fields already carry `textContentType`, which is what triggers
                        // that offer.
                        Text("Your password is never saved here — the iOS keychain can store it")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    // Outside a `Form`, SwiftUI does NOT toggle a `Toggle` when its text is tapped; only
                    // the switch responds, which is small, while the text is the big part that invites
                    // a tap. Measured with real touches. The gesture goes ONLY on the text: put on the
                    // whole `Toggle`, tapping the switch would change it twice and leave it unchanged.
                    .contentShape(Rectangle())
                    .onTapGesture {
                        let newValue = !viewModel.rememberSession
                        viewModel.rememberSession = newValue
                        viewModel.updateRememberSession(remember: newValue)
                    }
                }
                .tint(accent)
                // Fixed identifier for the UI test: finding it by the visible text tied the test to
                // the wording, and changing the wording would have broken it.
                .accessibilityIdentifier("rememberSessionToggle")
            }

            // Connect button
            connectButton

            // Divider
            dividerSection

            // Manual login toggle
            Button {
                withAnimation(.easeInOut(duration: 0.3)) {
                    showManualLogin.toggle()
                    viewModel.toggleManualLogin()
                }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: showManualLogin ? "globe" : "person.badge.key")
                    Text(showManualLogin ? "Login via Browser" : "Login with Credentials")
                }
                .font(.system(size: 17, weight: .medium))
                .frame(maxWidth: .infinity)
                .frame(height: 52)
                .foregroundStyle(accent)
                .background(Capsule().fill(MistScheme.current(colorScheme).fieldBg))
                .overlay { Capsule().strokeBorder(MistScheme.current(colorScheme).cardRim, lineWidth: 0.5) }
            }

            // QR login: the one from *Settings → Security → Create app password*.
            Button {
                focusedField = nil
                showQrScanner = true
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "qrcode.viewfinder")
                    Text("Scan QR Code")
                }
                .font(.system(size: 17, weight: .medium))
                .frame(maxWidth: .infinity)
                .frame(height: 52)
                .foregroundStyle(accent)
                .background(Capsule().fill(MistScheme.current(colorScheme).fieldBg))
                .overlay { Capsule().strokeBorder(MistScheme.current(colorScheme).cardRim, lineWidth: 0.5) }
            }
        }
        .padding(.horizontal, 18)
        .padding(.top, 22)
        .padding(.bottom, 20)
        .mistCard(radius: MistScheme.cardRadius)
    }

    private var serverUrlField: some View {
        VStack(alignment: .leading, spacing: 6) {
            mistField(systemImage: "link",
                      isFocused: focusedField == .serverUrl,
                      hasError: viewModel.urlError) {
                TextField("e.g. cloud.yourdomain.com", text: $viewModel.serverUrl)
                    // The UI tests find it by this, not by the placeholder: changing the example
                    // text made the BaseUITest login stop finding the field.
                    .accessibilityIdentifier("login_server")
                    .textContentType(.URL)
                    .autocapitalization(.none)
                    .autocorrectionDisabled()
                    .keyboardType(.URL)
                    .focused($focusedField, equals: .serverUrl)
                    .submitLabel(showManualLogin ? .next : .go)
                    .onSubmit {
                        if showManualLogin {
                            focusedField = .username
                        } else {
                            viewModel.startLogin()
                        }
                    }
            }

            if viewModel.urlError {
                Label("Please enter a valid server URL", systemImage: "exclamationmark.triangle")
                    .font(.caption)
                    .foregroundStyle(.red)
            }

            // A warning, not an error. It does not appear for local network addresses.
            if viewModel.insecureConnectionWarning {
                Label(
                    "This connection isn't encrypted. Anyone on the network between you and "
                        + "the server can read your password and your data. Use https:// if "
                        + "your server supports it.",
                    systemImage: "exclamationmark.shield"
                )
                .font(.caption)
                .foregroundStyle(.red)
                .fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    private var usernameField: some View {
        VStack(alignment: .leading, spacing: 6) {
            mistField(systemImage: "person",
                      isFocused: focusedField == .username,
                      hasError: viewModel.usernameError != nil) {
                TextField("Username", text: $viewModel.username)
                    .textContentType(.username)
                    .autocapitalization(.none)
                    .autocorrectionDisabled()
                    .focused($focusedField, equals: .username)
                    .submitLabel(.next)
                    .onSubmit {
                        focusedField = .password
                    }
            }

            if let error = viewModel.usernameError {
                Label(error, systemImage: "exclamationmark.triangle")
                    .font(.caption)
                    .foregroundStyle(.red)
            }
        }
        .transition(.opacity.combined(with: .move(edge: .top)))
    }

    private var passwordField: some View {
        VStack(alignment: .leading, spacing: 6) {
            mistField(systemImage: "lock",
                      isFocused: focusedField == .password,
                      hasError: viewModel.passwordError != nil) {
                HStack(spacing: 8) {
                    Group {
                        if isPasswordVisible {
                            TextField("Password", text: $viewModel.password)
                                .autocapitalization(.none)
                                .autocorrectionDisabled()
                        } else {
                            SecureField("Password", text: $viewModel.password)
                        }
                    }
                    .textContentType(.password)
                    .focused($focusedField, equals: .password)
                    .submitLabel(.go)
                    .onSubmit {
                        viewModel.performManualLogin()
                    }

                    Button {
                        isPasswordVisible.toggle()
                        // Changing field takes its focus away: give it back so typing can continue.
                        focusedField = .password
                    } label: {
                        Image(systemName: isPasswordVisible ? "eye.slash" : "eye")
                            .foregroundStyle(.secondary)
                            .frame(width: 32, height: 32)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(isPasswordVisible ? "Hide password" : "Show password")
                }
            }

            if let error = viewModel.passwordError {
                Label(error, systemImage: "exclamationmark.triangle")
                    .font(.caption)
                    .foregroundStyle(.red)
            }
        }
        .transition(.opacity.combined(with: .move(edge: .top)))
    }

    private var connectButton: some View {
        let mist = MistScheme.current(colorScheme)
        return Button {
            focusedField = nil
            if showManualLogin {
                viewModel.performManualLogin()
            } else {
                viewModel.startLogin()
            }
        } label: {
            HStack(spacing: 12) {
                if viewModel.isLoading {
                    ProgressView()
                        .tint(.white)
                } else {
                    Text(showManualLogin ? "Sign In" : "Connect")
                        .fontWeight(.semibold)
                    Image(systemName: "arrow.right")
                }
            }
            .frame(maxWidth: .infinity)
            .frame(height: 52)
            .background(Capsule().fill(canConnect
                                       ? AnyShapeStyle(accent)
                                       : AnyShapeStyle(mist.fieldBg)))
            .foregroundStyle(canConnect ? accent.mistOnColor : mist.tertiary)
            .shadow(color: accent.opacity(canConnect ? 0.24 : 0), radius: 10, x: 0, y: 8)
        }
        .disabled(viewModel.isLoading || !canConnect)
    }

    private var canConnect: Bool {
        if showManualLogin {
            return !viewModel.serverUrl.isEmpty && !viewModel.username.isEmpty && !viewModel.password.isEmpty
        } else {
            return !viewModel.serverUrl.isEmpty
        }
    }

    private var dividerSection: some View {
        HStack {
            Rectangle()
                .fill(MistScheme.current(colorScheme).separator)
                .frame(height: 0.5)
            Text("or")
                .font(.system(size: 13))
                .foregroundStyle(MistScheme.current(colorScheme).tertiary)
            Rectangle()
                .fill(MistScheme.current(colorScheme).separator)
                .frame(height: 0.5)
        }
    }

    // MARK: - Footer Section

    private var footerSection: some View {
        VStack(spacing: 12) {
            HStack(spacing: 4) {
                Image(systemName: "lock.shield.fill")
                Text("Your data stays on your server")
            }
            .font(.system(size: 13))
            .foregroundStyle(MistScheme.current(colorScheme).secondary)

            // These two buttons only exist when there is a URL to open, and the source of truth is
            // the same as in Compose (`AppLinks`, in core/model) so that both platforms do not
            // drift apart. While no policy is published, nothing is drawn.
            if AppLinks.shared.hasPrivacyPolicy || AppLinks.shared.hasHelp {
                HStack(spacing: 16) {
                    if AppLinks.shared.hasPrivacyPolicy,
                       let url = URL(string: AppLinks.shared.PRIVACY_POLICY) {
                        Link("Privacy Policy", destination: url)
                            .accessibilityIdentifier("login_privacy")
                    }
                    if AppLinks.shared.hasPrivacyPolicy && AppLinks.shared.hasHelp {
                        Text("·")
                    }
                    if AppLinks.shared.hasHelp,
                       let url = URL(string: AppLinks.shared.HELP) {
                        Link("Help", destination: url)
                            .accessibilityIdentifier("login_help")
                    }
                }
                .font(.caption)
                .foregroundStyle(.white.opacity(0.6))
            }
        }
    }
}

// MARK: - Floating Clouds Animation
// MARK: - Nextcloud WebView Sheet (OAuth)

struct NextcloudWebViewSheet: View {
    let url: String
    let onCancel: () -> Void

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            NextcloudWebView(url: url)
                .ignoresSafeArea(edges: .bottom)
                .navigationTitle("Sign In")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Cancel") {
                            onCancel()
                            dismiss()
                        }
                    }
                }
        }
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
    }
}

// MARK: - WKWebView wrapper for Nextcloud OAuth

struct NextcloudWebView: UIViewRepresentable {
    let url: String

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()

        let webView = WKWebView(frame: .zero, configuration: configuration)
        webView.navigationDelegate = context.coordinator
        webView.allowsBackForwardNavigationGestures = true

        if let loginURL = URL(string: url) {
            let request = URLRequest(url: loginURL)
            webView.load(request)
        }

        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        // No update needed
    }

    func makeCoordinator() -> Coordinator {
        Coordinator()
    }

    class Coordinator: NSObject, WKNavigationDelegate {
        func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            // Nextcloud Login Flow v2 handles everything via polling
            // Just allow all navigation
            decisionHandler(.allow)
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            // Login completion is handled by polling in the ViewModel
        }
    }
}

// MARK: - WebView URL Item (for sheet presentation)

struct WebViewURL: Identifiable {
    let id = UUID()
    let url: String
}

// MARK: - ViewModel Wrapper

@MainActor
class LoginViewModelWrapper: ObservableObject {
    @Published var serverUrl: String = ""
    @Published var username: String = ""
    @Published var password: String = ""
    @Published var rememberSession: Bool = false
    @Published var urlError: Bool = false
    /// The server is reached over `http://` at an internet address. A warning, not an error: it
    /// does not block the login. Kotlin decides it (`isInsecurePublicServer`) so that Android and
    /// iOS warn in exactly the same cases.
    @Published var insecureConnectionWarning: Bool = false
    @Published var usernameError: String?
    @Published var passwordError: String?
    @Published var isLoading: Bool = false
    @Published var error: String?
    @Published var showError: Bool = false
    @Published var webViewURL: WebViewURL?  // For sheet(item:) presentation
    @Published var isLoggedIn: Bool = false

    private let viewModel: LoginViewModel
    private var uiStateCancellable: Cancellable?
    private var formStateCancellable: Cancellable?
    private var manualLoginStateCancellable: Cancellable?

    init() {
        self.viewModel = KoinHelper.shared.getLoginViewModel()
        observeState()
    }

    private func observeState() {
        debugLog("🍎 [LoginViewModelWrapper] observeState() called - setting up observers")

        // Observe UI State
        // Note: Even though FlowWrapper uses Dispatchers.Main (Kotlin),
        // we need MainActor.run to ensure SwiftUI @Published updates work correctly
        let uiStateWrapper = KoinIOSHelperKt.koinHelper.observeLoginUiState()
        uiStateCancellable = uiStateWrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.handleUiState(state)
            }
        }

        // Observe Form State
        let formStateWrapper = KoinIOSHelperKt.koinHelper.observeLoginFormState()
        formStateCancellable = formStateWrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.handleFormState(state)
            }
        }

        // Observe Manual Login State (for saved credentials)
        debugLog("🍎 [LoginViewModelWrapper] Setting up ManualLoginState observer...")
        let manualLoginWrapper = KoinIOSHelperKt.koinHelper.observeManualLoginState()

        // Check current value immediately
        if let currentValue = manualLoginWrapper.currentValue() {
            debugLog("🍎 [LoginViewModelWrapper] ManualLoginState current value - username present: \(!currentValue.username.isEmpty), password present: \(!currentValue.password.isEmpty), rememberSession: \(currentValue.rememberSession)")
        } else {
            debugLog("🍎 [LoginViewModelWrapper] ManualLoginState current value is nil")
        }

        manualLoginStateCancellable = manualLoginWrapper.watch { [weak self] state in
            debugLog("🍎 [LoginViewModelWrapper] ManualLoginState watch callback received")
            Task { @MainActor in
                self?.handleManualLoginState(state)
            }
        }
        debugLog("🍎 [LoginViewModelWrapper] All observers set up")
    }

    private func handleUiState(_ state: LoginUiState) {
        debugLog("🍎 [LoginView] UI State changed: \(type(of: state))")

        switch state {
        case is LoginUiState.Empty:
            isLoading = false
            webViewURL = nil

        case is LoginUiState.Loading, is LoginUiState.CheckingServer:
            isLoading = true
            debugLog("🍎 [LoginView] Loading/CheckingServer...")

        case let waiting as LoginUiState.WaitingForBrowserLogin:
            isLoading = false
            debugLog("🍎 [LoginView] WaitingForBrowserLogin - URL: \(waiting.loginUrl)")
            // Use webViewURL for sheet(item:) - this automatically shows the sheet
            webViewURL = WebViewURL(url: waiting.loginUrl)

        case is LoginUiState.Success:
            isLoading = false
            webViewURL = nil
            isLoggedIn = true
            debugLog("🍎 [LoginView] Login SUCCESS!")

        case let errorState as LoginUiState.Error:
            isLoading = false
            webViewURL = nil
            error = errorState.message
            showError = true
            debugLog("🍎 [LoginView] Error: \(errorState.message)")

        default:
            debugLog("🍎 [LoginView] Unknown state: \(state)")
            break
        }
    }

    private func handleFormState(_ state: LoginFormState) {
        // Only update if different to avoid binding loop
        if serverUrl.isEmpty && !state.serverUrl.isEmpty {
            serverUrl = state.serverUrl
        }
        urlError = state.urlError
        insecureConnectionWarning = state.insecureConnectionWarning
        if state.isPolling {
            isLoading = true
        }
    }

    private func handleManualLoginState(_ state: ManualLoginState) {
        debugLog("🍎 [LoginView] ManualLoginState received:")
        debugLog("🍎   - username isEmpty: \(state.username.isEmpty)")
        debugLog("🍎   - password isEmpty: \(state.password.isEmpty)")
        debugLog("🍎   - rememberSession: \(state.rememberSession)")
        debugLog("🍎   - Current Swift username isEmpty: \(username.isEmpty)")
        debugLog("🍎   - Current Swift password isEmpty: \(password.isEmpty)")

        // Sync saved credentials from Kotlin ViewModel
        // Update username if Kotlin has a value and it's different from current
        if !state.username.isEmpty && state.username != username {
            username = state.username
            debugLog("🍎   -> Updated Swift username (isEmpty: \(username.isEmpty))")
        }
        // Update password if Kotlin has a value and it's different from current
        if !state.password.isEmpty && state.password != password {
            password = state.password
            debugLog("🍎   -> Updated Swift password (set)")
        }
        // Always sync rememberSession from Kotlin
        if state.rememberSession != rememberSession {
            rememberSession = state.rememberSession
            debugLog("🍎   -> Updated Swift rememberSession to: \(rememberSession)")
        }
        // Sync errors
        if let error = state.usernameError {
            usernameError = error
        }
        if let error = state.passwordError {
            passwordError = error
        }
    }

    func startLogin() {
        debugLog("🍎 [LoginView] startLogin() called with serverUrl: \(serverUrl)")

        guard !serverUrl.isEmpty else {
            withAnimation {
                urlError = true
            }
            return
        }

        withAnimation {
            urlError = false
        }

        // Normalize URL
        var url = serverUrl
        if !url.hasPrefix("http://") && !url.hasPrefix("https://") {
            url = "https://" + url
        }

        debugLog("🍎 [LoginView] Calling viewModel.startLoginFlow() with URL: \(url)")
        viewModel.updateServerUrl(newUrl: url)
        viewModel.startLoginFlow()
    }

    func performManualLogin() {
        var hasError = false

        if serverUrl.isEmpty {
            withAnimation { urlError = true }
            hasError = true
        }

        if username.isEmpty {
            withAnimation { usernameError = "Username is required" }
            hasError = true
        } else {
            usernameError = nil
        }

        if password.isEmpty {
            withAnimation { passwordError = "Password is required" }
            hasError = true
        } else {
            passwordError = nil
        }

        guard !hasError else { return }

        // Normalize URL
        var url = serverUrl
        if !url.hasPrefix("http://") && !url.hasPrefix("https://") {
            url = "https://" + url
        }

        viewModel.updateServerUrl(newUrl: url)
        viewModel.updateManualUsername(newUsername: username)
        viewModel.updateManualPassword(newPassword: password)
        viewModel.updateRememberSession(remember: rememberSession)
        viewModel.performManualLogin()
    }

    /// Pushes the toggle to Kotlin as soon as the user changes it. See the Toggle's comment:
    /// without this, the observer's "always sync" put it back on the next emission.
    func updateRememberSession(remember: Bool) {
        viewModel.updateRememberSession(remember: remember)
    }

    func toggleManualLogin() {
        viewModel.toggleManualLogin()
    }

    /// Takes whatever the camera read. The text is untrusted input (anyone can print a QR), so
    /// whoever decides whether it is a login is the Kotlin parser, the same one Android uses.
    func loginWithScannedLink(_ raw: String) {
        viewModel.loginWithScannedLink(raw: raw)
    }

    func cancelLogin() {
        viewModel.cancelPolling()
        webViewURL = nil
    }

    func clearError() {
        viewModel.clearErrors()
        error = nil
        showError = false
    }

    deinit {
        uiStateCancellable?.cancel()
        formStateCancellable?.cancel()
        manualLoginStateCancellable?.cancel()
    }
}
