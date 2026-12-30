import SwiftUI
import ComposeApp
import PhotosUI
import Combine

/// Thin wrapper that observes the Kotlin `TripbookViewModel` and exposes it to SwiftUI, as in the other modules.
@MainActor
final class TripbookViewModelWrapper: ObservableObject {
    @Published private(set) var state: TripbookUiState
    /// The text of the two search fields. It goes up at once, so it only differs from the ViewModel's when that one has
    /// changed it ("Clear filters"): see `observeState`.
    @Published var query: String {
        didSet { if query != oldValue { viewModel.setQuery(query: query) } }
    }
    @Published var tripQuery: String {
        didSet { if tripQuery != oldValue { viewModel.setTripQuery(query: tripQuery) } }
    }

    /// What there was when the sheet that is open opened: see `sheetOpened`.
    @Published private var opened: TripbookUiState?
    private let layout: PadLayoutHold

    /// The actions are called on it as they are: only what is awkward from Swift has a function here.
    let viewModel: TripbookViewModel
    private var cancellable: ComposeApp.Cancellable?
    private var comingBack: AnyCancellable?

    init(layout: PadLayoutHold) {
        self.layout = layout
        viewModel = KoinHelper.shared.getTripbookViewModel()
        let wrapper = KoinIOSHelperKt.koinHelper.observeTripbookUiState()
        // The state it already has, and not an empty one: it outlives the screen.
        let current = wrapper.currentValue()!
        state = current
        query = current.filter.query
        tripQuery = current.tripQuery
        cancellable = wrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.state = state
                // Compared with what the ViewModel has now and not with this state, which is already late: taking back
                // the echo of what was typed would eat letters.
                guard let self, let now = wrapper.currentValue() else { return }
                if now.filter.query != self.query { self.query = now.filter.query }
                if now.tripQuery != self.tripQuery { self.tripQuery = now.tripQuery }
            }
        }
        // This object lives as long as the screen; the Kotlin ViewModel, as long as the session.
        viewModel.onScreenOpened()
        // There may be news on the server. From here and not with the `scenePhase` of a view: the ones that are under
        // another are not told until they are seen again.
        comingBack = NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)
            .sink { [viewModel] _ in viewModel.onScreenOpened() }
    }

    deinit {
        cancellable?.cancel()
    }

    // MARK: - What is open over the screens

    /// While something is open over the screens they stay as they are: they do not change with the width of the window,
    /// and what is deleted somewhere else is still there. Otherwise it would close with what was being written.
    func sheetOpened(isPad: Bool) {
        if opened == nil { opened = state }
        layout.begin(isPad: isPad)
    }

    func sheetClosed() {
        opened = nil
        layout.end()
    }

    var hasSheet: Bool { opened != nil }

    func place(_ id: String) -> PlaceItem? { state.place(id: id) ?? opened?.place(id: id) }

    func trip(_ id: String) -> TripDetails? { state.trip(id: id) ?? opened?.trip(id: id) }

    func isPlaceGone(_ id: String) -> Bool { state.isRead && state.place(id: id) == nil }

    func isTripGone(_ id: String) -> Bool { state.isRead && state.trip(id: id) == nil }

    /// A stop that is being written, or its trip.
    func isStopGone(_ draft: StopDraft) -> Bool {
        guard let id = draft.id else { return isTripGone(draft.tripId) }
        return state.isRead && state.trip(id: draft.tripId)?.stops.contains { $0.id == id } != true
    }

    // MARK: - Actions

    func refresh() async {
        viewModel.refresh()
        await awaitLoadingFinished { [weak self] in self?.state.isRefreshing ?? false }
    }

    /// They are read when the ViewModel asks for each one, which goes on if the screen is left.
    func addPhotos(_ items: [PhotosPickerItem], to placeId: String) {
        KoinIOSHelperKt.koinHelper.tripbookAddPhotos(placeId: placeId, count: Int32(items.count)) { index, onRead in
            Task { @MainActor in
                let image = await ImageFile.read(items[index.intValue])
                onRead(image?.data, image?.mime ?? "")
            }
        }
    }
}
