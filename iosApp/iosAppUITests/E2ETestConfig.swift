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
/// Optional, only for the shared-folder tests:
///   - E2E_B_USERNAME / E2E_B_APP_PASSWORD   (recipient account)
///   - E2E_C_USERNAME / E2E_C_APP_PASSWORD   (unrelated account, a negative control)
///
/// Note: `e2e.properties` is **not** read here, because Xcode does not look at it. The same values
/// have to be set by hand in the scheme's environment variables. It is duplication, but the file
/// is the source of truth, so copy from there.
///
/// ## Why three accounts
///
/// The app keeps **a single session**, so the owner and the recipient of a shared folder cannot
/// live on the same device: the tests pair an iOS simulator with an Android emulator, one account
/// on each. Account C receives nothing and exists as a negative control. Without it, "B sees the
/// shared folder" would pass just the same with a bug that showed it to everybody.
///
/// NOTE: Earlier revisions of this file shipped a real server URL, username
/// and app-password as defaults. Those were removed. If you cloned an old
/// version, revoke the app-password on the server and scrub it from your
/// local git history.
enum E2ETestConfig {

    /// A test account. The password is always an **app password**, never the account's own.
    struct Account {
        let username: String
        let appPassword: String

        var isConfigured: Bool { !username.isEmpty && !appPassword.isEmpty }
    }

    static let serverUrl: String =
        ProcessInfo.processInfo.environment["E2E_SERVER_URL"] ?? ""

    /// Account **A**: the owner. The usual one.
    static let accountA = Account(
        username: ProcessInfo.processInfo.environment["E2E_USERNAME"] ?? "",
        appPassword: ProcessInfo.processInfo.environment["E2E_APP_PASSWORD"] ?? ""
    )

    /// Account **B**: recipient of the shares.
    static let accountB = Account(
        username: ProcessInfo.processInfo.environment["E2E_B_USERNAME"] ?? "",
        appPassword: ProcessInfo.processInfo.environment["E2E_B_APP_PASSWORD"] ?? ""
    )

    /// Account **C**: negative control, nothing is shared with it.
    static let accountC = Account(
        username: ProcessInfo.processInfo.environment["E2E_C_USERNAME"] ?? "",
        appPassword: ProcessInfo.processInfo.environment["E2E_C_APP_PASSWORD"] ?? ""
    )

    // Compatibility alias: the Deck suites use these.
    static var username: String { accountA.username }
    static var appPassword: String { accountA.appPassword }

    /// `true` only when all three environment variables are present and non-empty.
    /// UI tests should `XCTSkipIf(!E2ETestConfig.isConfigured, "…")` at setup
    /// so local developers without the env vars don't run them accidentally.
    static var isConfigured: Bool {
        !serverUrl.isEmpty && accountA.isConfigured
    }

    /// The minimum to test sharing: owner + recipient. The share tests should call
    /// `XCTSkipIf(!hasSharingAccounts, …)` instead of failing when there is only one account.
    static var hasSharingAccounts: Bool {
        isConfigured && accountB.isConfigured
    }

    /// Plus a negative control. Without it the tests that need account C stay **uncovered**, so
    /// note that in the results log instead of treating them as passed.
    static var hasNegativeControlAccount: Bool {
        hasSharingAccounts && accountC.isConfigured
    }
}
