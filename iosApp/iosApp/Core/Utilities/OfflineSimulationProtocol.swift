#if DEBUG
import Foundation
import ComposeApp
import MapLibre

// MARK: - Offline Blocking URLProtocol

/// Custom URLProtocol that intercepts and blocks network requests when offline mode is active.
/// This is the proper way to simulate offline mode - it intercepts requests BEFORE they are sent.
///
/// URLProtocol operates at the URL Loading System level, meaning requests are blocked
/// before NSURLSession even attempts to send them to the network.
final class OfflineBlockingProtocol: URLProtocol {

    /// Determines if this protocol should handle the given request.
    /// Returns `true` to intercept (and block) the request, `false` to let it through.
    override class func canInit(with request: URLRequest) -> Bool {
        // Only intercept when offline mode is active
        guard OfflineSimulation.isOffline else { return false }

        // Allow auth-related requests through, so a test can sign in with everything else blocked
        if OfflineSimulation.shouldAllowRequest(url: request.url) {
            return false
        }

        // Intercept (block) everything else
        return true
    }

    override class func canonicalRequest(for request: URLRequest) -> URLRequest {
        return request
    }

    override func startLoading() {
        // Return offline error immediately - request never goes to network
        let error = NSError(
            domain: NSURLErrorDomain,
            code: NSURLErrorNotConnectedToInternet,
            userInfo: [
                NSLocalizedDescriptionKey: "The Internet connection appears to be offline. (Simulated)",
                NSURLErrorFailingURLErrorKey: request.url as Any
            ]
        )

        debugLog("🚫 [OfflineBlockingProtocol] Blocking: \(request.url?.absoluteString ?? "unknown")")
        client?.urlProtocol(self, didFailWithError: error)
    }

    override func stopLoading() {
        // No-op - request is already complete
    }
}

// MARK: - Slow Network URLProtocol

/// Simulated slow network (`--simulate-slow-network`): delays each request by `delay` seconds and then
/// performs it for real. It replaces Network Link Conditioner (a system setting) to check
/// that the loading indicators hold until the data arrives.
final class SlowNetworkProtocol: URLProtocol {
    static var delay: TimeInterval = 4

    /// Internal session without this protocol: the real request does not go through here again.
    private static let passthrough = URLSession(configuration: .default)
    private var innerTask: URLSessionDataTask?
    private var cancelled = false

    override class func canInit(with request: URLRequest) -> Bool {
        OfflineSimulation.isSlow && !OfflineSimulation.shouldAllowRequest(url: request.url)
    }

    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        let request = self.request
        DispatchQueue.global().asyncAfter(deadline: .now() + Self.delay) { [weak self] in
            guard let self, !self.cancelled else { return }
            debugLog("🐢 [SlowNetworkProtocol] +\(Self.delay)s: \(request.url?.absoluteString ?? "?")")
            self.innerTask = Self.passthrough.dataTask(with: request) { data, response, error in
                if let response { self.client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed) }
                if let data { self.client?.urlProtocol(self, didLoad: data) }
                if let error {
                    self.client?.urlProtocol(self, didFailWithError: error)
                } else {
                    self.client?.urlProtocolDidFinishLoading(self)
                }
            }
            self.innerTask?.resume()
        }
    }

    override func stopLoading() {
        cancelled = true
        innerTask?.cancel()
    }
}

// MARK: - Offline Simulation Manager

/// Manages offline simulation for E2E testing.
///
/// This implementation uses Ktor's `usePreconfiguredSession` API to inject a URLSession
/// configured with `OfflineBlockingProtocol`. This properly blocks requests BEFORE
/// they are sent to the network (unlike method swizzling which cancels after sending).
///
/// Usage:
/// 1. Launch app with `--simulate-offline` to enable offline mode
/// 2. Launch app with `--simulate-online` to restore normal networking
///
/// **Important**: `configureIfNeeded()` must be called BEFORE `doInitKoin()` so that
/// the custom URLSession is available when Ktor's HttpClient is created.
enum OfflineSimulation {

