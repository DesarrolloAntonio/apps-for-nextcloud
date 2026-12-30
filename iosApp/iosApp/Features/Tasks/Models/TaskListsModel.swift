import ComposeApp
import SwiftUI
import UIKit

/// What the screens see of the shared `TaskListsViewModel`: what is done with the lists themselves, on the server.
@MainActor
final class TaskListsModel: ObservableObject {
    @Published private(set) var state: TaskListsUiState

    let viewModel: TaskListsViewModel
    private let wrapper: FlowWrapper<TaskListsUiState>
    private var watching: ComposeApp.Cancellable?
    /// Tells something at the bottom of the screen.
    var onNotice: (String) -> Void = { _ in }

    init() {
        viewModel = KoinHelper.shared.getTaskListsViewModel()
        wrapper = KoinIOSHelperKt.koinHelper.observeTaskListsUiState()
        guard let first = wrapper.currentValue() else { fatalError("The state of the lists is always there") }
        state = first
        watching = wrapper.watch { [weak self] state in
            MainActor.assumeIsolated { self?.take(state) }
        }
    }

    deinit { watching?.cancel() }

    private func take(_ new: TaskListsUiState) {
        guard new !== state else { return }
        state = new
        if let message = new.snackbarMessage {
            viewModel.clearSnackbar()
            onNotice(message.localized)
        }
        if let address = new.addressToCopy {
            viewModel.addressCopied()
            UIPasteboard.general.string = address
            onNotice(String(localized: "Link copied"))
        }
        if let address = new.addressToOpen {
            viewModel.addressOpened()
            if let url = URL(string: address) { UIApplication.shared.open(url) }
        }
    }

    /// Why the last thing could not be done, with nothing open to tell it in.
    func tellError() {
        guard let error = state.error else { return }
        viewModel.clearError()
        onNotice(error.localized)
    }
}
