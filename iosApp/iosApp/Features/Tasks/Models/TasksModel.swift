import Combine
import ComposeApp
import SwiftUI
import UIKit

/// What the screens of the tasks see of the shared `TasksViewModel`.
///
/// That one lasts as long as the session, and this one as long as the section is open: what was left half way the last
/// time is put away when it opens.
@MainActor
final class TasksModel: ObservableObject {
    /// Something to tell at the bottom of the screen, for a while.
    enum Notice: Equatable {
        case message(String)
        case undo(UndoOffer)

        /// The undo, as long as on the web.
        var time: Duration {
            switch self {
            case .message: return .seconds(4)
            case .undo: return .seconds(7)
            }
        }
    }

    @Published private(set) var state: TasksUiState {
        didSet { sections = state.sections.map(Section.init) }
    }
    /// The ones of `state`. Each time they are asked for there, they come again from Kotlin.
    @Published private(set) var sections: [Section]
    @Published private(set) var notice: Notice?
    /// The one that has just been asked for, whether it is still there or not.
    @Published private(set) var openTaskId: Int64?

    let viewModel: TasksViewModel
    /// What is done with the lists themselves.
    let lists = TaskListsModel()
    private let wrapper: FlowWrapper<TasksUiState>
    private var watching: ComposeApp.Cancellable?
    private var comingBack: AnyCancellable?
    private var noticeTimer: Task<Void, Never>?

    /// How many there are. When the window of an iPad changes of width the section is made again, and for a moment
    /// there are two: the new one goes on where the other was.
    private nonisolated(unsafe) static var alive = 0

    /// The color of the first list, which is created without asking.
    static let firstListColor = "#1D7A72"

    static func newListId() -> String { UUID().uuidString.lowercased() }

    init() {
        viewModel = KoinHelper.shared.getTasksViewModel()
        wrapper = KoinIOSHelperKt.koinHelper.observeTasksUiState()
        if Self.alive == 0 {
            viewModel.closeTask()
            viewModel.show(view: .today, listId: nil)
        }
        Self.alive += 1
        guard let first = wrapper.currentValue() else { fatalError("The state of the tasks is always there") }
        state = first
        sections = first.sections.map(Section.init)
        openTaskId = first.openTask?.task.id
        watching = wrapper.watch { [weak self] state in
            // Kotlin watches on the main thread.
            MainActor.assumeIsolated { self?.take(state) }
        }
        lists.onNotice = { [weak self] in self?.tell($0) }
        viewModel.onScreenOpened()
        // What was for tomorrow may be for today now, and there may be news on the server. From here and not with the
        // `scenePhase` of a view: the ones that are under another are not told until they are seen again.
        comingBack = NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)
            .sink { [viewModel] _ in viewModel.onScreenOpened() }
    }

    deinit {
        watching?.cancel()
        noticeTimer?.cancel()
        Self.alive -= 1
        guard Self.alive == 0, let last = wrapper.currentValue() else { return }
        // What was being told is not told again the next time, nor can it be taken back.
        if let offer = last.undoOffer {
            viewModel.undoOver(offer: offer)
        } else if last.snackbarMessage != nil {
            viewModel.clearSnackbar()
        }
    }

    /// Does something and takes at once what comes out of it, without waiting for it to come around.
    func perform(_ action: (TasksViewModel) -> Void) {
        action(viewModel)
        if let now = wrapper.currentValue() { take(now) }
    }

    private func take(_ new: TasksUiState) {
        guard new !== state else { return }
        state = new
        // The first list is created without asking, as the web does: without one there is nothing to do here.
        if new.needsFirstList {
            let name = String(localized: "tasks.first_list", defaultValue: "Tasks", comment: "Name of the first list")
            viewModel.createList(list: NewTaskList(id: Self.newListId(), name: name, color: Self.firstListColor))
        }
        updateNotice()
    }

    // MARK: - Places

    func show(_ place: TasksPlace) {
        // Only if it is not there yet: showing it again would lose what is being searched.
        guard state.view != place.view || state.listId?.int64Value != place.listId else { return }
        perform { $0.show(view: place.view, listId: place.listId.map(KotlinLong.init(value:))) }
    }

    var query: Binding<String> {
        Binding(
            get: { self.state.searchQuery },
            set: { query in if query != self.state.searchQuery { self.perform { $0.search(query: query) } } }
        )
    }

    func refresh() async {
        viewModel.refresh()
        await awaitLoadingFinished { [weak self] in self?.state.isRefreshing ?? false }
    }

    // MARK: - The open task

    func open(_ taskId: Int64) {
        openTaskId = taskId
        perform { $0.openTask(taskId: taskId) }
    }

    func closeTask() {
        guard openTaskId != nil else { return }
        openTaskId = nil
        perform { $0.closeTask() }
    }

    /// Deleted here, or on the server while it was being read.
    func isGone(_ taskId: Int64) -> Bool { openTaskId == taskId && state.openTask == nil }

    // MARK: - Notices

    /// Something that does not come from the state.
    func tell(_ message: String) { show(.message(message)) }

    private func updateNotice() {
        let next: Notice? = if let offer = state.undoOffer {
            .undo(offer)
        } else {
            state.snackbarMessage.map { .message($0.localized) }
        }
        guard next != notice else { return }
        // What was told from here has its own time.
        if next == nil, isToldFromHere { return }
        show(next, isFromHere: false)
    }

    private var isToldFromHere = false

    private func show(_ next: Notice?, isFromHere: Bool = true) {
        isToldFromHere = isFromHere && next != nil
        notice = next
        noticeTimer?.cancel()
        guard let next else { return }
        noticeTimer = Task { [weak self] in
            try? await Task.sleep(for: next.time)
            if !Task.isCancelled { self?.noticeOver() }
        }
    }

    func undo() {
        guard case .undo(let offer) = notice else { return }
        perform { $0.undo(offer: offer) }
    }

    func noticeOver() {
        switch notice {
        case .undo(let offer): perform { $0.undoOver(offer: offer) }
        case .message where isToldFromHere: show(nil)
        case .message: perform { $0.clearSnackbar() }
        case nil: break
        }
    }
}

