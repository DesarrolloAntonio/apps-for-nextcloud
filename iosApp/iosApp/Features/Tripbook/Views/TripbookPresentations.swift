import SwiftUI
import ComposeApp

/// What opens over any of the screens of the module. One at a time, and only one place that shows them: not the view of
/// a place or of a trip, which on an iPad is another one when the width changes. Ids and not rows: what they are of can
/// change underneath.
enum TripbookSheet: Identifiable {
    /// `nil` for a new one.
    case placeForm(String?)
    /// A new place that starts with what there is of the stop.
    case placeFromStop(String)
    case placeNotes(String)
    case placeCollections(String)
    case placePhotos(placeId: String, photoId: String)
    case newTrip
    case importTrip(TripDraft, ImportStep)
    case tripForm(String)
    case tripNotes(String)
    case dayNote(tripId: String, date: String)
    case stop(StopDraft)
    /// With the photos it is among, in their order.
    case tripPhotos(tripId: String, photoId: String, among: [String])
    case hiddenPhotos(String)
    case importPhotos(String)
    case share(String)
    case filters
    case settings
    case attention
    case collection(PlaceCollection)

    var id: String {
        switch self {
        case .placeForm(let id): return "place-\(id ?? "")"
        case .placeFromStop(let id): return "place-from-\(id)"
        case .placeNotes(let id): return "place-notes-\(id)"
        case .placeCollections(let id): return "place-collections-\(id)"
        case .placePhotos(let id, _): return "place-photos-\(id)"
        case .newTrip: return "trip"
        case .importTrip: return "import"
        case .tripForm(let id): return "trip-\(id)"
        case .tripNotes(let id): return "trip-notes-\(id)"
        case .dayNote(let id, let date): return "day-\(id)-\(date)"
        case .stop(let draft): return "stop-\(draft.tripId)-\(draft.id ?? "")"
        case .tripPhotos(let id, _, _): return "trip-photos-\(id)"
        case .hiddenPhotos(let id): return "hidden-\(id)"
        case .importPhotos(let id): return "import-\(id)"
        case .share(let id): return "share-\(id)"
        case .filters: return "filters"
        case .settings: return "settings"
        case .attention: return "attention"
        case .collection(let collection): return "collection-\(collection.id)"
        }
    }

    /// The photos take the whole screen.
    fileprivate var isWholeScreen: Bool {
        switch self {
        case .placePhotos, .tripPhotos: return true
        default: return false
        }
    }
}

extension View {
    /// - Parameter onTripMade: with the id of the trip, to open it.
    func tripbookSheets(
        _ sheet: Binding<TripbookSheet?>, model: TripbookViewModelWrapper,
        onTripMade: @escaping (String) -> Void = { _ in }
    ) -> some View {
        modifier(TripbookSheets(sheet: sheet, model: model, onTripMade: onTripMade))
    }

    /// What the ViewModel has to say, on whichever screen of the module is in front, and that the server is doing
    /// something that cannot be left halfway.
    func tripbookMessages(_ model: TripbookViewModelWrapper) -> some View {
        modifier(TripbookMessages(model: model))
    }
}

private struct TripbookSheets: ViewModifier {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Binding var sheet: TripbookSheet?
    @ObservedObject var model: TripbookViewModelWrapper
    let onTripMade: (String) -> Void

    private var viewModel: TripbookViewModel { model.viewModel }

    func body(content: Content) -> some View {
        content
            .sheet(item: part(isWholeScreen: false), onDismiss: closed, content: shown)
            .fullScreenCover(item: part(isWholeScreen: true), onDismiss: closed, content: shown)
            .onChange(of: sheet?.id) { _, id in
                if id != nil { model.sheetOpened(isPad: isPadLayout(horizontalSizeClass)) }
            }
    }

    private func part(isWholeScreen: Bool) -> Binding<TripbookSheet?> {
        Binding(
            get: { sheet.flatMap { $0.isWholeScreen == isWholeScreen ? $0 : nil } },
            set: { new in if new != nil || sheet?.isWholeScreen == isWholeScreen { sheet = new } }
        )
    }

    private func closed() {
        // One can open another: a new trip, the import of its photos.
        if sheet == nil { model.sheetClosed() }
    }

