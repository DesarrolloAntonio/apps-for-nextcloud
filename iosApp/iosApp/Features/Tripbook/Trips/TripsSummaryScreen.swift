import SwiftUI
import ComposeApp

/// What the trips add up to: in all, or in a year.
struct TripsSummaryScreen: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var chosenYear: Int?
    @State private var ranking: TripRanking = .distance
    @State private var openTripId: String?

    private static let yearWidth: CGFloat = 44

    private var trips: [TripDetails] { model.state.allTrips }

    var body: some View {
        let helper = KoinIOSHelperKt.koinHelper
        let calendar = helper.travelCalendar(trips: trips)
        // Its last trip can go while it is chosen.
        let year = chosenYear.flatMap { chosen in calendar.contains { Int($0.year) == chosen } ? chosen : nil }
        let summary = helper.travelSummary(trips: trips, year: year.map { KotlinInt(int: Int32($0)) })
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                if calendar.count > 1 {
                    FilterChipRow {
                        FilterChip(text: String(localized: "All time"), isSelected: year == nil, size: .regular) { chosenYear = nil }
                        ForEach(calendar, id: \.year) { row in
                            let number = Int(row.year)
                            FilterChip(text: String(number), isSelected: year == number, size: .regular) { chosenYear = number }
                                .accessibilityIdentifier("tb_summary_\(number)")
                        }
                    }
                }
                Group {
                    totals(summary)
                    if !calendar.isEmpty { months(calendar, chosen: year, summary: summary) }
                    ranked(summary)
                }
                .padding(.horizontal, MistScheme.pad)
            }
            .padding(.vertical, 12)
        }
        .background { MistBackground(spansSplitView: true) }
        .navigationTitle("Summary")
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(item: $openTripId) { TripScreen(tripId: $0, model: model) }
    }

    private func totals(_ summary: TravelSummary) -> some View {
        let s = MistScheme.current(colorScheme)
        let distance = TripbookFormat.distance(metres: Int(summary.distanceM))
        let parts = [
            String(localized: "\(summary.trips.count) trips"),
            summary.distanceM > 0 ? (summary.isEstimate ? String(localized: "about \(distance)") : distance) : nil,
            summary.stops > 0 ? String(localized: "\(Int(summary.stops)) stops") : nil,
            summary.photos > 0 ? String(localized: "\(Int(summary.photos)) photos") : nil
        ]
        return VStack(alignment: .leading, spacing: 4) {
            Text("\(Int(summary.days)) days of travel")
                .font(.title.bold())
                .foregroundStyle(s.label)
            Text(parts.compactMap { $0 }.joined(separator: " · "))
                .foregroundStyle(s.secondary)
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .mistCard()
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("tb_summary_totals")
    }

    /// The months of each year, darker with more days.
    private func months(_ calendar: [TravelYear], chosen: Int?, summary: TravelSummary) -> some View {
        let s = MistScheme.current(colorScheme)
        let most = max(1, calendar.flatMap(\.daysByMonth).map(\.intValue).max() ?? 1)
        return VStack(alignment: .leading, spacing: 8) {
            Text("When you travelled")
                .font(.title3.bold())
                .accessibilityAddTraits(.isHeader)
            HStack(spacing: 3) {
                Color.clear.frame(width: Self.yearWidth, height: 1)
                ForEach(0..<12, id: \.self) { month in
                    Text(Calendar.current.veryShortStandaloneMonthSymbols[month])
                        .font(.caption2)
                        .foregroundStyle(s.secondary)
                        .frame(maxWidth: .infinity)
                }
            }
            .accessibilityHidden(true)
            ForEach(calendar, id: \.year) { row in
                let number = Int(row.year)
                Button { chosenYear = chosen == number ? nil : number } label: {
                    HStack(spacing: 3) {
                        Text(String(number))
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(s.label)
                            .frame(width: Self.yearWidth, alignment: .leading)
                        ForEach(Array(row.daysByMonth.enumerated()), id: \.offset) { _, days in
                            cell(days.intValue, most: most)
                        }
                    }
                    .frame(minHeight: 44)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .opacity(chosen == nil || chosen == number ? 1 : 0.35)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spoken(row))
                .accessibilityAddTraits(.isButton)
            }
            if !summary.busiestMonths.isEmpty {
                let names = summary.busiestMonths.map { Calendar.current.standaloneMonthSymbols[$0.intValue - 1] }
                let days = String(localized: "\(Int(summary.busiestMonthDays)) days")
                Text("Most travelled: \(names.joined(separator: ", ")) (\(days))")
                    .font(.footnote)
                    .foregroundStyle(s.secondary)
            }
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .mistCard()
    }

    private func cell(_ days: Int, most: Int) -> some View {
        let s = MistScheme.current(colorScheme)
        let strength = days == 0 ? 0 : 0.3 + 0.7 * Double(days) / Double(most)
        return RoundedRectangle(cornerRadius: 6, style: .continuous)
            .fill(days == 0 ? AnyShapeStyle(s.separator) : AnyShapeStyle(s.inkPair(accent).bg.opacity(strength)))
            .frame(maxWidth: .infinity)
            .frame(height: 26)
            .overlay {
                if days > 0 {
                    Text("\(days)")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(strength > 0.6 ? s.inkPair(accent).fg : s.label)
                        .minimumScaleFactor(0.6)
                }
            }
    }

    private func spoken(_ row: TravelYear) -> String {
        let months = row.daysByMonth.enumerated().compactMap { index, days in
            days.intValue == 0 ? nil
                : "\(Calendar.current.standaloneMonthSymbols[index]): " + String(localized: "\(days.intValue) days")
        }
        return "\(row.year). " + months.joined(separator: ", ")
    }

    private func ranked(_ summary: TravelSummary) -> some View {
        let s = MistScheme.current(colorScheme)
        let trips = KoinIOSHelperKt.koinHelper.rankedTrips(trips: summary.trips, ranking: ranking)
        let most = max(1, trips.map(amount).max() ?? 1)
        return VStack(alignment: .leading, spacing: 12) {
            Text("Your trips")
                .font(.title3.bold())
                .accessibilityAddTraits(.isHeader)
            Picker("Your trips", selection: $ranking) {
                Text("Distance").tag(TripRanking.distance)
                Text("Days").tag(TripRanking.days)
                Text("Photos").tag(TripRanking.photos)
            }
            .pickerStyle(.segmented)
            ForEach(trips, id: \.trip.id) { trip in
                Button { openTripId = trip.trip.id } label: {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 12) {
                            Text(trip.trip.name).lineLimit(1)
                            Spacer(minLength: 0)
                            Text(amountText(trip)).fontWeight(.semibold)
                        }
                        .foregroundStyle(s.label)
                        Capsule()
                            .fill(s.separator)
                            .frame(height: 6)
                            .overlay(alignment: .leading) {
                                GeometryReader { room in
                                    Capsule()
                                        .fill(s.inkPair(accent).bg)
                                        .frame(width: room.size.width * CGFloat(amount(trip)) / CGFloat(most))
                                }
                            }
                    }
                    .frame(minHeight: 44)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityElement(children: .combine)
                .accessibilityIdentifier("tb_ranked_\(trip.trip.id)")
            }
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .mistCard()
    }

    private func amount(_ trip: TripDetails) -> Int {
        switch ranking {
        case .distance: trip.figures.distanceM?.intValue ?? 0
        case .days: Int(trip.figures.days)
        default: Int(trip.figures.photos)
        }
    }

    private func amountText(_ trip: TripDetails) -> String {
        switch ranking {
        case .distance: trip.figures.distanceM.map { TripbookFormat.distance(metres: $0.intValue) } ?? ""
        case .days: String(localized: "\(Int(trip.figures.days)) days")
        default: String(localized: "\(Int(trip.figures.photos)) photos")
        }
    }
}
