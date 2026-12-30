import SwiftUI
import ComposeApp

/// Tripbook on an iPad: where everything is in the sidebar, and beside it the places, the map, the trips or a trip.
/// With room for it, the place that is opened stays beside the list and the map of a trip beside its days.
struct TripbookSplitView: View {
    enum Selection: Hashable {
        case places, map, collections, trips
        case trip(String)
    }

    @ObservedObject var model: TripbookViewModelWrapper
    var onDismiss: (() -> Void)?

    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var selection: Selection = .places
    @State private var sheet: TripbookSheet?
    /// Beside the list or on top, depending on the room there is.
    @State private var openPlaceId: String?
    @State private var width: CGFloat = 0
    @State private var collectionQuery = ""

    private static let paneWidth: CGFloat = 400
    private static let sidebarWidth: CGFloat = 300

    /// The room there is beside the sidebar.
    private var isWide: Bool { width - (columnVisibility == .detailOnly ? 0 : Self.sidebarWidth) >= 760 }
    private var hasPlacePane: Bool { isWide && selection == .places }
    private var placeInPane: PlaceItem? { hasPlacePane ? openPlaceId.flatMap(model.place) : nil }

    var body: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            TripbookSidebar(model: model, selection: selection, sheet: $sheet, onDismiss: onDismiss) { chosen in
                // What was on top is of what was there before.
                openPlaceId = nil
                selection = chosen
            }
            .navigationSplitViewColumnWidth(min: 280, ideal: Self.sidebarWidth, max: 340)
        } detail: {
            NavigationStack {
                detail
                    .background { MistBackground(spansSplitView: true) }
                    .navigationDestination(item: pushedPlaceId) {
                        PushedPlace(placeId: $0, model: model, sheet: $sheet, onShowOnMap: seeOnMap)
                    }
            }
        }
        .navigationSplitViewStyle(.balanced)
        // From outside: what is in the pane is not measured again while there is something on top of it, and turning
        // the iPad back would leave the place there.
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        // A single background for all panes: with one per pane there is a cut at the divider.
        .mistSharedCanvas(tint: nil)
        .tripbookSheets($sheet, model: model) { id in
            openPlaceId = nil
            selection = .trip(id)
        }
        .tripbookMessages(model)
    }

    private var pushedPlaceId: Binding<String?> {
        Binding(get: { hasPlacePane ? nil : openPlaceId }, set: { openPlaceId = $0 })
    }

    @ViewBuilder
    private var detail: some View {
        switch selection {
        case .places: places
        case .map: PlacesMapView(model: model, sheet: $sheet) { openPlaceId = $0 }
        case .collections: collections
        case .trips: trips
        case .trip(let id):
            if let trip = model.trip(id) {
                TripDetailView(
                    trip: trip, model: model, sheet: $sheet, isWide: isWide, onOpenPlace: { openPlaceId = $0 },
                    onClose: { selection = .trips }
                )
                .id(id)
            } else {
                GoneView(title: String(localized: "This trip is no longer here"), isRead: model.state.isRead)
                    .id(id)
            }
        }
    }

    // MARK: - Places

    private var places: some View {
        HStack(spacing: 0) {
            ScrollView {
                PlacesContent(model: model, sheet: $sheet, showsChips: false, selectedPlaceId: placeInPane?.id, onSeeOnMap: seeOnMap) {
                    openPlaceId = $0
                }
                .padding(.top, 8)
                .padding(.bottom, 40)
            }
            .refreshable { await model.refresh() }
            if let item = placeInPane {
                PlaceDetailView(item: item, model: model, sheet: $sheet, isPane: true)
                    .placeToolbar(item: item, model: model, sheet: $sheet, onShowOnMap: seeOnMap) { openPlaceId = nil }
                    .id(item.id)
                    .frame(width: Self.paneWidth)
                    .clipShape(RoundedRectangle(cornerRadius: MistScheme.cardRadius, style: .continuous))
                    .padding(.trailing, MistScheme.pad)
                    .transition(.move(edge: .trailing).combined(with: .opacity))
            }
        }
        .animation(.snappy, value: placeInPane?.id)
        .navigationTitle(placesTitle)
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: $model.query, prompt: "Search places")
        .toolbar {
            ToolbarItem(placement: .primaryAction) { FiltersButton(model: model, sheet: $sheet) }
            if placeInPane != nil {
                ToolbarItem(placement: .primaryAction) {
                    Button { openPlaceId = nil } label: { Image(systemName: "xmark") }
                        .accessibilityLabel("Close")
                }
            }
        }
    }

    private var placesTitle: String {
        let filter = model.state.filter
        if let collection = model.state.openCollection { return collection.collection.name }
        switch filter.status {
        case .planned: return String(localized: "Planned")
        case .visited: return String(localized: "Visited")
        default: return String(localized: "All places")
        }
    }

    private func seeOnMap() {
        openPlaceId = nil
        selection = .map
    }

    // MARK: - Collections

    private var collections: some View {
        ScrollView {
            CollectionsContent(model: model, query: collectionQuery, sheet: $sheet) {
                model.viewModel.setCollection(collectionId: $0)
                selection = .places
            }
            .padding(.top, 8)
            .padding(.bottom, 40)
        }
        .refreshable { await model.refresh() }
        .navigationTitle("All collections")
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: $collectionQuery, prompt: "Search collections")
        .toolbar { ToolbarItem(placement: .primaryAction) { CollectionsViewButton(model: model) } }
    }

    // MARK: - Trips

    private var trips: some View {
        ScrollView {
            TripsContent(model: model, sheet: $sheet) { selection = .trip($0) }
                .padding(.top, 8)
                .padding(.bottom, 40)
        }
        .refreshable { await model.refresh() }
        .navigationTitle("All trips")
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: $model.tripQuery, prompt: "Search trips")
    }
}
