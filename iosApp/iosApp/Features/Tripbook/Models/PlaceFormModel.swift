import SwiftUI
import ComposeApp

/// Observes the Kotlin `PlaceFormViewModel` for the time its form is open.
@MainActor
final class PlaceFormModel: ObservableObject {
    @Published private(set) var state: PlaceFormUiState
    /// What is being written. It goes to the ViewModel at once, so it only differs from the one there when that one has
    /// changed it: the web has answered, an address has been chosen, the place has just been read.
    @Published var draft: PlaceDraft {
        didSet { if draft != oldValue { viewModel.setDraft(draft: draft) } }
    }

    /// The tag that is being typed, in the same way. A comma ends it, and saving takes it too.
    @Published var tagText: String {
        didSet { if tagText != oldValue { viewModel.setTagText(text: tagText) } }
    }

    let viewModel: PlaceFormViewModel
    private var cancellable: Cancellable?

    /// - Parameter placeId: `nil` for a new one.
    init(placeId: String?, initial: PlaceDraft) {
        KoinIOSHelperKt.koinHelper.startPlaceForm()
        viewModel = KoinIOSHelperKt.koinHelper.getPlaceFormViewModel()
        viewModel.open(placeId: placeId, initial: initial)
        let wrapper = KoinIOSHelperKt.koinHelper.observePlaceFormUiState()
        let current = wrapper.currentValue()!
        state = current
        draft = current.draft
        tagText = current.tagText
        cancellable = wrapper.watch { [weak self] state in
            Task { @MainActor in
                guard let self else { return }
                self.state = state
                // With what there is now and not with this state, which is already late: taking back the echo of what
                // was typed would eat letters.
                guard let now = wrapper.currentValue() else { return }
                if now.draft != self.draft { self.draft = now.draft }
                if now.tagText != self.tagText { self.tagText = now.tagText }
            }
        }
    }

    deinit {
        cancellable?.cancel()
    }

    var hasChanges: Bool { state.savedId == nil && state.hasChanges }

    /// The category that is chosen, or the general one if it has been deleted since.
    var look: CategoryLook {
        looks.first { $0.key == draft.category } ?? CategoryLook(builtIn: .general, custom: nil)
    }

    var looks: [CategoryLook] { CategoryLook.all(with: state.categories) }
}
