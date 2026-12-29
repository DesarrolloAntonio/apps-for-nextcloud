import SwiftUI
import ComposeApp

/// The places that pass the filter, on the map.
struct PlacesMapView: View {
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?
    let onOpen: (String) -> Void

    @State private var map = TripbookMapState()
    @State private var selectedId: String?
    @State private var insets = EdgeInsets()

    private var places: [PlaceItem] { model.state.places.filter { $0.place.hasPosition } }

    /// What the bars, the chips and the card cover, and some air.
    private var padding: MapPadding {
        MapPadding(left: 48, top: insets.top + 72, right: 48, bottom: insets.bottom + 48)
    }

    var body: some View {
        let places = self.places
        TripbookMap(state: map, onTap: { _ in withAnimation { selectedId = nil } }) {
            PlacePins(
                places: places, home: model.state.library.settings.home, map: map, selectedId: $selectedId
            ) { group in
                map.fit(group.compactMap(\.place.point), padding: padding, maxZoom: 16, isAnimated: true)
            }
        }
        .ignoresSafeArea()
        .overlay(alignment: .top) {
            // Choosing one of them leaves the collection, and its screen is the one below.
            if model.state.openCollection == nil {
                HStack(spacing: 8) {
                    StatusKey(status: .planned, model: model)
                    StatusKey(status: .visited, model: model)
                }
                .padding(.top, 8)
            }
        }
        .overlay(alignment: .bottom) {
            VStack(alignment: .trailing, spacing: 10) {
                if let selected = places.first(where: { $0.id == selectedId }) {
                    SelectedPlaceCard(item: selected, images: model.state.images) { onOpen(selected.id) }
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                }
                MapCredit()
            }
            .frame(maxWidth: .infinity, alignment: .trailing)
            .padding(.horizontal, MistScheme.pad)
            .padding(.bottom, 8)
        }
        .onGeometryChange(for: EdgeInsets.self) { $0.safeAreaInsets } action: { insets = $0 }
        .onChange(of: insets.top) { map.keepShown(in: padding) }
        .navigationTitle(model.state.openCollection?.collection.name ?? String(localized: "Map"))
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: $model.query, prompt: "Search places")
        .toolbar {
            ToolbarItemGroup(placement: .primaryAction) {
                FiltersButton(model: model, sheet: $sheet)
                Button { showAll(isAnimated: true) } label: {
                    Image(systemName: "arrow.up.left.and.arrow.down.right")
                }
                .disabled(places.isEmpty)
                .accessibilityLabel("Show all places")
                .accessibilityIdentifier("tb_map_all")
            }
        }
        // The first time there is something to show, and each time the filter leaves other places.
        .onChange(of: Set(places.map(\.id)), initial: true) {
            if model.state.placeOnMap != nil {
                goToPlace()
            } else if map.camera == nil || model.state.filter.isActive {
                showAll(isAnimated: map.camera != nil)
            }
        }
        .onChange(of: model.state.placeOnMap) { goToPlace() }
    }

    /// The one that was asked for from its card or from its screen.
    private func goToPlace() {
        guard let item = places.first(where: { $0.id == model.state.placeOnMap }), let point = item.place.point else { return }
        selectedId = item.id
        map.fit([point], padding: padding, isAnimated: map.camera != nil)
        model.viewModel.placeOnMapShown()
    }

    private func showAll(isAnimated: Bool) {
        map.fit(places.compactMap(\.place.point), padding: padding, isAnimated: isAnimated)
    }
}

/// On their own, so that a map that moves only places them again.
private struct PlacePins: View {
    let places: [PlaceItem]
    let home: HomePoint?
    let map: TripbookMapState
    @Binding var selectedId: String?
    let onGroup: ([PlaceItem]) -> Void

    private struct Group: Identifiable {
        let items: [PlaceItem]
        let center: GeoPoint
        var id: String { items.map(\.id).joined() }
    }

    private var groups: [Group] {
        KoinIOSHelperKt.koinHelper.placeGroups(places: places, zoom: map.groupZoom, radius: 40).map { items in
            Group(items: items, center: GeoPoint.middle(of: items.compactMap(\.place.point)))
        }
    }

    var body: some View {
        if let home {
            MapPin(state: map, point: GeoPoint(latitude: home.lat, longitude: home.lon)) { HomePin() }
        }
        ForEach(groups) { group in
            if let item = group.items.first, group.items.count == 1 {
                let isSelected = item.id == selectedId
                MapPin(state: map, point: group.center) {
                    PlacePin(
                        name: item.place.name, style: item.category.style, isVisited: item.place.isVisited,
                        isSelected: isSelected
                    ) { withAnimation { selectedId = item.id } }
                }
                .zIndex(isSelected ? 1 : 0)
            } else {
                MapPin(state: map, point: group.center) {
                    ClusterPin(count: group.items.count) { onGroup(group.items) }
                }
            }
        }
    }
}

extension GeoPoint {
    static func middle(of points: [GeoPoint]) -> GeoPoint {
        let count = Double(max(points.count, 1))
        return GeoPoint(
            latitude: points.map(\.latitude).reduce(0, +) / count,
            longitude: points.map(\.longitude).reduce(0, +) / count
        )
    }
}

/// The key to the colours of the pins, which also shows or hides each kind.
private struct StatusKey: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let status: PlaceStatus
    @ObservedObject var model: TripbookViewModelWrapper

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let current = model.state.filter.status
        let isOn = current == nil || current == status
        Button {
            // Hiding the only kind that is shown would leave the map empty: it shows both again.
            model.viewModel.setStatus(status: current == nil ? (status == .planned ? .visited : .planned) : nil)
        } label: {
            HStack(spacing: 7) {
                Circle()
                    .fill(s.pinPair(isVisited: status == .visited, accent: accent).bg)
                    .frame(width: 11, height: 11)
                Text(status == .planned ? "Planned" : "Visited")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(s.label)
            }
            .opacity(isOn ? 1 : 0.4)
            .padding(.leading, 12)
            .padding(.trailing, 14)
            .frame(minHeight: 36)
            .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .glassEffect(.regular.interactive(), in: .capsule)
        .accessibilityAddTraits(isOn ? .isSelected : [])
    }
}

private struct SelectedPlaceCard: View {
    @Environment(\.colorScheme) private var colorScheme
    let item: PlaceItem
    let images: ImageAccess?
    let onTap: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Button(action: onTap) {
            HStack(spacing: 14) {
                PlaceImage(photo: item.cover, images: images, style: item.category.style)
                    .frame(width: 96, height: 84)
                    .clipShape(RoundedRectangle(cornerRadius: MistScheme.photoRadius, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    Text(item.place.name)
                        .font(.headline)
                        .foregroundStyle(s.label)
                        .lineLimit(2)
                    Text(item.place.whereText ?? item.category.name)
                        .font(.footnote)
                        .foregroundStyle(s.secondary)
                        .lineLimit(1)
                    HStack(spacing: 12) {
                        DriveTime(item: item)
                        if let rating = item.place.rating { RatingLabel(rating: rating.intValue) }
                    }
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                MistDisclosure().padding(.trailing, 8)
            }
            .padding(8)
            .frame(maxWidth: 480)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .glassEffect(.regular, in: .rect(cornerRadius: MistScheme.photoCardRadius))
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("tb_map_place")
    }
}