// MARK: - What the screens go through

extension TasksModel {
    struct Section: Identifiable {
        let kind: TasksSection.Kind
        let day: TaskDate?
        let count: Int
        let rows: [Row]

        init(_ section: TasksSection) {
            kind = section.kind
            day = section.day
            count = Int(section.count)
            rows = section.rows.map(Row.init)
        }

        var id: String { "\(kind.name)-\(day?.epochDay ?? 0)" }
    }

    struct Row: Identifiable {
        let id: Int64
        let row: TaskRow

        init(_ row: TaskRow) {
            id = row.task.id
            self.row = row
        }
    }
}

/// One of the views that gather tasks of every list, or a list.
enum TasksPlace: Hashable {
    case today, week, important, all, current, completed
    case list(Int64)

    init(_ view: ComposeApp.TasksView) {
        switch view {
        case .week: self = .week
        case .important: self = .important
        case .all: self = .all
        case .current: self = .current
        case .completed: self = .completed
        default: self = .today
        }
    }

    var view: ComposeApp.TasksView {
        switch self {
        case .today: return .today
        case .week: return .week
        case .important: return .important
        case .all: return .all
        case .current: return .current
        case .completed: return .completed
        case .list: return .list
        }
    }

    var listId: Int64? {
        if case .list(let id) = self { return id }
        return nil
    }

    /// `nil` for a list, which has its own.
    var name: String? {
        switch self {
        case .today: return String(localized: "Today")
        case .week: return String(localized: "Next 7 days")
        case .important: return String(localized: "Important")
        case .all: return String(localized: "All tasks")
        case .current: return String(localized: "tasks.current", defaultValue: "Current")
        case .completed: return String(localized: "tasks.completed", defaultValue: "Completed")
        case .list: return nil
        }
    }

    var icon: String {
        switch self {
        case .today: return "calendar.badge.checkmark"
        case .week: return "calendar"
        case .important: return "star.fill"
        case .all: return "tray.full"
        case .current: return "chart.line.uptrend.xyaxis"
        case .completed: return "checkmark.circle.fill"
        case .list: return "checklist"
        }
    }

    /// The same as on Android.
    var identifier: String {
        switch self {
        case .list(let id): return "tasks_list_\(id)"
        default: return "tasks_view_\(view.name.lowercased())"
        }
    }
}