    /// When `true`, network requests are blocked via URLProtocol.
    static var isOffline = false

    /// Launch argument that activates offline simulation.
    static let launchArgument = "--simulate-offline"

    /// Launch argument for explicit online mode.
    static let onlineArgument = "--simulate-online"

    /// Slow network: each request takes `SlowNetworkProtocol.delay` s longer. See `SlowNetworkProtocol`.
    static var isSlow = false
    static let slowArgument = "--simulate-slow-network"

    /// URL paths that should NOT be blocked even in offline mode: signing in and checking the session.
    private static let allowedPaths: [String] = [
        "/ocs/v2.php/cloud/user",           // User info check
        "/ocs/v1.php/cloud/capabilities",   // Server capabilities
        "/status.php",                       // Server status
        "/index.php/login",                  // Login flow
        "/remote.php/dav"                    // WebDAV (for session validation)
    ]

    /// Check if a URL should be allowed through even in offline mode.
    static func shouldAllowRequest(url: URL?) -> Bool {
        guard let url = url else { return false }
        let path = url.path.lowercased()
        return allowedPaths.contains { path.contains($0.lowercased()) }
    }

    /// Call once at app launch to configure offline mode if needed.
    /// **Must be called BEFORE doInitKoin()**.
    static func configureIfNeeded() {
        let args = ProcessInfo.processInfo.arguments

        if args.contains(launchArgument) {
            isOffline = true
            configureKtorSession()
            blockPicturesAndMaps()
            debugLog("⚠️ [OfflineSimulation] OFFLINE mode — network requests will be blocked")
        } else if args.contains(slowArgument) {
            isSlow = true
            configureKtorSession(protocolClass: SlowNetworkProtocol.self)
            debugLog("🐢 [OfflineSimulation] SLOW mode — +\(SlowNetworkProtocol.delay)s per request")
        } else if args.contains(onlineArgument) {
            isOffline = false
            clearKtorSession()
            debugLog("✅ [OfflineSimulation] ONLINE mode — normal networking")
        }
    }

    /// Configures Ktor to use a URLSession with our blocking URLProtocol.
    private static func configureKtorSession(protocolClass: AnyClass = OfflineBlockingProtocol.self) {
        // Create URLSessionConfiguration with our blocking protocol
        let config = URLSessionConfiguration.default
        config.protocolClasses = [protocolClass] + (config.protocolClasses ?? [])

        // Create the delegate that Ktor requires (via bridge)
        // KtorNSURLSessionDelegate is an NSObject that implements URLSessionDelegate
        let ktorDelegate = URLSessionBridge.shared.createDelegate()

        // Cast to URLSessionDelegate (KtorNSURLSessionDelegate conforms to it in ObjC)
        guard let delegate = ktorDelegate as? URLSessionDelegate else {
            debugLog("❌ [OfflineSimulation] Failed to cast KtorNSURLSessionDelegate to URLSessionDelegate")
            return
        }

        // Create the session with our config and Ktor's delegate
        let session = URLSession(
            configuration: config,
            delegate: delegate,
            delegateQueue: nil
        )

        // Set it in the Kotlin bridge (before Koin initializes)
        URLSessionBridge.shared.setCustomSession(session: session, delegate: ktorDelegate)

        debugLog("🔧 [OfflineSimulation] Configured Ktor with custom URLSession")
    }

    /// The pictures and the maps do not go through Ktor: without this they would still come from the network.
    private static func blockPicturesAndMaps() {
        URLProtocol.registerClass(OfflineBlockingProtocol.self)
        let config = URLSessionConfiguration.default
        config.protocolClasses = [OfflineBlockingProtocol.self] + (config.protocolClasses ?? [])
        MLNNetworkConfiguration.sharedManager.sessionConfiguration = config
    }

    /// Clears the custom session so Ktor uses its default.
    private static func clearKtorSession() {
        URLSessionBridge.shared.clearCustomSession()
        debugLog("🔧 [OfflineSimulation] Cleared custom URLSession")
    }
}
#endif
