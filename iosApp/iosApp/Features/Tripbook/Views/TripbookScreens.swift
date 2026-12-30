import SwiftUI
import ComposeApp
import PhotosUI

/// The map of the places, on a screen of its own.
struct PlacesMapScreen: View {
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var sheet: TripbookSheet?
    @State private var openPlaceId: String?

    var body: some View {
        PlacesMapView(model: model, sheet: $sheet) { openPlaceId = $0 }
            .navigationDestination(item: $openPlaceId) { PlaceScreen(placeId: $0, model: model) }
            .tripbookSheets($sheet, model: model)
            .tripbookMessages(model)
    }
}

/// A trip on a screen of its own.
struct TripScreen: View {
    @Environment(\.dismiss) private var dismiss
    let tripId: String
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var sheet: TripbookSheet?
    @State private var openPlaceId: String?

    var body: some View {
        Group {
            if let trip = model.trip(tripId) {
                TripDetailView(
                    trip: trip, model: model, sheet: $sheet, onOpenPlace: { openPlaceId = $0 }, onClose: { dismiss() }
                )
            } else {
                GoneView(title: String(localized: "This trip is no longer here"), isRead: model.state.isRead)
            }
        }
        .navigationDestination(item: $openPlaceId) { PlaceScreen(placeId: $0, model: model) }
        .tripbookSheets($sheet, model: model)
        .tripbookMessages(model)
    }
}

/// A place on a screen of its own.
struct PlaceScreen: View {
    let placeId: String
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var sheet: TripbookSheet?
    @State private var isMapOpen = false

    var body: some View {
        PushedPlace(placeId: placeId, model: model, sheet: $sheet) { isMapOpen = true }
            .navigationDestination(isPresented: $isMapOpen) { PlacesMapScreen(model: model) }
            .tripbookSheets($sheet, model: model)
            .tripbookMessages(model)
    }
}

/// A place on top of what was there. What opens over it is of whoever puts it there.
struct PushedPlace: View {
    @Environment(\.dismiss) private var dismiss
    let placeId: String
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?
    /// The map, which goes to the place.
    let onShowOnMap: () -> Void

    var body: some View {
        Group {
            if let item = model.place(placeId) {
                PlaceDetailView(item: item, model: model, sheet: $sheet)
                    .placeToolbar(item: item, model: model, sheet: $sheet, onShowOnMap: onShowOnMap) { dismiss() }
            } else {
                GoneView(title: String(localized: "This place is no longer here"), isRead: model.state.isRead)
            }
        }
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// In the place of something that is not in the database. It says so after a moment: one that has just been made takes
/// a little to arrive.
struct GoneView: View {
    let title: String
    let isRead: Bool
    @State private var isGone = false

    var body: some View {
        Group {
            if isGone {
                AppEmptyStateView(
                    icon: "questionmark.folder",
                    title: title,
                    description: String(localized: "It may have been deleted on another device.")
                )
                .accessibilityIdentifier("tb_gone")
            } else {
                ProgressView()
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background { MistBackground(spansSplitView: true) }
        .task(id: isRead) {
            try? await Task.sleep(for: .seconds(1.5))
            if !Task.isCancelled { isGone = isRead }
        }
    }
}

extension View {
    /// The pencil and the menu of a place, wherever it is open.
    func placeToolbar(
        item: PlaceItem, model: TripbookViewModelWrapper, sheet: Binding<TripbookSheet?>,
        onShowOnMap: @escaping () -> Void, onDeleted: @escaping () -> Void
    ) -> some View {
        modifier(PlaceToolbar(item: item, model: model, sheet: sheet, onShowOnMap: onShowOnMap, onDeleted: onDeleted))
    }
}

private struct PlaceToolbar: ViewModifier {
    @Environment(\.openURL) private var openURL
    let item: PlaceItem
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?
    let onShowOnMap: () -> Void
    let onDeleted: () -> Void
    @State private var isPicking = false
    @State private var chosen: [PhotosPickerItem] = []
    @State private var isDeleting = false

    func body(content: Content) -> some View {
        content
            .toolbar {
                ToolbarItemGroup(placement: .primaryAction) {
                    Button { sheet = .placeForm(item.id) } label: { Image(systemName: "pencil") }
                        .accessibilityLabel("Edit place")
                        .accessibilityIdentifier("tb_place_edit")
                    Menu { entries } label: { Image(systemName: "ellipsis") }
                        .accessibilityLabel("More options")
                        .accessibilityIdentifier("tb_place_menu")
                }
            }
            .photosPicker(isPresented: $isPicking, selection: $chosen, maxSelectionCount: 20, matching: .images)
            .onChange(of: chosen) { _, items in
                guard !items.isEmpty else { return }
                chosen = []
                model.addPhotos(items, to: item.id)
            }
            .alert(String(localized: "Delete “\(item.place.name)”?"), isPresented: $isDeleting) {
                Button("Cancel", role: .cancel) { }
                Button("Delete", role: .destructive) {
                    model.viewModel.deletePlace(placeId: item.id)
                    onDeleted()
                }
                .accessibilityIdentifier("tb_place_delete_confirm")
            } message: {
                Text("The place and its photos will be deleted from your Nextcloud too. This can't be undone.")
            }
    }

    @ViewBuilder
    private var entries: some View {
        Button { isPicking = true } label: {
            SwiftUI.Label("Add photos", systemImage: "photo.badge.plus")
        }
        Button { sheet = .placeCollections(item.id) } label: { SwiftUI.Label("Collections", systemImage: "folder") }
            .accessibilityIdentifier("tb_place_collections")
        if let point = item.place.point {
            Button {
                model.viewModel.showOnMap(placeId: item.id)
                onShowOnMap()
            } label: {
                SwiftUI.Label("Show on the map", systemImage: "mappin.and.ellipse")
            }
            .accessibilityIdentifier("tb_place_show_on_map")
            Button { openURL(MapsApp.url(point, name: item.place.name)) } label: {
                SwiftUI.Label("Open in maps", systemImage: "map")
            }
        }
        if let link = item.place.link, !link.isBlank {
            Button { URLUtils.open(link) } label: { SwiftUI.Label("Open link", systemImage: "link") }
        }
        if let source = item.place.sourceUrl, !source.isBlank, source != item.place.link {
            Button { URLUtils.open(source) } label: { SwiftUI.Label("Open the source", systemImage: "link") }
        }
        Button(role: .destructive) { isDeleting = true } label: {
            SwiftUI.Label("Delete place", systemImage: "trash")
        }
        .accessibilityIdentifier("tb_place_delete")
    }
}
