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
    static func share(_ items: [Any], from sourceView: UIView? = nil) {
        let activityVC = UIActivityViewController(
            activityItems: items,
            applicationActivities: nil
        )

        // For iPad, we need to set the source view
        if let sourceView = sourceView {
            activityVC.popoverPresentationController?.sourceView = sourceView
        }

        // Get the current window scene
        guard let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
              let window = scene.windows.first,
              let rootVC = window.rootViewController else {
            return
        }

        // Find the topmost presented view controller
        var topVC = rootVC
        while let presented = topVC.presentedViewController {
            topVC = presented
        }

        topVC.present(activityVC, animated: true)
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
    /// ISO 8601 date formatter
    private static let iso8601Formatter: ISO8601DateFormatter = {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return formatter
    }()

    /// Fallback ISO 8601 formatter without fractional seconds
    private static let iso8601FallbackFormatter: ISO8601DateFormatter = {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime]
        return formatter
    }()

    /// Relative date formatter for "2 hours ago" style
    private static let relativeFormatter: RelativeDateTimeFormatter = {
        let formatter = RelativeDateTimeFormatter()
        formatter.unitsStyle = .abbreviated
        return formatter
    }()

    /// Short date formatter for "Jan 15" style
    private static let shortDateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateStyle = .short
        formatter.timeStyle = .none
        return formatter
    }()

    /// Parses an ISO 8601 date string
    static func parseISO8601(_ dateString: String) -> Date? {
        iso8601Formatter.date(from: dateString) ??
        iso8601FallbackFormatter.date(from: dateString)
    }

    /// Formats a date relative to now ("2 hours ago")
    static func formatRelative(_ date: Date) -> String {
        relativeFormatter.localizedString(for: date, relativeTo: Date())
    }

    /// Formats a Unix timestamp as relative time
    static func formatRelative(timestamp: Int64) -> String {
        let date = Date(timeIntervalSince1970: Double(timestamp))
        return formatRelative(date)
    }

    /// Formats a date string (first 10 characters for YYYY-MM-DD)
    ///
    /// ⚠️ Corta la cadena **sin mirar el desfase**, así que en las horas de madrugada da el día
    /// equivocado: el servidor manda UTC y un comentario de las 00:30 en Madrid llega como las
    /// 22:30 del día anterior. Para cualquier cosa que se enseñe al usuario, [formatDateTime].
    static func formatShort(_ dateString: String) -> String {
        if dateString.count >= 10 {
            return String(dateString.prefix(10))
        }
        return dateString
    }

    /// Fecha y hora de una marca ISO-8601 del servidor, **en la zona del dispositivo**.
    ///
    /// Es lo que hay que usar para pintar comentarios y actividad: el servidor manda UTC y quedarse
    /// con los 10 primeros caracteres pierde la hora y erra el día de madrugada (medido el
    /// 2026-09-03). Si la cadena no se puede interpretar, se devuelve tal cual.
    static func formatDateTime(_ dateString: String) -> String {
        guard let date = parseISO8601(dateString) else { return dateString }
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        formatter.locale = .current
        formatter.timeZone = .current
        return formatter.string(from: date)
    }

    /// Formatea una fecha de vencimiento como la pinta Android.
    ///
    /// Gemelo de `feature.deck.utils.DateUtils.formatDueDate` (Kotlin): **hoy** → sólo la hora
    /// (`14:30`); cualquier otro día → `dd/MM`. Está duplicado en Swift a propósito: el objeto
    /// Kotlin se llama igual que este `enum`, así que llamarlo desde aquí obligaría a cualificar
    /// por módulo. Si se cambia el formato en un lado, hay que cambiarlo en el otro.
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

    /// Checks if a date is today
    static func isToday(_ date: Date) -> Bool {
        Calendar.current.isDateInToday(date)
    }

    /// Checks if a date is tomorrow
    static func isTomorrow(_ date: Date) -> Bool {
        Calendar.current.isDateInTomorrow(date)
    }

    /// Checks if a date is within the next 7 days
    static func isWithinNextWeek(_ date: Date) -> Bool {
        let now = Date()
        let weekFromNow = Calendar.current.date(byAdding: .day, value: 7, to: now)!
        return date > now && date <= weekFromNow
    }
}

// MARK: - HTML Utilities

/// Centralized HTML processing utilities
enum HTMLUtils {
    /// Strips HTML tags from a string
    static func stripTags(_ html: String) -> String {
        html.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            .replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "&quot;", with: "\"")
            .replacingOccurrences(of: "&#39;", with: "'")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    /// Extracts the first image URL from HTML content
    static func extractFirstImageURL(from html: String) -> String? {
        let pattern = "<img[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']"
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else {
            return nil
        }

        let nsString = html as NSString
        let range = NSRange(location: 0, length: nsString.length)

        guard let match = regex.firstMatch(in: html, options: [], range: range),
              match.numberOfRanges > 1 else {
            return nil
        }

        let urlRange = match.range(at: 1)
        let imageUrl = nsString.substring(with: urlRange)

        // Skip data URLs and tracking pixels
        if imageUrl.hasPrefix("data:") ||
           imageUrl.contains("1x1") ||
           imageUrl.contains("pixel") ||
           imageUrl.contains("spacer") {
            return nil
        }

        return imageUrl
    }
}
