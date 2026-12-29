import SwiftUI
import ComposeApp

/// Root view of Tripbook. On an iPhone it is pushed on the stack of Home; on an iPad it is a split view.
struct TripbookRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @ObservedObject private var layout: PadLayoutHold
    private let onDismiss: (() -> Void)?
    @StateObject private var model: TripbookViewModelWrapper

    init(layout: PadLayoutHold, onDismiss: (() -> Void)? = nil) {
        self.layout = layout
        self.onDismiss = onDismiss
        _model = StateObject(wrappedValue: TripbookViewModelWrapper(layout: layout))
    }

    var body: some View {
        if let availability = model.state.availability, model.state.isUnavailable, !model.hasSheet {
            unavailable(availability)
        } else if layout.isPad(horizontalSizeClass) {
            TripbookSplitView(model: model, onDismiss: onDismiss)
        } else {
            TripbookPhoneView(model: model)
        }
    }

    @ViewBuilder
    private func unavailable(_ availability: TripbookAvailability) -> some View {
        let view = UnavailableView(availability: availability, isChecking: model.state.isRefreshing) {
            model.viewModel.refresh()
        }
        if let onDismiss {
            // On an iPad it takes the whole screen, without the stack of Home behind it.
            NavigationStack {
                view.toolbar { ToolbarItem(placement: .topBarLeading) { TripbookBackButton(action: onDismiss) } }
            }
        } else {
            view
        }
    }
}

/// Back to Home, on an iPad.
struct TripbookBackButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: "chevron.left")
                .font(.system(size: 17, weight: .semibold))
        }
        .accessibilityLabel("Back")
    }
}

/// Places, collections and trips under the same title. What is opened goes on top.
struct TripbookPhoneView: View {
    private enum Section: Hashable, CaseIterable {
        case places, collections, trips
    }

    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var section: Section = .places
    @State private var collectionQuery = ""
    @State private var sheet: TripbookSheet?
    @State private var openPlaceId: String?
    @State private var openTripId: String?
    @State private var isMapOpen = false

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                Text(summary)
                    .font(.subheadline)
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, MistScheme.pad)
                MistSegmented(
                    items: Section.allCases,
                    selection: $section,
                    title: title,
                    identifier: { "tb_tab_\($0)" }
                )
                .padding(.horizontal, MistScheme.pad)
                switch section {
                case .places:
                    PlacesContent(model: model, sheet: $sheet, onSeeOnMap: { isMapOpen = true }) { openPlaceId = $0 }
                case .collections:
                    CollectionsContent(model: model, query: collectionQuery, sheet: $sheet) {
                        model.viewModel.setCollection(collectionId: $0)
                    }
                case .trips: TripsContent(model: model, sheet: $sheet) { openTripId = $0 }
                }
            }
            .padding(.bottom, 40)
        }
        .refreshable { await model.refresh() }
        .background { MistBackground() }
        .navigationTitle("Tripbook")
        .navigationBarTitleDisplayMode(.large)
        .searchable(
            text: searched,
            prompt: section == .places ? "Search places" : section == .trips ? "Search trips" : "Search collections"
        )
        .toolbar { toolbar }
        .navigationDestination(item: $openPlaceId) { PlaceScreen(placeId: $0, model: model) }
        .navigationDestination(isPresented: isCollectionOpen) { CollectionScreen(model: model) }
        .navigationDestination(item: $openTripId) { TripScreen(tripId: $0, model: model) }
        .navigationDestination(isPresented: $isMapOpen) { PlacesMapScreen(model: model) }
        .tripbookSheets($sheet, model: model) { id in
            section = .trips
            openTripId = id
        }
        .tripbookMessages(model)
    }

    private func title(_ section: Section) -> String {
        switch section {
        case .places: String(localized: "Places")
        case .collections: String(localized: "Collections")
        case .trips: String(localized: "Trips")
        }
    }

    private var searched: Binding<String> {
        switch section {
        case .places: $model.query
        case .collections: $collectionQuery
        case .trips: $model.tripQuery
        }
    }

    private var isCollectionOpen: Binding<Bool> {
        Binding(
            get: { model.state.openCollection != nil },
            set: { if !$0 { model.viewModel.setCollection(collectionId: nil) } }
        )
    }

    private var summary: String {
        String(localized: "\(model.state.library.places.count) places") + " · "
            + String(localized: "\(model.state.allTrips.count) trips")
    }

    private func add(_ label: LocalizedStringKey, _ identifier: String, _ opened: TripbookSheet) -> some View {
        Button { sheet = opened } label: { Image(systemName: "plus") }
            .accessibilityLabel(label)
            .accessibilityIdentifier(identifier)
    }

    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            PendingSyncButton(model: model)
            Button { isMapOpen = true } label: { Image(systemName: "map") }
                .accessibilityLabel("Map")
                .accessibilityIdentifier("tb_tab_map")
            if section == .places {
                SettingsButton(sheet: $sheet)
                FiltersButton(model: model, sheet: $sheet)
            }
            if section == .collections { CollectionsViewButton(model: model) }
            switch section {
            case .places: add("New place", "tb_new_place", .placeForm(nil))
            case .collections: add("New collection", "tb_new_collection", .collection(CollectionSheet.new))
            case .trips: add("New trip", "tb_new_trip", .newTrip)
            }
        }
    }
}

/// Only while there is something that is not on the server.
struct PendingSyncButton: View {
    @ObservedObject var model: TripbookViewModelWrapper

    var body: some View {
        if model.state.pendingCount > 0 {
            Button { model.viewModel.refresh() } label: {
                Image(systemName: "arrow.triangle.2.circlepath")
                    .symbolEffect(.bounce, value: model.state.pendingCount)
            }
            .accessibilityLabel("Sync pending changes")
        }
    }
}

struct SettingsButton: View {
    @Binding var sheet: TripbookSheet?

    var body: some View {
        Button { sheet = .settings } label: { Image(systemName: "gearshape") }
            .accessibilityLabel("Tripbook settings")
            .accessibilityIdentifier("tb_settings")
    }
}

struct FiltersButton: View {
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?

    var body: some View {
        Button { sheet = .filters } label: { Image(systemName: "line.3.horizontal.decrease") }
            // The ones that are not in view.
            .badge(Int(model.state.filter.hiddenCount))
            .accessibilityLabel("Filters")
            .accessibilityIdentifier("tb_filters")
    }
}
