import SwiftUI
import ComposeApp

/// The photos of a stop, or the loose ones of a day, on the whole screen.
struct TripPhotoViewer: View {
    @Environment(\.openURL) private var openURL
    let tripId: String
    let initialId: String
    /// The ones it was among when it was opened, in the order they had: moving one to another stop does not change it.
    let order: [String]
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var moved: TripPhoto?

    var body: some View {
        let trip = model.trip(tripId)
        let now = (trip?.days ?? []).flatMap { day in day.stops.flatMap(\.photos) + day.loosePhotos }
        PhotoViewer(
            photos: order.compactMap { id in now.first { $0.id == id } },
            initialId: initialId,
            caption: { caption(of: $0, in: trip) },
            page: { photo in
                TripPhotoImage(
                    photo: photo, images: model.state.images, size: .large, contentMode: .fit,
                    label: String(localized: "Photo of \(trip?.trip.name ?? "")")
                )
            },
            actions: { entries(for: $0, in: trip) }
        )
        .sheet(item: $moved) { photo in
            if let trip {
                MovePhotoSheet(photo: photo, trip: trip) { model.viewModel.movePhoto(photoId: photo.id, stopId: $0) }
            }
        }
        .tripbookMessages(model)
    }

    /// Where and when it was taken. The hour is the one of the camera.
    private func caption(of photo: TripPhoto, in trip: TripDetails?) -> String? {
        let stop = trip?.stops.first { $0.id == photo.stopId }?.title
        let taken = photo.takenAt.map { TripDate.text($0) + ", " + $0.dropFirst(11).prefix(5) }
        return [stop, taken].compactMap { $0 }.joined(separator: "\n")
    }

    @ViewBuilder
    private func entries(for photo: TripPhoto, in trip: TripDetails?) -> some View {
        Button { model.viewModel.setTripCover(tripId: tripId, photoId: photo.id) } label: {
            SwiftUI.Label("Use as trip cover", systemImage: "photo")
        }
        Button { moved = photo } label: { SwiftUI.Label("Move to another stop", systemImage: "arrow.turn.up.right") }
        // From its first photo on it would be the same stop.
        if let stop = trip?.stops.first(where: { $0.id == photo.stopId }), stop.photos.first?.id != photo.id {
            Button { model.viewModel.splitStop(stopId: stop.id, fromPhotoId: photo.id) } label: {
                SwiftUI.Label("Start a new stop here", systemImage: "arrow.triangle.branch")
            }
        }
        if let file = photo.fileId, let images = model.state.images, let url = URL(string: images.url(path: "/index.php/f/\(file)")) {
            Button { openURL(url) } label: { SwiftUI.Label("Open in Files", systemImage: "arrow.up.forward.square") }
        }
        if let point = GeoPoint.of(photo.latitude, photo.longitude) {
            Button { openURL(MapsApp.url(point, name: trip?.trip.name ?? "")) } label: {
                SwiftUI.Label("Open in maps", systemImage: "map")
            }
        }
        Button { model.viewModel.setPhotoHidden(photoId: photo.id, hidden: true) } label: {
            SwiftUI.Label("Hide from the trip", systemImage: "eye.slash")
        }
        .accessibilityIdentifier("tb_photo_hide")
    }
}

private struct MovePhotoSheet: View {
    @Environment(\.dismiss) private var dismiss
    let photo: TripPhoto
    let trip: TripDetails
    /// `nil` for no stop.
    let onChoose: (String?) -> Void

    var body: some View {
        NavigationStack {
            List {
                ForEach(trip.stops.filter { $0.id != photo.stopId }) { stop in
                    option("\(stop.number). \(stop.title)", stop.id)
                }
                if photo.stopId != nil { option(String(localized: "No stop"), nil) }
            }
            .mistList()
            .navigationTitle("Move to another stop")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
        }
        .presentationDetents([.medium, .large])
    }

    private func option(_ text: String, _ stopId: String?) -> some View {
        Button(text) {
            onChoose(stopId)
            dismiss()
        }
        .foregroundStyle(.primary)
    }
}

/// The photos that were taken out of the trip. Touching one puts it back.
struct HiddenPhotosSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    let tripId: String
    @ObservedObject var model: TripbookViewModelWrapper

    var body: some View {
        let photos = model.state.trip(id: tripId)?.hiddenPhotos ?? []
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text("Touch one to put it back in the trip.")
                        .font(.subheadline)
                        .foregroundStyle(MistScheme.current(colorScheme).secondary)
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), spacing: 8)], spacing: 8) {
                        ForEach(photos) { photo in
                            Button { model.viewModel.setPhotoHidden(photoId: photo.id, hidden: false) } label: {
                                TripPhotoImage(photo: photo, images: model.state.images)
                                    .aspectRatio(1, contentMode: .fit)
                                    .clipShape(
                                        RoundedRectangle(cornerRadius: MistScheme.thumbnailRadius, style: .continuous)
                                    )
                                    .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("Hidden photo. Show it again")
                        }
                    }
                }
                .padding(MistScheme.pad)
            }
            .background { MistBackground() }
            .navigationTitle("Hidden photos")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
        }
        .onChange(of: photos.isEmpty) { _, isEmpty in if isEmpty { dismiss() } }
    }
}
