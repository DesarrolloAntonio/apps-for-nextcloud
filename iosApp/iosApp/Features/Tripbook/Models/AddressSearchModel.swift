import SwiftUI
import ComposeApp

/// Observes the Kotlin `AddressSearchViewModel` for the time its screen is open.
@MainActor
final class AddressSearchModel: ObservableObject {
    @Published private(set) var state: AddressSearchUiState
    /// What is being typed. It goes to the ViewModel at once, which only changes it to empty it.
    @Published var query = "" {
        didSet { if query != oldValue { viewModel.setQuery(query: query) } }
    }

    let viewModel: AddressSearchViewModel
    private var cancellable: Cancellable?

    init() {
        KoinIOSHelperKt.koinHelper.startAddressSearch()
        viewModel = KoinIOSHelperKt.koinHelper.getAddressSearchViewModel()
        let wrapper = KoinIOSHelperKt.koinHelper.observeAddressSearchUiState()
        state = wrapper.currentValue()!
        cancellable = wrapper.watch { [weak self] state in
            Task { @MainActor in self?.state = state }
        }
    }

    deinit {
        cancellable?.cancel()
    }

    /// One has been chosen, and there is nothing left to look for.
    func clear() {
        viewModel.clear()
        query = ""
    }
}
