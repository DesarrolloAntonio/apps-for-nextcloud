import XCTest

/// Settings says which server and which user you are connected as.
///
/// Twin of `SettingsAccountE2ETest` (Android), same identifiers.
final class SettingsAccountUITest: BaseUITest {

    /// The server is drawn without the scheme, as on Android, so this compares against the bare host and not
    /// against `E2E_SERVER_URL` as is.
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

    func testSettings_showsTheSignedInUser() {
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
