import XCTest

/// Base class for all Deck E2E UI tests on iOS.
/// Provides common helpers for login, navigation, waiting, and screenshots.
class BaseUITest: XCTestCase {

    // MARK: - Constants

    let timeout: TimeInterval = 10
    let longTimeout: TimeInterval = 20
    let shortWait: TimeInterval = 1
    let mediumWait: TimeInterval = 2
    let longWait: TimeInterval = 3

    // MARK: - Properties

    var app: XCUIApplication!

    // MARK: - Setup / Teardown

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
    }

    override func tearDownWithError() throws {
        app = nil
    }

    // MARK: - App Launch

    /// Launches the app fresh (no state).
    func launchApp() {
        app.launch()
    }

    /// Launches the app and performs login via UI if needed.
    /// After this, the app should be on the Home screen.
    ///
    /// - Parameter offline: If `true`, launches in simulated offline mode from the start.
    ///   This avoids an extra relaunch when testing offline functionality.
    func launchAppAuthenticated(offline: Bool = false) {
        // Always reset Deck preferences to ensure consistent test state
        var args = ["--reset-deck-prefs"]
        if offline {
            args.append("--simulate-offline")
        }
        app.launchArguments = args
        app.launch()
        waitFor(shortWait)

        // Check if already logged in (Home screen visible)
        if app.staticTexts["Deck"].waitForExistence(timeout: 5) {
            return // Already logged in
        }

        // Need to login — look for login screen elements
        performLogin()
    }

    // MARK: - Login Helpers

    /// Performs manual login via the UI.
    private func performLogin() {
        XCTAssert(
            E2ETestConfig.isConfigured,
            "E2E credentials not configured. Set values in E2ETestConfig.swift"
        )

        // Wait for login screen
        let connectText = app.staticTexts["Connect to Server"]
        XCTAssert(
            connectText.waitForExistence(timeout: timeout),
            "Login screen should appear"
        )

        // Switch to manual login mode (credentials instead of browser)
        let manualLoginButton = app.buttons["Login with Credentials"]
        if manualLoginButton.waitForExistence(timeout: 3) {
            manualLoginButton.tap()
            waitFor(shortWait)
        }

        // Enter server URL
        let serverField = app.textFields["cloud.example.com"]
        XCTAssert(
            serverField.waitForExistence(timeout: timeout),
            "Server URL field should be visible"
        )
        serverField.tap()
        serverField.clearAndTypeText(E2ETestConfig.serverUrl)

        // Enter username
        let usernameField = app.textFields["Username"]
        XCTAssert(
            usernameField.waitForExistence(timeout: timeout),
            "Username field should be visible"
        )
        usernameField.tap()
        usernameField.clearAndTypeText(E2ETestConfig.username)

        // Enter password
        let passwordField = app.secureTextFields["Password"]
        XCTAssert(
            passwordField.waitForExistence(timeout: timeout),
            "Password field should be visible"
        )
        passwordField.tap()
        passwordField.clearAndTypeText(E2ETestConfig.appPassword)

        // Recordar usuario y servidor. Se busca por identificador, no por el texto visible: el
        // texto cambió en QA-17 («Remember me» prometía guardar la contraseña, que no se guarda).
        let rememberToggle = app.switches["rememberSessionToggle"]
        if rememberToggle.waitForExistence(timeout: 3) {
            if rememberToggle.value as? String == "0" {
                rememberToggle.tap()
            }
        }

        // Tap "Sign In"
        let signInButton = app.buttons["Sign In"]
        XCTAssert(
            signInButton.waitForExistence(timeout: timeout),
            "Sign In button should be visible"
        )
        signInButton.tap()

        // Wait for home screen to appear
        let deckButton = app.staticTexts["Deck"]
        XCTAssert(
            deckButton.waitForExistence(timeout: longTimeout),
            "Home screen should appear after login"
        )
    }

    // MARK: - Navigation Helpers

    /// Navigate to Deck from Home screen.
    func navigateToDeck() {
        let deckButton = app.staticTexts["Deck"]
        XCTAssert(
            deckButton.waitForExistence(timeout: timeout),
            "Deck button should be visible on Home"
        )
        deckButton.tap()
        waitFor(longWait)
    }

    /// Open a board by name from the board list.
    func openBoard(_ boardName: String) {
        let board = app.staticTexts[boardName]
        XCTAssert(
            board.waitForExistence(timeout: timeout),
            "Board '\(boardName)' should be visible"
        )
        board.tap()
        waitFor(longWait)
    }

    /// Navigate to Deck and then open a specific board.
    func navigateToBoard(_ boardName: String) {
        navigateToDeck()
        openBoard(boardName)
    }

    /// Tap the back button (navigation).
    func tapBack() {
        let backButton = app.navigationBars.buttons.element(boundBy: 0)
        if backButton.waitForExistence(timeout: 3) {
            backButton.tap()
            waitFor(shortWait)
        }
    }

    // MARK: - Wait Helpers

    /// Simple wait for a number of seconds.
    func waitFor(_ seconds: TimeInterval) {
        Thread.sleep(forTimeInterval: seconds)
    }

    /// Wait for a specific text to appear on screen.
    @discardableResult
    func waitForText(_ text: String, timeout: TimeInterval? = nil) -> Bool {
        let t = timeout ?? self.timeout
        return app.staticTexts[text].waitForExistence(timeout: t)
    }

    /// Wait for a button with specific label to appear.
    @discardableResult
    func waitForButton(_ label: String, timeout: TimeInterval? = nil) -> Bool {
        let t = timeout ?? self.timeout
        return app.buttons[label].waitForExistence(timeout: t)
    }

    // MARK: - Scroll Helpers

    /// Scroll down on the screen.
    func scrollDown() {
        app.swipeUp()
        waitFor(0.5)
    }

    /// Scroll up on the screen.
    func scrollUp() {
        app.swipeDown()
        waitFor(0.5)
    }

    /// Find text on screen, scrolling down if needed.
    @discardableResult
    func findTextWithScroll(_ text: String, maxScrolls: Int = 5) -> Bool {
        if app.staticTexts[text].exists { return true }
        for _ in 0..<maxScrolls {
            scrollDown()
            if app.staticTexts[text].exists { return true }
        }
        return false
    }

    // MARK: - Screenshot Helpers

    /// Take a screenshot and attach it to the test report.
    func takeScreenshot(_ name: String) {
        let screenshot = XCTAttachment(screenshot: app.screenshot())
        screenshot.name = name
        screenshot.lifetime = .keepAlways
        add(screenshot)
    }

    // MARK: - Network Simulation (Offline / Online)

    /// Relaunches the app in simulated offline mode.
    ///
    /// The app registers `OfflineSimulationProtocol` (a URLProtocol subclass)
    /// when it sees `--simulate-offline` in launch arguments. All network
    /// requests will fail with `NSURLErrorNotConnectedToInternet` instantly.
    ///
    /// The session is persisted in UserDefaults, so the user stays logged in
    /// across relaunch.
    func goOffline() {
        app.terminate()
        app.launchArguments = ["--simulate-offline"]
        app.launch()
        waitFor(shortWait)
    }

    /// Relaunches the app in normal (online) mode.
    ///
    /// Removes the offline flag so the `OfflineSimulationProtocol` stops
    /// intercepting requests (or doesn't register at all).
    func goOnline() {
        app.terminate()
        app.launchArguments = ["--simulate-online"]
        app.launch()
        waitFor(mediumWait) // Extra time for reconnection
    }

    /// Relaunches the app in online mode and navigates back to Deck board list.
    /// Convenience for offline tests that need to go online and verify sync.
    func goOnlineAndNavigateToDeck() {
        goOnline()

        // Wait for home screen (session is persisted)
        XCTAssert(
            app.staticTexts["Deck"].waitForExistence(timeout: longTimeout),
            "Home screen should appear after relaunch"
        )
        navigateToDeck()
    }
}

// MARK: - XCUIElement Extensions

extension XCUIElement {
    /// Clear existing text and type new text.
    func clearAndTypeText(_ text: String) {
        guard let currentValue = value as? String, !currentValue.isEmpty else {
            typeText(text)
            return
        }
        // Select all and delete
        tap(withNumberOfTaps: 3, numberOfTouches: 1)
        typeText(XCUIKeyboardKey.delete.rawValue)
        typeText(text)
    }
}
