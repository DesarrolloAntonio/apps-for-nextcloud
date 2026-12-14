import XCTest

/// Settings says which **server** and which **user** you are connected as (iOS side).
///
/// ## Why it exists if iOS already showed it
///
/// Because nobody was checking it. The original finding came from Android, where the *Account* section was
/// only the sign-out button, and iOS was assumed to fail the same way. **It did not:** `SettingsFullView.swift`
/// already drew it with `koinHelper.getSessionInfo()`. The check had searched for `Text("…")` with literals,
/// and that screen uses variables, so the sweep gave a false positive.
///
/// The useful conclusion was not "iOS fails too" but: **Android↔iOS parity only helps if someone looks at it**,
/// and Settings had no plan or tests on either platform. This test is the missing half, so that next time the
/// harness says it and not a screenshot.
///
/// Twin of `SettingsAccountE2ETest` (Android), same identifiers.
final class SettingsAccountUITest: BaseUITest {

    /// The server is drawn **without the scheme**, as on Android.
    ///
    /// The whole URL used to be shown with `.truncationMode(.middle)` and on an iPhone it came out as
    /// `https://cloud....example.net:8086`: it ate the host, the only thing that identifies the server, to make
    /// room for an `https://` that says nothing. That is why this compares against the bare host and not against
    /// `E2E_SERVER_URL` as is.
    private var expectedHost: String {
        var host = E2ETestConfig.serverUrl
        if host.hasPrefix("https://") { host = String(host.dropFirst("https://".count)) }
        if host.hasPrefix("http://") { host = String(host.dropFirst("http://".count)) }
        return host
    }

    private func openSettings() {
        let gear = app.buttons["home_settings"]
        XCTAssertTrue(
            gear.waitForExistence(timeout: timeout),
            "The settings button is not visible on Home (home_settings)"
        )
        gear.tap()
    }

    func testSettings_muestraElUsuarioConectado() {
        launchAppAuthenticated()
        openSettings()

        let user = app.staticTexts["set_account_user"]
        XCTAssertTrue(
            user.waitForExistence(timeout: timeout),
            "Settings shows no user"
        )
        XCTAssertEqual(
            user.label, E2ETestConfig.username,
            "Settings shows '\(user.label)' but the session belongs to '\(E2ETestConfig.username)'"
        )
    }

    func testSettings_showsServerWithoutSchemeOrTruncation() {
        launchAppAuthenticated()
        openSettings()

        let server = app.staticTexts["set_account_server"]
        XCTAssertTrue(
            server.waitForExistence(timeout: timeout),
            "Settings shows no server"
        )
        // `label` is the logical text, not the one trimmed on screen: checking that it carries no scheme is
        // reliable here; whether it fits without an ellipsis is a matter for a screenshot (by eye).
        XCTAssertEqual(
            server.label, expectedHost,
            "Settings shows '\(server.label)'; expected the bare host '\(expectedHost)'"
        )
        XCTAssertFalse(
            server.label.hasPrefix("http"),
            "The server is shown with a scheme; on a narrow screen that eats the host"
        )
    }
}
