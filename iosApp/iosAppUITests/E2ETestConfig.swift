import Foundation

/// Configuration for E2E UI tests.
/// Reads credentials from environment variables or uses defaults.
///
/// To configure, set environment variables in your Xcode scheme:
/// Product > Scheme > Edit Scheme > Test > Arguments > Environment Variables
///   - E2E_SERVER_URL
///   - E2E_USERNAME
///   - E2E_APP_PASSWORD
enum E2ETestConfig {
    static let serverUrl: String = {
        ProcessInfo.processInfo.environment["E2E_SERVER_URL"]
            ?? "https://nube.example.ts.net:8086/" // TODO: Replace with your server
    }()

    static let username: String = {
        ProcessInfo.processInfo.environment["E2E_USERNAME"]
            ?? "cityvillecuenta1" // TODO: Replace with your username
    }()

    static let appPassword: String = {
        ProcessInfo.processInfo.environment["E2E_APP_PASSWORD"]
            ?? "user1Pass1" // TODO: Replace with your app password
    }()

    static var isConfigured: Bool {
        !serverUrl.contains("tu-servidor")
            && !username.contains("tu-usuario")
            && !appPassword.contains("tu-password")
    }
}
