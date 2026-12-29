import SwiftUI
import ComposeApp

/// Where everything is, always in view on an iPad.
struct TripbookSidebar: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    @ObservedObject var model: TripbookViewModelWrapper
    let selection: TripbookSplitView.Selection
    @Binding var sheet: TripbookSheet?
    let onDismiss: (() -> Void)?
    let onSelect: (TripbookSplitView.Selection) -> Void

    private var state: TripbookUiState { model.state }

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                MistGroupLabel(String(localized: "Places"))
                places.padding(.bottom, 26)
                MistGroupLabel(String(localized: "Trips"))
                trips.padding(.bottom, 26)
                MistGroupLabel(String(localized: "Collections"))
                collections
            }
            .padding(.top, 8)
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
        // No background of its own: the sidebar of the system is glass, and an opaque one would cover it.
        .navigationTitle("Tripbook")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { toolbar }
        .refreshable { await model.refresh() }
        .accessibilityIdentifier("tb_sidebar")
    }

    private func row(
        _ title: String, _ icon: String, count: Int? = nil, picture: AnyView? = nil, isOn: Bool, isFirst: Bool = false,
        action: @escaping () -> Void
    ) -> some View {
        MistGlyphRow(
            title: title, systemImage: icon, picture: picture, glyphColor: accent.mistInk(dark: colorScheme == .dark),
            isSelected: isOn, showsTopSeparator: !isFirst, action: action
        ) {
            if let count {
                Text("\(count)")
                    .font(.system(size: 15))
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
            }
        }
        .accessibilityAddTraits(isOn ? .isSelected : [])
    }

    private func showPlaces(_ status: PlaceStatus?) {
        model.viewModel.setStatus(status: status)
        onSelect(.places)
    }

    private var places: some View {
        let filter = state.filter
        let isPlaces = selection == .places
        return MistGroup {
            row(
                String(localized: "All places"), "mappin.and.ellipse", count: state.library.places.count,
                isOn: isPlaces && filter.status == nil && filter.collectionId == nil, isFirst: true
            ) { showPlaces(nil) }
            row(
                String(localized: "Planned"), "bookmark.fill", count: Int(state.library.plannedCount),
                isOn: isPlaces && filter.status == .planned
            ) { showPlaces(.planned) }
            row(
                String(localized: "Visited"), "checkmark.circle.fill", count: Int(state.library.visitedCount),
                isOn: isPlaces && filter.status == .visited
            ) { showPlaces(.visited) }
            row(String(localized: "Map"), "map", isOn: selection == .map) {
                if state.openCollection != nil { model.viewModel.setCollection(collectionId: nil) }
                onSelect(.map)
            }
        }
    }

    private var trips: some View {
        MistGroup {
            row(
                String(localized: "All trips"), "suitcase.rolling.fill", count: state.allTrips.count,
                isOn: selection == .trips, isFirst: true
            ) { onSelect(.trips) }
            ForEach(state.allTrips, id: \.trip.id) { trip in
                row(
                    trip.trip.name, "point.topleft.down.to.point.bottomright.curvepath",
                    picture: trip.cover.map { AnyView(TripPhotoImage(photo: $0, images: state.images)) },
                    isOn: selection == .trip(trip.trip.id)
                ) { onSelect(.trip(trip.trip.id)) }
            }
        }
    }

    private var collections: some View {
        MistGroup {
            row(
                String(localized: "All collections"), "folder.fill", count: state.library.collections.count,
                isOn: selection == .collections, isFirst: true
            ) { onSelect(.collections) }
            ForEach(state.library.collections) { item in
                row(
                    item.collection.name, "folder", count: Int(item.placeCount),
                    isOn: selection == .places && state.filter.collectionId == item.id
                ) {
                    model.viewModel.setCollection(collectionId: item.id)
                    onSelect(.places)
                }
            }
        }
    }

    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        if let onDismiss {
            ToolbarItem(placement: .topBarLeading) { TripbookBackButton(action: onDismiss) }
        }
        ToolbarItemGroup(placement: .topBarTrailing) {
            PendingSyncButton(model: model)
            SettingsButton(sheet: $sheet)
            Menu {
                Button { sheet = .placeForm(nil) } label: {
                    SwiftUI.Label("New place", systemImage: "mappin.and.ellipse")
                }
                    .accessibilityIdentifier("tb_new_place")
                Button { sheet = .newTrip } label: { SwiftUI.Label("New trip", systemImage: "suitcase.rolling") }
                    .accessibilityIdentifier("tb_new_trip")
                Button { sheet = .collection(CollectionSheet.new) } label: {
                    SwiftUI.Label("New collection", systemImage: "folder.badge.plus")
                }
                .accessibilityIdentifier("tb_new_collection")
            } label: {
                Image(systemName: "plus")
            }
            .accessibilityLabel("Add")
            .accessibilityIdentifier("tb_add")
        }
    }
}
