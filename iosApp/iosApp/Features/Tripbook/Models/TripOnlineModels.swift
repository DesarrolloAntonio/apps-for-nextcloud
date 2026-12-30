import SwiftUI
import ComposeApp

/// Observes the Kotlin `TripImportViewModel` for the time its sheet is open.
@MainActor
final class TripImportModel: ObservableObject {
    @Published private(set) var state: TripImportUiState
    /// The trip the photos have gone into, once it ends.
    @Published private(set) var doneTripId: String?
    let viewModel: TripImportViewModel
    private var cancellable: Cancellable?

    /// - Parameter step: where from, if it has been chosen already.
    init(step: ImportStep?) {
        KoinIOSHelperKt.koinHelper.startTripImport()
        viewModel = KoinIOSHelperKt.koinHelper.getTripImportViewModel()
        viewModel.open()
        if let step { viewModel.choose(step: step) }
        let wrapper = KoinIOSHelperKt.koinHelper.observeTripImportUiState()
        state = wrapper.currentValue()!
        cancellable = wrapper.watch { [weak self] state in
            Task { @MainActor in
                guard let self else { return }
                self.state = state
                if state.result != nil, let result = self.viewModel.takeResult() {
                    self.doneTripId = result.first as String?
                }
            }
        }
    }

    deinit {
        cancellable?.cancel()
    }
}

/// The same for the `TripShareViewModel`.
@MainActor
final class TripShareModel: ObservableObject {
    @Published private(set) var state: TripShareUiState
    let viewModel: TripShareViewModel
    private var cancellable: Cancellable?

    init(tripId: String) {
        viewModel = KoinIOSHelperKt.koinHelper.getTripShareViewModel()
        viewModel.open(tripId: tripId)
        let wrapper = KoinIOSHelperKt.koinHelper.observeTripShareUiState()
        state = wrapper.currentValue()!
        cancellable = wrapper.watch { [weak self] state in
            Task { @MainActor in self?.state = state }
        }
    }

    deinit {
        cancellable?.cancel()
    }
}
