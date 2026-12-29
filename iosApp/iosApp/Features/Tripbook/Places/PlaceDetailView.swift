import SwiftUI
import ComposeApp
import PhotosUI

/// A place: its photos, what is known of it, where it is and what the user has written.
struct PlaceDetailView: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openURL) private var openURL
    let item: PlaceItem
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?
    /// On an iPad it is beside the list and not under the bar.
    var isPane = false

    @State private var visiblePhotoId: String?
    @State private var chosen: [PhotosPickerItem] = []

    private var place: Place { item.place }

    /// On a wide screen the text does not go from side to side.
    private static let textWidth: CGFloat = 720

    var body: some View {
        let s = MistScheme.current(colorScheme)
        ScrollView {
            VStack(spacing: 16) {
                VStack(spacing: 0) {
                    hero
                    title
                        .padding(.horizontal, 20)
                        .frame(maxWidth: Self.textWidth)
                }
                VStack(spacing: 16) {
                    facts
                    map
                    notes
                    labels
                }
                .frame(maxWidth: Self.textWidth)
            }
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
        .ignoresSafeArea(edges: isPane ? [] : .top)
        // On an iPad the default one cuts the photo with a line.
        .scrollEdgeEffectStyle(.soft, for: .top)
        .background { s.canvas.ignoresSafeArea() }
        .accessibilityIdentifier("tb_place_detail")
        // The picker of the system gives the app only what is chosen: no permission is needed.
        .onChange(of: chosen) { _, items in
            guard !items.isEmpty else { return }
            chosen = []
            model.addPhotos(items, to: item.id)
        }
    }

    // MARK: - Photos

    private var hero: some View {
        let s = MistScheme.current(colorScheme)
        let photos = item.photosToShow
        let position = photos.firstIndex { $0.id == visiblePhotoId } ?? 0
        return ZStack(alignment: .bottom) {
            if photos.isEmpty {
                PlaceImage(photo: nil, images: nil, style: item.category.style, glyphSize: 96)
            } else {
                ScrollView(.horizontal) {
                    LazyHStack(spacing: 0) {
                        ForEach(photos) { photo in
                            Button {
                                sheet = .placePhotos(placeId: item.id, photoId: photo.id)
                            } label: {
                                PlaceImage(
                                    photo: photo, images: model.state.images, style: item.category.style, size: .large,
                                    glyphSize: 96
                                )
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(
                                photo.caption.flatMap { $0.isBlank ? nil : $0 }
                                    ?? String(localized: "Photo of \(place.name)")
                            )
                            .containerRelativeFrame(.horizontal)
                        }
                    }
                    .scrollTargetLayout()
                }
                .scrollTargetBehavior(.paging)
                .scrollPosition(id: $visiblePhotoId)
                .scrollIndicators(.hidden)
            }
            LinearGradient(colors: [s.canvas.opacity(0), s.canvas], startPoint: .top, endPoint: .bottom)
                .frame(height: 90)
                .allowsHitTesting(false)
            HStack {
                Spacer()
                if photos.isEmpty {
                    PhotosPicker(selection: $chosen, maxSelectionCount: 20, matching: .images) {
                        SwiftUI.Label("Add photos", systemImage: "photo.badge.plus")
                            .font(.subheadline.weight(.semibold))
                    }
                    .buttonStyle(.borderedProminent)
                    .buttonBorderShape(.capsule)
                    .accessibilityIdentifier("tb_add_photos")
                } else if photos.count > 1 {
                    MistPhotoBadge(
                        text: String(localized: "\(position + 1) of \(photos.count)"), systemImage: "photo.stack"
                    )
                    .accessibilityElement(children: .combine)
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 30)
        }
        .frame(height: 300)
        .clipped()
    }

    private var title: some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 12) {
            CategoryMark(style: item.category.style, size: 46)
            VStack(alignment: .leading, spacing: 0) {
                Text(place.name)
                    .font(.title2.bold())
                    .foregroundStyle(s.label)
                Text([item.category.name, place.whereText].compactMap { $0 }.joined(separator: " · "))
                    .font(.subheadline)
                    .foregroundStyle(s.secondary)
            }
            Spacer(minLength: 0)
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }

    // MARK: - What is known

    private var facts: some View {
        // The last visit: the older ones are in their trips.
        let visit = model.state.visitsTo(placeId: item.id).max { ($0.date ?? "") < ($1.date ?? "") }
        return MistGroup {
            if let travel = item.travel, travel.text != nil || travel.isPending {
                MistRow(
                    title: String(localized: "From home"),
                    subtitle: travel.text ?? String(localized: "Working it out…"),
                    systemImage: "car.fill",
                    accent: .sky
                )
                .accessibilityElement(children: .combine)
            }
            MistRow(title: String(localized: "Your rating"), systemImage: "star.fill", accent: .gold) {
                RatingInput(rating: place.rating?.intValue ?? 0) {
                    model.viewModel.rate(placeId: item.id, rating: Int32($0))
                }
                .padding(.trailing, -6)
            }
            MistToggleRow(
                // With the trip of the visit under it, this says the rest.
                title: [String(localized: "Visited"), place.isVisited ? visit?.date.map(TripDate.text) : nil]
                    .compactMap { $0 }.joined(separator: " · "),
                subtitle: place.isVisited ? visit?.tripName : nil,
                systemImage: "checkmark.circle.fill",
                accent: .sage,
                isLast: true,
                isOn: Binding(
                    get: { place.isVisited },
                    set: { model.viewModel.setVisited(placeId: item.id, visited: $0) }
                )
            )
            .accessibilityIdentifier("tb_place_visited")
        }
    }

    @ViewBuilder
    private var map: some View {
        if let point = place.point {
            PlaceMiniMap(
                point: point,
                name: place.name,
                style: item.category.style,
                isVisited: place.isVisited,
                tapLabel: String(localized: "Open in maps")
            ) { openURL(MapsApp.url(point, name: place.name)) }
            .frame(height: 148)
            .padding(6)
            .mistCard(radius: MistScheme.photoCardRadius)
            .padding(.horizontal, MistScheme.pad)
            .accessibilityIdentifier("tb_place_map")
        }
    }

    // MARK: - What the user has written

    private var notes: some View {
        NotesCard(
            text: place.description_ ?? "",
            emptyText: String(localized: "Tap the pencil to write something about this place."),
            onEdit: { sheet = .placeNotes(item.id) },
            onToggleTask: {
                model.viewModel.setDescription(placeId: item.id, description: $0, before: place.description_ ?? "")
            }
        )
        .padding(.horizontal, MistScheme.pad)
    }

    @ViewBuilder
    private var labels: some View {
        let mine = model.state.library.collections.filter { item.collectionIds.contains($0.id) }
        if !place.tags.isEmpty || !mine.isEmpty {
            FlowLayout {
                ForEach(mine) { MistChip($0.collection.name, accent: .sky, systemImage: "folder") }
                ForEach(place.tags, id: \.self) { MistChip($0) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 20)
        }
    }
}

/// A Markdown text that is read rendered, with its boxes to tick, and a pencil to change it.
struct NotesCard: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    let emptyText: String
    let onEdit: () -> Void
    let onToggleTask: (String) -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        CardSection {
            HStack {
                Text(TripbookText.notes)
                    .font(.headline)
                    .foregroundStyle(s.label)
                    .accessibilityAddTraits(.isHeader)
                Spacer()
                Button(action: onEdit) {
                    Image(systemName: "pencil")
                        .font(.body.weight(.semibold))
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Edit")
                .accessibilityIdentifier("tb_edit_notes")
                .padding(.vertical, -11)
                .padding(.trailing, -12)
            }
            if text.isBlank {
                Text(emptyText)
                    .font(.subheadline)
                    .foregroundStyle(s.secondary)
            } else {
                TaskListMarkdownText(content: text, onToggle: onToggleTask)
                    .foregroundStyle(s.label)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .textSelection(.enabled)
            }
        }
    }
}

enum MapsApp {
    /// The point in the maps app of the device, with its name.
    static func url(_ point: GeoPoint, name: String) -> URL {
        var url = URLComponents(string: "https://maps.apple.com/")!
        url.queryItems = [
            URLQueryItem(name: "ll", value: "\(point.latitude),\(point.longitude)"),
            URLQueryItem(name: "q", value: name)
        ]
        return url.url!
    }
}

/// The photos of a place on the whole screen.
struct PlacePhotoViewer: View {
    let item: PlaceItem
    let initialId: String
    @ObservedObject var model: TripbookViewModelWrapper
    /// The one it opened with. Choosing another cover changes the order of the place, and here it would put another
    /// photo in front of the user.
    @State private var order: [String]
    @State private var captioned: PlacePhoto?
    @State private var deleted: PlacePhoto?

    init(item: PlaceItem, initialId: String, model: TripbookViewModelWrapper) {
        self.item = item
        self.initialId = initialId
        self.model = model
        _order = State(initialValue: item.photosToShow.map(\.id))
    }

    /// With the one whose caption is being written, even if it is not there any more: without photos the viewer closes.
    private var photos: [PlacePhoto] {
        let now = item.photosToShow
        return order.compactMap { id in now.first { $0.id == id } ?? (captioned?.id == id ? captioned : nil) }
            + now.filter { !order.contains($0.id) }
    }

    var body: some View {
        PhotoViewer(
            photos: photos,
            initialId: initialId,
            // The licence of a photo that is not the user's asks for its author to be seen.
            caption: { photo in
                [photo.caption, photo.attribution].compactMap { $0 }.filter { !$0.isBlank }.joined(separator: "\n")
            },
            page: { photo in
                PlaceImage(
                    photo: photo, images: model.state.images, style: item.category.style, size: .large,
                    contentMode: .fit, hasBackground: false,
                    label: String(localized: "Photo of \(item.place.name)")
                )
            },
            actions: { photo in
                Button { model.viewModel.setCover(placeId: item.id, photoId: photo.id) } label: {
                    SwiftUI.Label("Use as cover", systemImage: "photo")
                }
                if let index = item.photos.firstIndex(where: { $0.id == photo.id }) {
                    if index > 0 {
                        Button { model.viewModel.movePlacePhoto(placeId: item.id, photoId: photo.id, by: -1) } label: {
                            SwiftUI.Label("Move earlier", systemImage: "arrow.left")
                        }
                    }
                    if index < item.photos.count - 1 {
                        Button { model.viewModel.movePlacePhoto(placeId: item.id, photoId: photo.id, by: 1) } label: {
                            SwiftUI.Label("Move later", systemImage: "arrow.right")
                        }
                    }
                }
                Button { captioned = photo } label: { SwiftUI.Label("Edit caption", systemImage: "pencil") }
                Button(role: .destructive) { deleted = photo } label: {
                    SwiftUI.Label("Delete photo", systemImage: "trash")
                }
            }
        )
        .sheet(item: $captioned) { photo in
            MarkdownEditSheet(
                title: String(localized: "Caption"),
                initialText: photo.caption ?? "",
                limit: TripbookLimits.shared.CAPTION,
                isGone: model.isPlaceGone(item.id) || !item.photos.contains { $0.id == photo.id }
            ) { model.viewModel.setCaption(photoId: photo.id, caption: $0, before: $1) }
        }
        .deleteConfirmation(String(localized: "Delete this photo?"), item: $deleted) { _ in
            String(localized: "It will be deleted from your Nextcloud too. This can't be undone.")
        } onDelete: { photo in
            model.viewModel.deletePhoto(photoId: photo.id)
        }
        .tripbookMessages(model)
    }
}

extension Array {
    subscript(safe index: Int) -> Element? { indices.contains(index) ? self[index] : nil }
}
