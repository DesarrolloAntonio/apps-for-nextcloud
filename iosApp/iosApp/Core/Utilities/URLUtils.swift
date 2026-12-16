import SwiftUI
import UIKit

// MARK: - URL Utilities

/// Centralized URL utility functions to avoid duplication across views.
enum URLUtils {
    /// Formats a URL for display by removing protocol and www prefix
    /// Example: "https://www.example.com/page" -> "example.com/page"
    static func formatForDisplay(_ url: String) -> String {
        url.replacingOccurrences(of: "https://", with: "")
           .replacingOccurrences(of: "http://", with: "")
           .replacingOccurrences(of: "www.", with: "")
    }

    /// Schemes we'll hand off to the system. Anything else (`javascript:`,
    /// `data:`, `file:`, custom schemes from feed authors) is rejected.
    /// UIApplication.open() on iOS 14+ already blocks most of these silently,
    /// but we double-check here so the intent is explicit and audit-friendly.
    private static let allowedSchemes: Set<String> = ["http", "https", "mailto", "tel"]

    /// Opens a URL in the default browser. Rejects URLs with non-allowlisted schemes.
    static func open(_ urlString: String) {
        guard let url = URL(string: urlString) else { return }
        guard let scheme = url.scheme?.lowercased(), allowedSchemes.contains(scheme) else {
            return
        }
        UIApplication.shared.open(url)
    }

    /// Copies text to the system clipboard
    static func copyToClipboard(_ text: String) {
        UIPasteboard.general.string = text
    }

    /// Shares content using the system share sheet
    @MainActor
    private static func share(_ items: [Any]) {
        guard let top = topViewController() else { return }
        let activityVC = UIActivityViewController(
            activityItems: items,
            applicationActivities: nil
        )

        // On the iPad it is a popover, and one without an anchor raises an exception. The callers have no view to
        // give, so it goes in the middle of the screen, with no arrow.
        if let popover = activityVC.popoverPresentationController {
            popover.sourceView = top.view
            popover.sourceRect = CGRect(x: top.view.bounds.midX, y: top.view.bounds.midY, width: 0, height: 0)
            popover.permittedArrowDirections = []
        }

        top.present(activityVC, animated: true)
    }

    /// The controller the user is looking at: the last one presented in the foreground window.
    @MainActor
    private static func topViewController() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
        var top = (scene?.keyWindow ?? scene?.windows.first)?.rootViewController
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }

    /// Presents `controller` over whatever is on screen, sheets and covers included.
    ///
    /// A controller in the middle of its own transition refuses to present another one, so this waits for it to end.
    @MainActor
    static func presentOnTop(_ controller: UIViewController) async {
        for _ in 0..<50 {
            if let top = topViewController(), !top.isBeingPresented, !top.isBeingDismissed {
                top.present(controller, animated: true)
                return
            }
            try? await Task.sleep(for: .milliseconds(100))
        }
    }

    /// Shares a URL with optional title
    @MainActor
    static func shareURL(_ urlString: String, title: String? = nil) {
        var items: [Any] = []

        if let title = title {
            items.append(title)
        }

        if let url = URL(string: urlString) {
            items.append(url)
        } else {
            items.append(urlString)
        }

        share(items)
    }
}

// MARK: - Date Utilities

/// Centralized date formatting utilities
enum DateUtils {
    private static let iso8601Formatter = ISO8601DateFormatter()

    /// Parses an ISO 8601 date string.
    ///
    /// The fraction of a second is dropped first: the server sends none, but what is marked without network carries the
    /// microseconds of the Kotlin clock, and `ISO8601DateFormatter` only accepts the format it is told to expect.
    static func parseISO8601(_ dateString: String) -> Date? {
        iso8601Formatter.date(
            from: dateString.replacingOccurrences(of: "\\.\\d+", with: "", options: .regularExpression)
        )
    }

    /// Date and time of an ISO-8601 server timestamp, **in the device's time zone**.
    ///
    /// Use this to draw comments and activity: the server sends UTC and keeping only the first 10
    /// characters loses the time and gets the day wrong in the early hours. If the string cannot be
    /// interpreted, it is returned as is.
    static func formatDateTime(_ dateString: String) -> String {
        guard let date = parseISO8601(dateString) else { return dateString }
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        formatter.locale = .current
        formatter.timeZone = .current
        return formatter.string(from: date)
    }

    /// Formats a due date the way Android draws it.
    ///
    /// Twin of `feature.deck.utils.DateUtils.formatDueDate` (Kotlin): **today** shows only the time
    /// (`14:30`); any other day shows `dd/MM`. It is duplicated in Swift on purpose: the Kotlin object
    /// has the same name as this `enum`, so calling it from here would force qualifying it by
    /// module. If the format changes on one side, change it on the other.
    static func formatDueDate(_ dateString: String) -> String {
        guard let date = parseISO8601(dateString) else { return "" }

        let calendar = Calendar.current
        let formatter = DateFormatter()
        formatter.dateFormat = calendar.isDateInToday(date) ? "HH:mm" : "dd/MM"
        return formatter.string(from: date)
    }

    /// Checks if a date string represents an overdue date
    static func isOverdue(_ dateString: String) -> Bool {
        // Try to parse as ISO 8601 first
        if let date = parseISO8601(dateString) {
            return date < Date()
        }

        // Try parsing the first 10 characters as YYYY-MM-DD
        let shortDate = String(dateString.prefix(10))
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"

        if let date = formatter.date(from: shortDate) {
            // Compare with end of today
            let calendar = Calendar.current
            let endOfToday = calendar.startOfDay(for: Date()).addingTimeInterval(86400) // Start of tomorrow
            return date < endOfToday
        }

        return false
    }

}
