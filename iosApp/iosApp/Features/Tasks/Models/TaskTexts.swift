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
    /// "Every 2 weeks · Mon, Fri · until Jan 31, 2027"
    var text: String { [shortText, endText].compactMap { $0 }.joined(separator: " · ") }

    /// Without its end.
    var shortText: String {
        let months = months.isEmpty ? nil : months.map { Self.monthName($0.intValue) }.joined(separator: ", ")
        return [oftenText, months, daysText].compactMap { $0 }.joined(separator: " · ")
    }

    private var oftenText: String {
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

    /// `nil` when it is the day of the task, which is not told, and when it would only be a part.
    private var daysText: String? {
        guard isWhole else { return nil }
        if !monthDays.isEmpty {
            let days = monthDays.map { "\($0.intValue)" }.joined(separator: ", ")
            return monthDays.count == 1 ? String(localized: "day \(days)") : String(localized: "days \(days)")
        }
        let days = weekDays.map(\.intValue)
        if days.isEmpty { return nil }
        if let position { return Self.positionText(position.intValue, Self.daysName(days)) }
        return days.map { Self.weekDayName($0) }.joined(separator: ", ")
    }

    private var endText: String? {
        if let until { return String(localized: "until \(Self.dayText(until.int64Value))") }
        return count.map { String(localized: "\($0.intValue) times") }
    }

    static func dayText(_ epochDay: Int64) -> String {
        TaskDate(epochDay: epochDay, minuteOfDay: nil).text(.dateTime.year().month(.abbreviated).day())
    }

    /// From 1, Monday. The ones of the system begin on Sunday.
    static func weekDayName(_ day: Int, isWhole: Bool = false) -> String {
        let symbols = isWhole ? Calendar.current.standaloneWeekdaySymbols : Calendar.current.shortStandaloneWeekdaySymbols
        return symbols[day % 7]
    }

    static func monthName(_ month: Int) -> String { Calendar.current.shortStandaloneMonthSymbols[month - 1] }

    static let everyDay = Array(1...7)
    static let workdays = Array(1...5)
    static let weekend = [6, 7]

    static func daysName(_ days: [Int]) -> String {
        switch days {
        case everyDay: return String(localized: "repeat.day", defaultValue: "day")
        case workdays: return String(localized: "repeat.weekday", defaultValue: "weekday")
        case weekend: return String(localized: "repeat.weekend_day", defaultValue: "weekend day")
        default: return days.map { weekDayName($0, isWhole: true) }.joined(separator: ", ")
        }
    }

    static let positions = [1, 2, 3, 4, 5, -2, -1]

    /// "first Monday", "last weekday"
    static func positionText(_ position: Int, _ days: String) -> String {
        switch position {
        case 1: return String(localized: "first \(days)")
        case 2: return String(localized: "second \(days)")
        case 3: return String(localized: "third \(days)")
        case 4: return String(localized: "fourth \(days)")
        case 5: return String(localized: "fifth \(days)")
        case -2: return String(localized: "second to last \(days)")
        default: return String(localized: "last \(days)")
        }
    }
}

extension TaskReminder {
    /// With the dates of the task: for a whole day the time is told and, with both, from which of them it is counted.
    func text(now: TaskDate, dates: TaskDates) -> String {
        if let at { return at.fullText(now: now) }
        let minutes = minutesBefore?.intValue ?? 0
        let date = isFromStart ? dates.start : dates.due
        let text = date != nil && date?.minuteOfDay == nil ? Self.wholeDayText(minutes) : Self.timeText(minutes)
        if date != nil && (dates.start == nil || dates.due == nil) { return text }
        return isFromStart ? String(localized: "\(text) · start") : String(localized: "\(text) · due")
    }

    /// "1 day before, 9:00"
    private static func wholeDayText(_ minutesBefore: Int) -> String {
        let moment = TaskDate(epochDay: 0, minuteOfDay: nil).plusMinutes(minutes: Int32(-minutesBefore))
        let time = moment.timeText ?? ""
        let days = Int(moment.epochDay)
        if days == 0 { return String(localized: "Same day, \(time)") }
        return "\(timeText(-days * day)), \(time)"
    }

    static let hour = 60
    static let day = 24 * hour
    static let week = 7 * day

    private static func timeText(_ minutesBefore: Int) -> String {
        let isAfter = minutesBefore < 0
        let minutes = abs(minutesBefore)
        if minutes == 0 { return String(localized: "On time") }
        if minutes % week == 0 {
            let weeks = minutes / week
            return isAfter ? String(localized: "\(weeks) weeks after") : String(localized: "\(weeks) weeks before")
        }
        if minutes % day == 0 {
            let days = minutes / day
            return isAfter ? String(localized: "\(days) days after") : String(localized: "\(days) days before")
        }
        if minutes % hour == 0 {
            let hours = minutes / hour
            return isAfter ? String(localized: "\(hours) hours after") : String(localized: "\(hours) hours before")
        }
        return isAfter ? String(localized: "\(minutes) minutes after") : String(localized: "\(minutes) minutes before")
    }
}

extension TaskStatus {
    var shownName: String {
        switch self {
        case .inProcess: return String(localized: "status.in_process", defaultValue: "In progress")
        case .completed: return String(localized: "status.completed", defaultValue: "Completed")
        case .cancelled: return String(localized: "status.cancelled", defaultValue: "Cancelled")
        default: return String(localized: "status.needs_action", defaultValue: "To do")
        }
    }
}

extension TaskAccess {
    var shownName: String {
        switch self {
        case .confidential: return String(localized: "Only that there is a task")
        case .private_: return String(localized: "It is not seen")
        default: return String(localized: "Everything is seen")
        }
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
        case .start: return String(localized: "Start date")
        case .priority: return String(localized: "Priority")
        case .created: return String(localized: "sort.created", defaultValue: "Created")
        case .modified: return String(localized: "sort.modified", defaultValue: "Last modified")
        case .completed: return String(localized: "sort.completed", defaultValue: "Completed")
        case .tags: return String(localized: "Tags")
        case .title: return String(localized: "Name")
        case .manual: return String(localized: "sort.manual", defaultValue: "Manual")
        default: return String(localized: "sort.smart", defaultValue: "Smart")
        }
    }
}

extension String {
    /// Whether this is what is left of `old` by the key for a new line, which in a text without lines is the one to
    /// finish. It goes where the cursor is, or in the place of what was selected.
    func isFinished(from old: String) -> Bool { count(where: \.isNewline) == 1 && count <= old.count + 1 }

    /// The pages named in it.
    var links: [URL] {
        let detector = try? NSDataDetector(types: NSTextCheckingResult.CheckingType.link.rawValue)
        let found = detector?.matches(in: self, range: NSRange(startIndex..., in: self)) ?? []
        return found.compactMap(\.url).filter { ["http", "https"].contains($0.scheme?.lowercased()) }
    }

    /// Several lines that are pasted, as one.
    var inOneLine: String { String(map { $0.isNewline ? " " : $0 }) }
}
