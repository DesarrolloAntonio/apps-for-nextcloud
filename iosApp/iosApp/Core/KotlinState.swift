import ComposeApp
import Foundation

/// The state of a Kotlin ViewModel, for as long as the screen lives.
///
/// It starts with the state the ViewModel has, so nothing here has to know what fields there are. The wrapper of each
/// screen is a subclass and adds how that state is read from SwiftUI and what can be done.
@MainActor
class KotlinState<State: AnyObject>: ObservableObject {
    @Published private(set) var uiState: State

    /// The screen has just been opened, or a load has just been asked for, so an empty list proves nothing yet: the load
    /// may not have started, or the state may be from the last time somebody looked at it. See `listPhase`.
    @Published private(set) var isAboutToLoad = false

    private let flow: FlowWrapper<State>
    private var watching: [ComposeApp.Cancellable] = []
    private var loadGrace: Task<Void, Never>?

    /// - Parameters:
    ///   - flow: it has to come from a `StateFlow`. Any other flow has no current value to start with.
    ///   - opening: what to start with when the current state of the ViewModel is not the one to draw first.
    init(_ flow: FlowWrapper<State>, opening: State? = nil) {
        guard let first = opening ?? flow.currentValue() else {
            preconditionFailure("This flow has no current value, so it has to be given an opening state")
        }
        self.flow = flow
        uiState = first
        follow(flow) { [weak self] in self?.take($0) }
        expectLoad()
    }

    /// For a moment, an empty list counts as one that is loading. Only for a moment: with nothing to load, nothing else
    /// would end it.
    func expectLoad() {
        isAboutToLoad = true
        loadGrace?.cancel()
        loadGrace = Task { [weak self] in
            try? await Task.sleep(for: .milliseconds(500))
            guard !Task.isCancelled else { return }
            self?.isAboutToLoad = false
        }
    }

    /// What the ViewModel has right now, which can be ahead of `uiState`.
    var now: State { flow.currentValue() ?? uiState }

    /// A state arrives. The current one always does, a moment after the screen opens.
    func take(_ new: State) {
        if new !== uiState { uiState = new }
    }

    /// Follows another flow of the ViewModel for as long as this object lives. `use` must not hold on to `self`.
    func follow<Value: AnyObject>(_ flow: FlowWrapper<Value>, _ use: @escaping @MainActor (Value) -> Void) {
        watching.append(flow.watch { value in
            // `FlowWrapper` calls from the main thread. Hopping to it again would only bring the state later.
            MainActor.assumeIsolated { use(value) }
        })
    }

    /// What there is to draw where the list goes. The rule is the shared `listPhaseOf`.
    func listPhase(hasContent: Bool, isLoading: Bool, hasFailed: Bool) -> ListPhase {
        let phase = ListPhaseKt.listPhaseOf(hasContent: hasContent, isLoading: isLoading, hasFailed: hasFailed)
        return phase == .empty && isAboutToLoad ? .loading : phase
    }

    deinit {
        watching.forEach { $0.cancel() }
        loadGrace?.cancel()
    }
}

/// Where a failure is told, so that it is told once.
///
/// A list that could not be loaded says so in its own place (`AppEmptyStateView.loadFailed`). Anything else that fails
/// is an alert over what there is.
struct FailureNotice {
    /// The text of the alert, if this failure is told in one.
    private(set) var alert: String?
    /// The list has already told it. It stays in the ViewModel, and must not become an alert when something appears on
    /// the list, such as a note written without network.
    private var isToldByTheList = false

    /// - Parameter isLoad: what failed is the load of the list, and not a change.
    mutating func take(_ error: UiText?, isLoad: Bool, phase: ListPhase) {
        guard let error else {
            self = FailureNotice()
            return
        }
        if isLoad && phase != .content { isToldByTheList = true }
        alert = isToldByTheList ? nil : error.localized
    }
}