    @ViewBuilder
    private func shown(_ sheet: TripbookSheet) -> some View {
        switch sheet {
        case .placeForm(let id):
            PlaceFormSheet(placeId: id, model: model)
        case .placeFromStop(let id):
            PlaceFormSheet(placeId: nil, initial: model.state.stop(id: id)?.toPlaceDraft(), model: model)
        case .placeNotes(let id):
            MarkdownEditSheet(
                title: TripbookText.notes,
                initialText: model.place(id)?.place.description_ ?? "",
                placeholder: String(localized: "Opening hours, what to see, where to park…"),
                fieldIdentifier: "tb_place_notes",
                saveIdentifier: "tb_note_save",
                limit: TripbookLimits.shared.TEXT,
                isGone: model.isPlaceGone(id)
            ) { viewModel.setDescription(placeId: id, description: $0, before: $1) }
        case .placeCollections(let id):
            let chosen = model.place(id)?.collectionIds ?? []
            // Each one is saved as it is touched.
            CollectionPicker(
                collections: model.state.library.collections, chosen: chosen,
                onToggle: { viewModel.setInCollection(placeId: id, collectionId: $0, isIn: !chosen.contains($0)) },
                onNew: { viewModel.saveCollectionWith(placeId: id, collection: $0) }
            )
        case .placePhotos(let id, let photoId):
            if let item = model.place(id) { PlacePhotoViewer(item: item, initialId: photoId, model: model) }
        case .collection(let collection):
            CollectionSheet(
                collection: collection,
                isGone: !collection.id.isEmpty && model.state.isRead
                    && !model.state.library.collections.contains { $0.id == collection.id }
            ) { viewModel.saveCollection(collection: $0, before: $1) }
        case .filters:
            PlaceFiltersSheet(model: model)
        case .settings:
            TripbookSettingsSheet(model: model)
        case .attention:
            AttentionSheet(model: model)
        default:
            tripSheet(sheet)
        }
    }

    @ViewBuilder
    private func tripSheet(_ sheet: TripbookSheet) -> some View {
        switch sheet {
        case .newTrip:
            TripFormSheet(draft: .empty(), onImport: { self.sheet = .importTrip($0, $1) }) { draft, _ in
                viewModel.saveTrip(draft: draft, before: nil, onSaved: onTripMade)
            }
        case .importTrip(let draft, let step):
            TripImportSheet(tripId: nil, draft: draft, initialStep: step, onDone: onTripMade)
        case .tripForm(let id):
            if let trip = model.trip(id) {
                TripFormSheet(draft: TripDraft(trip.trip), days: trip.dateRange, isGone: model.isTripGone(id)) {
                    viewModel.saveTrip(draft: $0, before: $1, onSaved: { _ in })
                }
            }
        case .tripNotes(let id):
            MarkdownEditSheet(
                title: TripbookText.notes,
                initialText: model.trip(id)?.trip.notes ?? "",
                placeholder: String(localized: "What to pack, bookings, ideas…"),
                fieldIdentifier: "tb_trip_notes",
                saveIdentifier: "tb_note_save",
                limit: TripbookLimits.shared.TEXT,
                isGone: model.isTripGone(id)
            ) { viewModel.setTripNotes(tripId: id, notes: $0, before: $1) }
        case .dayNote(let id, let date):
            let day = model.trip(id)?.days.first { $0.date == date }
            MarkdownEditSheet(
                title: day?.longText ?? TripDate.text(date),
                initialText: day?.note ?? "",
                fieldIdentifier: "tb_note",
                saveIdentifier: "tb_note_save",
                limit: TripbookLimits.shared.TEXT,
                isGone: model.isTripGone(id)
            ) { viewModel.setDayNote(tripId: id, date: date, note: $0, before: $1) }
        case .stop(let draft):
            if let trip = model.trip(draft.tripId) {
                StopFormSheet(
                    draft: draft, trip: trip, places: model.state.library.places,
                    isGone: model.isStopGone(draft)
                ) { viewModel.saveStop(draft: $0, before: $1) }
            }
        case .tripPhotos(let id, let photoId, let among):
            TripPhotoViewer(tripId: id, initialId: photoId, order: among, model: model)
        case .hiddenPhotos(let id):
            HiddenPhotosSheet(tripId: id, model: model)
        case .share(let id):
            TripShareSheet(
                tripId: id, tripName: model.trip(id)?.trip.name ?? "",
                isHomeSet: model.state.library.settings.home != nil
            )
        case .importPhotos(let id):
            TripImportSheet(tripId: id, draft: .empty(), initialStep: nil) { _ in }
        default:
            EmptyView()
        }
    }
}

private struct TripbookMessages: ViewModifier {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TripbookViewModelWrapper

    func body(content: Content) -> some View {
        content
            .appSnackbar(message: model.state.snackbarMessage?.localized) { model.viewModel.snackbarShown() }
            .overlay {
                if model.state.isWorking {
                    ZStack {
                        MistScheme.current(colorScheme).canvas.opacity(0.6).ignoresSafeArea()
                        ProgressBanner(title: String(localized: "Working on it…"))
                            .fixedSize()
                    }
                }
            }
            .animation(.default, value: model.state.isWorking)
    }
}
