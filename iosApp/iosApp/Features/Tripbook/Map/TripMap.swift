import SwiftUI
import ComposeApp

/// The way of a trip and its stops, each day with its colour.
struct TripMap: View {
    @Environment(\.colorScheme) private var colorScheme
    let trip: TripDetails
    let images: ImageAccess?
    /// The day that is chosen, or `nil` for all: the map goes to it, and shows nothing of the others.
    let day: Int?
    let padding: MapPadding
    var isInteractive = true
    var onTap: (() -> Void)?
    @State private var map = TripbookMapState()

    var body: some View {
        let dayOf = trip.dayOfStop
        let located = trip.stops.filter { $0.position != nil }
        let shown = located.filter { day == nil || dayOf[$0.id] == day }
        TripbookMap(
            state: map,
            lines: lines,
            isInteractive: isInteractive,
            tapLabel: String(localized: "Open the map"),
            onTap: onTap.map { action in { _ in action() } }
        ) {
            StopPins(stops: shown, dayOf: dayOf, images: images, map: map) { group in
                map.fit(group.compactMap(\.position), padding: padding, maxZoom: 17, isAnimated: true)
            }
        }
        .onChange(of: area, initial: true) { _, area in
            map.fit(area, padding: padding, isAnimated: map.camera != nil)
        }
        .onChange(of: padding) { _, padding in map.keepShown(in: padding) }
        .accessibilityIdentifier("tb_trip_map")
    }

    private var chosen: KotlinInt? { day.map { KotlinInt(int: Int32($0)) } }

    private var area: [GeoPoint] { KoinIOSHelperKt.koinHelper.tripArea(trip: trip, day: chosen) }

    private var lines: [MapLine] {
        let s = MistScheme.current(colorScheme)
        return KoinIOSHelperKt.koinHelper.tripLines(trip: trip, day: chosen).map { line in
            MapLine(points: line.points, color: s.inkPair(.ofDay(Int(line.day))).bg, isDashed: line.isEstimate)
        }
    }
}

extension TripDetails {
    /// The number of the day of each stop, by the id of the stop.
    var dayOfStop: [String: Int] {
        Dictionary(
            days.flatMap { day in day.stops.map { ($0.id, Int(day.number)) } },
            uniquingKeysWith: { first, _ in first }
        )
    }
}

/// On their own, so that a map that moves only places them again.
private struct StopPins: View {
    let stops: [TripStop]
    let dayOf: [String: Int]
    let images: ImageAccess?
    let map: TripbookMapState
    let onGroup: ([TripStop]) -> Void

    private struct Group: Identifiable {
        let stops: [TripStop]
        var id: String { stops.map(\.id).joined() }
        var first: TripStop { stops[0] }

        /// `1`, `1–3` or `1, 4`: the stops that are in the same pin.
        var numbers: String {
            let sorted = stops.map { Int($0.number) }.sorted()
            let isRun = sorted.count > 1 && sorted[sorted.count - 1] - sorted[0] == sorted.count - 1
            if isRun { return "\(sorted[0])–\(sorted[sorted.count - 1])" }
            if sorted.count > 2 { return "\(sorted[0])…" }
            return sorted.map(String.init).joined(separator: ", ")
        }
    }

    var body: some View {
        let groups = KoinIOSHelperKt.koinHelper
            .stopGroups(stops: stops, zoom: map.groupZoom, radius: 34)
            .map(Group.init)
        // The first ones on top: they are the ones that give the way its direction.
        ForEach(Array(groups.enumerated().reversed()), id: \.element.id) { _, group in
            let hasPhoto = !group.first.photos.isEmpty
            MapPin(
                state: map,
                point: GeoPoint.middle(of: group.stops.compactMap(\.position)),
                // The one with a photo points at its place; the number alone is on it.
                offset: hasPhoto ? CGSize(width: 0, height: -StopPin.size.height / 2) : .zero
            ) {
                StopPin(
                    stop: group.first,
                    label: group.numbers,
                    accent: .ofDay(dayOf[group.first.id] ?? 1),
                    images: images,
                    onTap: group.stops.count > 1 ? { onGroup(group.stops) } : nil
                )
            }
        }
    }
}

/// The photo of the stop, with its number and a point that says where.
struct StopPin: View {
    static let size = CGSize(width: 58, height: 60)

    @Environment(\.colorScheme) private var colorScheme
    let stop: TripStop
    let label: String
    let accent: MistAccent
    let images: ImageAccess?
    let onTap: (() -> Void)?

    var body: some View {
        if let onTap {
            Button(action: onTap) { pin }.buttonStyle(.plain)
        } else {
            pin
        }
    }

    private var pin: some View {
        let pair = MistScheme.current(colorScheme).inkPair(accent)
        return ZStack(alignment: .top) {
            if let photo = stop.photos.first {
                // The point under the photo, as a square turned around.
                Rectangle()
                    .fill(pair.bg)
                    .frame(width: 13, height: 13)
                    .rotationEffect(.degrees(45))
                    .frame(maxHeight: .infinity, alignment: .bottom)
                    .padding(.bottom, 3)
                TripPhotoImage(photo: photo, images: images)
                    .frame(width: 42, height: 42)
                    .clipShape(Circle())
                    .overlay { Circle().strokeBorder(pair.bg, lineWidth: 3) }
                    .mistMapShadow()
                    .padding(.top, 9)
                number(pair, size: 23)
                    .frame(maxWidth: .infinity, alignment: .leading)
            } else {
                number(pair, size: 32)
                    .frame(maxHeight: .infinity)
            }
        }
        .frame(width: Self.size.width, height: Self.size.height)
        .contentShape(Rectangle())
        .accessibilityElement()
        .accessibilityLabel(String(localized: "Stop \(label), \(stop.title)"))
        .accessibilityAddTraits(onTap == nil ? [] : .isButton)
    }

    private func number(_ pair: MistAccentPair, size: CGFloat) -> some View {
        Text(label)
            .font(.system(size: 12, weight: .bold))
            .foregroundStyle(pair.fg)
            .lineLimit(1)
            .fixedSize()
            .padding(.horizontal, 6)
            .frame(minWidth: size, minHeight: size)
            .background { Capsule().fill(pair.bg) }
            .overlay { Capsule().strokeBorder(pair.fg, lineWidth: 2) }
    }
}
