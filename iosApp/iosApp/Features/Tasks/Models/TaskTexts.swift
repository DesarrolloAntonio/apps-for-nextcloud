import SwiftUI
import ComposeApp

// MARK: - Dates

extension TaskDate {
    /// The calendar the days are counted with, whatever the one of the user is.
    private static let universal: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .gmt
        return calendar
    }()

    private static var local: Calendar { Calendar(identifier: .gregorian) }

    /// A day has no moment. Here and in `init(_:)` it is taken by its number, never by adding hours to it: the midnight
    /// of here is another day in another zone.
    var components: DateComponents {
        let day = Date(timeIntervalSince1970: TimeInterval(epochDay) * 86_400)
        return Self.universal.dateComponents([.year, .month, .day], from: day)
    }

    /// Its moment on this device, at noon if it is for the whole day.
    var date: Date {
        var components = components
        let minute = minuteOfDay?.intValue ?? 12 * 60
        components.hour = minute / 60
        components.minute = minute % 60
        return Self.local.date(from: components) ?? .now
    }

    /// The whole day of these components.
    convenience init?(_ components: DateComponents) {
        let day = DateComponents(year: components.year, month: components.month, day: components.day)
        guard let date = Self.universal.date(from: day) else { return nil }
        self.init(epochDay: Int64((date.timeIntervalSince1970 / 86_400).rounded(.down)), minuteOfDay: nil)
    }

    /// The minute of its day a moment is in.
    static func minuteOfDay(of date: Date) -> Int32 {
        let time = local.dateComponents([.hour, .minute], from: date)
        return Int32((time.hour ?? 0) * 60 + (time.minute ?? 0))
    }

    func adding(days: Int64) -> TaskDate { TaskDate(epochDay: epochDay + days, minuteOfDay: nil) }

    /// "Today", "Tomorrow", "Tue, Jan 12" or, out of this year, "Jan 12, 2028".
    func dayText(now: TaskDate) -> String {
        switch epochDay - now.epochDay {
        case 0: return String(localized: "Today")
        case 1: return String(localized: "Tomorrow")
        case -1: return String(localized: "Yesterday")
        default:
            let isThisYear = components.year == now.components.year
            return text(isThisYear ? .dateTime.weekday(.abbreviated).month(.abbreviated).day()
                                   : .dateTime.year().month(.abbreviated).day())
        }
    }

    /// `nil` if it is for the whole day.
    var timeText: String? { minuteOfDay == nil ? nil : date.formatted(date: .omitted, time: .shortened) }

    func fullText(now: TaskDate) -> String { [dayText(now: now), timeText].compactMap { $0 }.joined(separator: ", ") }

    func text(_ style: Date.FormatStyle) -> String {
        let text = date.formatted(style)
        return text.prefix(1).uppercased() + text.dropFirst()
    }

    /// The seven days that start with this one.
    var weekText: String {
        let day = Date.FormatStyle.dateTime.month(.wide).day()
        return "\(text(day)) – \(adding(days: 6).text(day))"
    }
}

// MARK: - The rest

extension NextcloudTask {
    var shownTitle: String { title.isBlank ? String(localized: "Untitled") : title }
}

extension TaskRepeat {
    var text: String {
        let interval = Int(interval)
        let isEach = interval == 1
        switch every {
        case .day: return isEach ? String(localized: "Every day") : String(localized: "Every \(interval) days")
        case .week: return isEach ? String(localized: "Every week") : String(localized: "Every \(interval) weeks")
        case .month: return isEach ? String(localized: "Every month") : String(localized: "Every \(interval) months")
        case .year: return isEach ? String(localized: "Every year") : String(localized: "Every \(interval) years")
        default: return String(localized: "It repeats")
        }
    }
}

extension TaskReminder {
    func text(now: TaskDate) -> String {
        if let at { return at.fullText(now: now) }
        let minutes = minutesBefore?.intValue ?? 0
        let day = 24 * 60
        if minutes == 0 { return String(localized: "On time") }
        if minutes < 0 { return String(localized: "\(-minutes) minutes after") }
        if minutes % day == 0 { return String(localized: "\(minutes / day) days before") }
        if minutes % 60 == 0 { return String(localized: "\(minutes / 60) hours before") }
        return String(localized: "\(minutes) minutes before")
    }
}

/// The ones the web can choose. Another one that comes from outside is shown as the closest of them.
enum TaskPriority: Int32, CaseIterable, Identifiable {
    case high = 1
    case medium = 5
    case low = 9
    case none = 0

    var id: Int32 { rawValue }

    init(of priority: Int32) {
        switch priority {
        case 0: self = .none
        case 1...4: self = .high
        case 5: self = .medium
        default: self = .low
        }
    }

    var name: String {
        switch self {
        case .high: return String(localized: "priority.high", defaultValue: "High")
        case .medium: return String(localized: "priority.medium", defaultValue: "Medium")
        case .low: return String(localized: "priority.low", defaultValue: "Low")
        case .none: return String(localized: "None")
        }
    }
}

extension TaskList {
    /// The color the user gave it on the server, which any app may have changed. `nil` if it has none.
    var ownColor: Color? {
        guard let hex = color?.trimmingCharacters(in: ["#"]), hex.count == 6, UInt32(hex, radix: 16) != nil else {
            return nil
        }
        return Color(hex: hex)
    }
}

extension ComposeApp.TasksSortBy {
    var shownName: String {
        switch self {
        case .due: return String(localized: "Due date")
        case .priority: return String(localized: "Priority")
        case .title: return String(localized: "Name")
        default: return String(localized: "sort.smart", defaultValue: "Smart")
        }
    }
}

extension String {
    /// Whether this is what is left of `old` by the key for a new line, which in a text without lines is the one to
    /// finish. It goes where the cursor is, or in the place of what was selected.
    func isFinished(from old: String) -> Bool { count(where: \.isNewline) == 1 && count <= old.count + 1 }

    /// Several lines that are pasted, as one.
    var inOneLine: String { String(map { $0.isNewline ? " " : $0 }) }
}
