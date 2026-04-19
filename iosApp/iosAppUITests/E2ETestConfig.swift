import Foundation

/// Configuration for E2E UI tests.
/// Credentials MUST be provided via environment variables — there are no
/// built-in defaults, and `isConfigured` returns false until all three are set.
///
/// To configure, set environment variables in your Xcode scheme:
/// Product > Scheme > Edit Scheme > Test > Arguments > Environment Variables
///   - E2E_SERVER_URL       (e.g. `https://your-nextcloud.example.com/`)
///   - E2E_USERNAME         (your Nextcloud username)
///   - E2E_APP_PASSWORD     (an app-password from Nextcloud Settings → Security)
///
/// NOTE: Earlier revisions of this file shipped a real server URL, username
/// and app-password as defaults. Those were removed on 2026-04-18 (P0-8).
/// If you cloned before that date, revoke the app-password on the server and
/// scrub it from your local git history.
enum E2ETestConfig {
    static let serverUrl: String =
        ProcessInfo.processInfo.environment["E2E_SERVER_URL"] ?? ""

    static let username: String =
        ProcessInfo.processInfo.environment["E2E_USERNAME"] ?? ""

    static let appPassword: String =
        ProcessInfo.processInfo.environment["E2E_APP_PASSWORD"] ?? ""

    /// `true` only when all three environment variables are present and non-empty.
    /// UI tests should `XCTSkipIf(!E2ETestConfig.isConfigured, "…")` at setup
    /// so local developers without the env vars don't run them accidentally.
    static var isConfigured: Bool {
        !serverUrl.isEmpty && !username.isEmpty && !appPassword.isEmpty
    }
}
