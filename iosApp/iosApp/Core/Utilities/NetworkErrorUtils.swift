import ComposeApp
import Foundation

/// Utility for detecting network-related errors that should be handled silently.
/// These errors are expected when offline and are managed via pending sync,
/// so they shouldn't be shown as user-facing alerts.
enum NetworkErrorUtils {

    /// Checks if an error message indicates a network/offline issue.
    /// These errors are handled silently via pending sync, not shown as alerts.
    static func isNetworkError(_ message: String) -> Bool {
        let networkErrorPatterns = [
            "NSURLErrorDomain",
            "cancelled",
            "Code=-999",                          // NSURLErrorCancelled
            "Code=-1009",                         // NSURLErrorNotConnectedToInternet
            "Code=-1001",                         // NSURLErrorTimedOut
            "Code=-1004",                         // NSURLErrorCannotConnectToHost
            "Code=-1005",                         // NSURLErrorNetworkConnectionLost
            "not connected to the internet",
            "network connection",
            "offline",
            "no internet"
        ]

        let lowercased = message.lowercased()
        return networkErrorPatterns.contains { pattern in
            lowercased.contains(pattern.lowercased())
        }
    }

    /// The same for a text of the shared code: the one that says so, or what came from the system or the server.
    static func isNetworkError(_ text: UiText) -> Bool {
        switch text {
        case let raw as UiText.Raw: return isNetworkError(raw.value)
        case let own as UiText.Of:
            return own.message == .serverNotReached || own.args.contains { isNetworkError($0) }
        default: return false
        }
    }

    /// Checks if an Error object is a network-related error.
    static func isNetworkError(_ error: Error) -> Bool {
        let nsError = error as NSError

        // Check by error domain and code
        if nsError.domain == NSURLErrorDomain {
            let networkCodes = [
                NSURLErrorCancelled,                    // -999
                NSURLErrorNotConnectedToInternet,       // -1009
                NSURLErrorTimedOut,                     // -1001
                NSURLErrorCannotFindHost,               // -1003
                NSURLErrorCannotConnectToHost,          // -1004
                NSURLErrorNetworkConnectionLost,        // -1005
                NSURLErrorDNSLookupFailed,              // -1006
                NSURLErrorResourceUnavailable,          // -1008
                NSURLErrorInternationalRoamingOff,      // -1018
                NSURLErrorCallIsActive,                 // -1019
                NSURLErrorDataNotAllowed                // -1020
            ]
            if networkCodes.contains(nsError.code) {
                return true
            }
        }

        // Fallback to message-based detection
        return isNetworkError(error.localizedDescription)
    }
}
