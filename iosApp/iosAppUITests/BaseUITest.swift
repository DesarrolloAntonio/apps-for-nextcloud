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
        let serverField = app.textFields["login_server"]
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
    ///
    /// En el iPad el nombre sale dos veces (la fila de la barra lateral y el título del detalle), y
    /// tocar `app.staticTexts[nombre]` falla por ambiguo: se toca el que está más a la izquierda, que
    /// es la fila de la lista.
    func openBoard(_ boardName: String) {
        let board = app.staticTexts[boardName].firstMatch
        XCTAssert(
            board.waitForExistence(timeout: timeout),
            "Board '\(boardName)' should be visible"
        )
        let rows = app.staticTexts.matching(identifier: boardName).allElementsBoundByIndex
            .filter { $0.exists && $0.isHittable }
        (rows.min { $0.frame.minX < $1.frame.minX } ?? board).tap()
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

    /// Taps "Delete" in the "Delete board?" alert the app shows since 2026-11-14. Without it the
    /// board stays, and so does the test data on the server.
    func confirmBoardDeletion() {
        let confirm = app.alerts.buttons["Delete"]
        XCTAssert(confirm.waitForExistence(timeout: 5), "The 'Delete board?' alert should appear")
        confirm.tap()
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

    // MARK: - Board Scroll Helpers

    /// ¿Está el centro del elemento dentro de la pantalla? En el tablero del iPhone no caben todas
    /// las columnas: una que se sale `exists`, pero tocarla falla con «Activation point invalid».
    func isOnScreen(_ element: XCUIElement) -> Bool {
        guard element.exists else { return false }
        let frame = element.frame
        return app.frame.contains(CGPoint(x: frame.midX, y: frame.midY))
    }

    /// Desliza el tablero hasta que `element` quede en pantalla. Su `frame` dice hacia dónde: si está
    /// a la derecha se desliza a la izquierda, y al revés; si está por debajo, hacia arriba.
    ///
    /// Antes los tests suponían que su columna se veía, y bastaba una columna de más delante (una
    /// `QA_E2E_*` de Android, restos de una pasada fallida) para que fallaran en el iPhone.
    @discardableResult
    func scrollBoardUntilOnScreen(_ element: XCUIElement, maxSwipes: Int = 8) -> Bool {
        for _ in 0..<maxSwipes {
            if isOnScreen(element) { return true }
            guard element.exists else { return false }
            let frame = element.frame
            if frame.midX > app.frame.maxX {
                app.swipeLeft()
            } else if frame.midX < app.frame.minX {
                app.swipeRight()
            } else if frame.midY > app.frame.maxY {
                app.swipeUp()
            } else {
                app.swipeDown()
            }
            waitFor(0.5)
        }
        return isOnScreen(element)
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
        // Cursor al final y se borra carácter a carácter. El triple toque de antes no vale: en iOS 27
        // selecciona sólo la «palabra», y en «UITEST_STK_845229» se llevaba el final y dejaba
        // «UITEST_STK_» delante del nombre nuevo (2026-12-09).
        coordinate(withNormalizedOffset: CGVector(dx: 0.97, dy: 0.5)).tap()
        typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: currentValue.count))
        typeText(text)
    }
}
