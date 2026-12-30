import SwiftUI
import ComposeApp

/// The trips that pass the filter, with what goes above them. Like `PlacesContent`, it has no scroll of its own.
struct TripsContent: View {
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?
    let onOpen: (String) -> Void
    @State private var isMapOpen = false
    @State private var isSummaryOpen = false

    private var state: TripbookUiState { model.state }

    var body: some View {
        VStack(spacing: 12) {
            if !state.allTrips.isEmpty {
                HStack(spacing: 10) {
                    view("Map", systemImage: "map", identifier: "tb_trips_view_map") { isMapOpen = true }
                    view("Summary", systemImage: "chart.bar", identifier: "tb_trips_view_summary") { isSummaryOpen = true }
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, MistScheme.pad)
            }
            FilterChipRow {
                chip(.all, String(localized: "All \(count(.all))"))
                chip(.planned, String(localized: "Planned \(count(.planned))"))
                chip(.withPhotos, String(localized: "With photos \(count(.withPhotos))"))
                chip(.shared, String(localized: "Shared \(count(.shared))"))
            }
            if state.allTrips.isEmpty && state.isLoading {
                ProgressView()
                    .controlSize(.large)
                    .padding(.top, 80)
            } else if state.allTrips.isEmpty, let error = state.error {
                LoadErrorView(message: error.localized) { model.viewModel.refresh() }
            } else {
                loaded
            }
        }
        .navigationDestination(isPresented: $isMapOpen) { TripsMapScreen(model: model) }
        .navigationDestination(isPresented: $isSummaryOpen) { TripsSummaryScreen(model: model) }
    }

    private func view(
        _ label: LocalizedStringKey, systemImage: String, identifier: String, action: @escaping () -> Void
    ) -> some View {
        Button(action: action) { SwiftUI.Label(label, systemImage: systemImage) }
            .font(.subheadline.weight(.semibold))
            .buttonStyle(.bordered)
            .buttonBorderShape(.capsule)
            .accessibilityIdentifier(identifier)
    }

    private func count(_ filter: TripFilter) -> Int { Int(state.tripCount(filter: filter)) }

    private func chip(_ filter: TripFilter, _ text: String) -> some View {
        let isOn = state.tripFilter == filter
        return FilterChip(text: text, isSelected: isOn, size: .regular) {
            model.viewModel.setTripFilter(filter: isOn ? .all : filter)
        }
        .accessibilityIdentifier("tb_trips_\(filter.name.lowercased())")
    }

    @ViewBuilder
    private var loaded: some View {
        if !state.attention.isEmpty {
            AttentionBanner(count: state.attention.count) { sheet = .attention }
        }
        if state.trips.isEmpty {
            empty.padding(.top, 40)
        } else {
            LazyVGrid(
                columns: [GridItem(.adaptive(minimum: 320), spacing: MistScheme.tileGap)],
                spacing: MistScheme.tileGap
            ) {
                ForEach(state.trips) { item in
                    TripCard(item: item, images: state.images) { onOpen(item.id) }
                }
            }
            .padding(.horizontal, MistScheme.pad)
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("tb_trips")
        }
    }

    @ViewBuilder
    private var empty: some View {
        if state.allTrips.isEmpty {
            AppEmptyStateView(
                icon: "suitcase.rolling",
                title: String(localized: "No trips yet"),
                description: String(localized: "Plan the next one, day by day."),
                actionTitle: String(localized: "New trip")
            ) { sheet = .newTrip }
        } else {
            AppEmptyStateView(
                icon: "magnifyingglass",
                title: String(localized: "Nothing matches"),
                description: String(localized: "No trip passes the search and the filter you have set.")
            )
        }
    }
}

struct TripCard: View {
    @Environment(\.colorScheme) private var colorScheme
    let item: TripItem
    let images: ImageAccess?
    let onTap: () -> Void
    @ScaledMetric(relativeTo: .subheadline) private var height: CGFloat = 196

    var body: some View {
        let rose = MistScheme.current(colorScheme).accent(.rose)
        let shape = RoundedRectangle(cornerRadius: MistScheme.cardRadius, style: .continuous)
        Button(action: onTap) {
            ZStack(alignment: .topLeading) {
                if let cover = item.cover {
                    TripPhotoImage(photo: cover, images: images, size: .large)
                    MistScheme.photoScrim
                } else {
                    rose.bg
                }
                HStack(spacing: 8) {
                    if item.isPlanned { MistPhotoBadge(text: String(localized: "Planned"), systemImage: "calendar") }
                    if item.isShared { MistPhotoBadge(text: TripbookText.shared, systemImage: "link") }
                }
                .padding(14)
                VStack(spacing: 0) {
                    // The room that the text leaves: with a name of two lines, the pins would be on it.
                    Group {
                        if item.cover == nil { RouteSketch(points: item.points, colors: rose) } else { Color.clear }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    text
                        .foregroundStyle(item.cover == nil ? rose.fg : .white)
                        .padding(.horizontal, 20)
                        .padding(.bottom, 14)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .frame(height: height)
            .clipShape(shape)
            .contentShape(shape)
        }
        .buttonStyle(ScaleButtonStyle())
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("tb_trip_\(item.id)")
    }

    private var text: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(item.trip.name)
                .font(.title3.bold())
                .lineLimit(2)
            if let dates = TripDate.rangeText(item.firstDate, item.lastDate) {
                Text(dates).font(.subheadline)
            }
            Text(item.summary).font(.subheadline)
        }
        .multilineTextAlignment(.leading)
        // Its own height always: the drawing takes what is left.
        .fixedSize(horizontal: false, vertical: true)
    }
}

/// Where the stops are among themselves, for a trip that has no photos to show.
private struct RouteSketch: View {
    let points: [GeoPoint]
    let colors: MistAccentPair

    var body: some View {
        if points.isEmpty {
            Image(systemName: "suitcase.rolling.fill")
                .font(.system(size: 64))
                .foregroundStyle(colors.fg.opacity(0.35))
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .trailing)
                .padding(.trailing, 28)
                .accessibilityHidden(true)
        } else {
            Canvas { context, size in
                // To the right, and under the label of the card.
                let padding = MapPadding(left: 130, top: 30, right: 40, bottom: 18)
                guard let camera = MapGeometryKt.cameraFor(
                    points: points, width: size.width, height: size.height, padding: padding, maxZoom: 9
                ) else { return }
                let places = points.map { point in
                    let offset = camera.offsetOf(point: point)
                    return CGPoint(x: size.width / 2 + offset.x, y: size.height / 2 + offset.y)
                }
                var path = Path()
                path.move(to: places[0])
                for (from, to) in zip(places, places.dropFirst()) {
                    path.addQuadCurve(to: to, control: CGPoint(x: from.x, y: (from.y + to.y) / 2))
                }
                context.stroke(
                    path, with: .color(colors.fg), style: StrokeStyle(lineWidth: 4, lineCap: .round, dash: [0.5, 11])
                )
                for (index, place) in places.enumerated() {
                    let circle = CGRect(x: place.x - 13, y: place.y - 13, width: 26, height: 26)
                    context.fill(Circle().path(in: circle), with: .color(colors.fg))
                    let number = Text("\(index + 1)").font(.system(size: 14, weight: .bold)).foregroundStyle(colors.bg)
                    context.draw(number, at: place)
                }
            }
            .accessibilityHidden(true)
        }
    }
}
