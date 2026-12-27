import Foundation
import ComposeApp

/// The days of the trips are `YYYY-MM-DD`, without a time zone. As a `Date` they are the noon of the device: whoever
/// writes or chooses them here speaks in its time, and at noon no change of hour moves the day.
enum TripDate {
    private static var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .current
        return calendar
    }

    static func parse(_ text: String?) -> Date? {
        guard let text else { return nil }
        let parts = text.prefix(10).split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        let day = DateComponents(year: parts[0], month: parts[1], day: parts[2], hour: 12)
        return calendar.date(from: day)
    }

    static func string(_ date: Date) -> String {
        let day = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", day.year ?? 0, day.month ?? 1, day.day ?? 1)
    }

    /// `Jul 10, 2026`, or what came if it is not a date.
    static func text(_ text: String) -> String {
        parse(text)?.formatted(.dateTime.day().month(.abbreviated).year()) ?? text
    }

    /// `Jul 10 – 13, 2026`, as each language writes it. `nil` without dates.
    static func rangeText(_ first: String?, _ last: String?) -> String? {
        guard let from = parse(first ?? last) else { return nil }
        let to = max(from, parse(last ?? first) ?? from)
        let formatter = DateIntervalFormatter()
        formatter.dateTemplate = "yMMMd"
        return formatter.string(from: from, to: to)
    }

    fileprivate static func text(_ text: String?, format: String) -> String? {
        guard let date = parse(text) else { return nil }
        let formatter = DateFormatter()
        formatter.dateFormat = format
        return formatter.string(from: date)
    }

    fileprivate static func text(_ text: String?, template: String) -> String? {
        guard let date = parse(text) else { return nil }
        let formatter = DateFormatter()
        formatter.setLocalizedDateFormatFromTemplate(template)
        return formatter.string(from: date)
    }
}

enum TripbookFormat {
    /// `1 h 27 min`.
    static func duration(seconds: Int) -> String {
        let minutes = max(1, Int((Double(seconds) / 60).rounded()))
        let (hours, rest) = (minutes / 60, minutes % 60)
        if hours == 0 { return String(localized: "\(rest) min") }
        if rest == 0 { return String(localized: "\(hours) h") }
        return String(localized: "\(hours) h \(rest) min")
    }

    /// `850 m`, `4.2 km` or `116 km`.
    static func distance(metres: Int) -> String {
        guard metres >= 1000 else { return String(localized: "\(metres) m") }
        let km = Double(metres) / 1000
        let number = km.formatted(.number.precision(.fractionLength(0...(km < 10 ? 1 : 0))))
        return String(localized: "\(number) km")
    }
}

extension PlaceTravel {
    /// How long and how far. `nil` when the server has not worked it out.
    var text: String? {
        guard isKnown, let durationS, let distanceM else { return nil }
        return TripbookFormat.duration(seconds: durationS.intValue) + " · "
            + TripbookFormat.distance(metres: distanceM.intValue)
    }

    var durationText: String? {
        guard isKnown, let durationS else { return nil }
        return TripbookFormat.duration(seconds: durationS.intValue)
    }
}

extension TripDay {
    /// `Fri 10`.
    var shortText: String { TripDate.text(date, format: "EEE d") ?? String(localized: "No date") }

    /// `Fri, Jul 10`.
    var longText: String { TripDate.text(date, template: "EEEMMMd") ?? String(localized: "No date") }
}

extension TripStop {
    /// What the stop is called: its name, the one of its place or its number.
    var title: String {
        if let name = stop.name, !name.isBlank { return name }
        return place?.name ?? String(localized: "Stop \(Int(number))")
    }

    /// `9:30 – 11:45`, or one hour if the photos are of the same minute.
    var hoursText: String? {
        guard let firstHour else { return nil }
        guard let lastHour, lastHour != firstHour else { return firstHour }
        return "\(firstHour) – \(lastHour)"
    }
}

extension TripLeg {
    var text: String {
        let distance = TripbookFormat.distance(metres: Int(distanceM))
        // As the crow flies it is shorter than the way there is: it is said to be about that.
        guard !isEstimate, let durationS else { return String(localized: "≈ \(distance)") }
        return distance + " · " + TripbookFormat.duration(seconds: durationS.intValue)
    }
}

extension TripFigures {
    struct Figure: Identifiable {
        let value: String
        let unit: String
        var id: String { unit }
    }

    /// Only what there is to say of a trip, each figure with its unit. The unit goes on its own, and a catalog only has
    /// plurals for the texts with the number in them.
    var texts: [Figure] {
        var texts: [Figure] = []
        if days > 0 {
            let unit = days == 1 ? String(localized: "day") : String(localized: "days")
            texts.append(Figure(value: "\(days)", unit: unit))
        }
        if let distanceM {
            let distance = TripbookFormat.distance(metres: distanceM.intValue)
            texts.append(isEstimate
                ? Figure(value: String(localized: "≈ \(distance)"), unit: String(localized: "in a line"))
                : Figure(value: distance, unit: String(localized: "by road")))
        }
        if stops > 0 {
            let unit = stops == 1 ? String(localized: "stop") : String(localized: "stops")
            texts.append(Figure(value: "\(stops)", unit: unit))
        }
        if photos > 0 {
            let unit = photos == 1 ? String(localized: "photo") : String(localized: "photos")
            texts.append(Figure(value: "\(photos)", unit: unit))
        }
        return texts
    }
}

extension TripItem {
    /// `4 days · 3 stops · 24 photos`, without what is not there.
    var summary: String {
        var parts: [String] = []
        if dayCount > 0 { parts.append(String(localized: "\(Int(dayCount)) days")) }
        if stopCount > 0 { parts.append(String(localized: "\(Int(stopCount)) stops")) }
        if photoCount > 0 { parts.append(String(localized: "\(Int(photoCount)) photos")) }
        return parts.joined(separator: " · ")
    }
}

extension String {
    var isBlank: Bool { trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
}
