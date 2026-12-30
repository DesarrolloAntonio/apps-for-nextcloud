import SwiftUI
import ComposeApp

/// All the trips that pass the filter on one map, each with its colour. One that is only planned goes in dashes.
struct TripsMapScreen: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var map = TripbookMapState()
    @State private var insets = EdgeInsets()
    /// More than one where they start from the same place, which is usually home.
    @State private var selectedIds: [String] = []
    @State private var openTripId: String?

    private var trips: [TripDetails] {
        let ids = Set(model.state.trips.map(\.id))
        return model.state.allTrips.filter { trip in
            ids.contains(trip.trip.id) && trip.stops.contains { $0.position != nil }
        }
    }

    private var padding: MapPadding {
        MapPadding(left: 48, top: insets.top + 48, right: 48, bottom: insets.bottom + 48)
    }

    var body: some View {
        let trips = self.trips
        TripbookMap(state: map, lines: lines(of: trips), onTap: { _ in withAnimation { selectedIds = [] } }) {
            pins(of: trips)
        }
        .ignoresSafeArea()
        .overlay(alignment: .bottom) {
            VStack(alignment: .trailing, spacing: 10) {
                ForEach(trips.filter { selectedIds.contains($0.trip.id) }.prefix(Self.shownCards), id: \.trip.id) { trip in
                    card(trip).transition(.move(edge: .bottom).combined(with: .opacity))
                }
                MapCredit()
            }
            .frame(maxWidth: .infinity, alignment: .trailing)
            .padding(.horizontal, MistScheme.pad)
            .padding(.bottom, 8)
        }
        .onGeometryChange(for: EdgeInsets.self) { $0.safeAreaInsets } action: { insets = $0 }
        .onChange(of: insets.top) { map.keepShown(in: padding) }
        .navigationTitle("Trips")
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(item: $openTripId) { TripScreen(tripId: $0, model: model) }
        .onChange(of: trips.map(\.trip.id), initial: true) {
            map.fit(
                trips.flatMap { KoinIOSHelperKt.koinHelper.tripArea(trip: $0, day: nil) }, padding: padding,
                isAnimated: map.camera != nil
            )
        }
    }

    private static let shownCards = 4

    private func pins(of trips: [TripDetails]) -> some View {
        let groups = KoinIOSHelperKt.koinHelper.tripGroups(trips: trips, zoom: map.groupZoom, radius: 36)
        return ForEach(groups, id: \.first?.trip.id) { group in
            let first = group[0]
            let isSelected = selectedIds.contains(first.trip.id)
            let number = (trips.firstIndex { $0.trip.id == first.trip.id } ?? 0) + 1
            let pair = MistScheme.current(colorScheme).inkPair(.ofDay(number))
            MapPin(state: map, point: GeoPoint.middle(of: group.compactMap { $0.stops.compactMap(\.position).first })) {
                Button { withAnimation { selectedIds = group.map(\.trip.id) } } label: {
                    Group {
                        if group.count == 1 { Image(systemName: "suitcase.fill") } else { Text("\(group.count)") }
                    }
                    .font(.system(size: 15, weight: .bold))
                    .foregroundStyle(pair.fg)
                    .frame(width: isSelected ? 46 : 38, height: isSelected ? 46 : 38)
                    .background { Circle().fill(pair.bg) }
                    .overlay { Circle().strokeBorder(pair.fg, lineWidth: 2) }
                    .mistMapShadow()
                }
                .buttonStyle(.plain)
                .accessibilityElement(children: .ignore)
                .accessibilityAddTraits(.isButton)
                .accessibilityLabel(group.map(\.trip.name).joined(separator: ", "))
            }
            .zIndex(isSelected ? 1 : 0)
        }
    }

    private func lines(of trips: [TripDetails]) -> [MapLine] {
        let s = MistScheme.current(colorScheme)
        return trips.enumerated().flatMap { index, trip in
            KoinIOSHelperKt.koinHelper.tripLines(trip: trip, day: nil).map {
                MapLine(points: $0.points, color: s.inkPair(.ofDay(index + 1)).bg, isDashed: trip.figures.photos == 0)
            }
        }
    }

    private func card(_ trip: TripDetails) -> some View {
        let s = MistScheme.current(colorScheme)
        return Button { openTripId = trip.trip.id } label: {
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(trip.trip.name)
                        .font(.headline)
                        .foregroundStyle(s.label)
                        .lineLimit(2)
                    Text(TripFiguresText.text(trip.figures))
                        .font(.footnote)
                        .foregroundStyle(s.secondary)
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                MistDisclosure()
            }
            .padding(16)
            .frame(maxWidth: 480)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .glassEffect(.regular, in: .rect(cornerRadius: MistScheme.photoCardRadius))
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("tb_trips_map_card_\(trip.trip.id)")
    }
}

enum TripFiguresText {
    /// `4 days · 3 stops · 24 photos`, without what is not there.
    static func text(_ figures: TripFigures) -> String {
        [
            figures.days > 0 ? String(localized: "\(Int(figures.days)) days") : nil,
            figures.stops > 0 ? String(localized: "\(Int(figures.stops)) stops") : nil,
            figures.photos > 0 ? String(localized: "\(Int(figures.photos)) photos") : nil
        ].compactMap { $0 }.joined(separator: " · ")
    }
}
