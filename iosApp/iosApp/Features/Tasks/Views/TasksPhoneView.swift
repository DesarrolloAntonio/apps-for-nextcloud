import SwiftUI
import ComposeApp

/// Today, the week and the lists under the same title. A list and a task are opened on top.
struct TasksPhoneView: View {
    private enum Tab: Hashable, CaseIterable {
        case today, week, lists

        /// What is searched from the lists, or written, is of all of them.
        var place: TasksPlace {
            switch self {
            case .today: return .today
            case .week: return .week
            case .lists: return .all
            }
        }

        var name: String { self == .lists ? String(localized: "Lists") : place.name ?? "" }

        var identifier: String {
            switch self {
            case .today: return "tasks_tab_today"
            case .week: return "tasks_tab_week"
            case .lists: return "tasks_tab_lists"
            }
        }
    }

    @ObservedObject private var model: TasksModel
    @State private var tab: Tab
    @State private var sheet: TasksSheet?
    @State private var place: TasksPlace?
    @State private var openTaskId: Int64?
    @State private var isIn = false

    init(model: TasksModel) {
        self.model = model
        // Where one was, if this comes from the interface of an iPad whose window has become narrow.
        let place = model.place
        _tab = State(initialValue: Tab.allCases.first { $0.place == place } ?? .lists)
    }

    private var showsPlaces: Bool { tab == .lists && model.state.searchQuery.isBlank }

    var body: some View {
        VStack(spacing: 0) {
            MistSegmented(items: Tab.allCases, selection: $tab, title: \.name, identifier: \.identifier)
                .padding(.horizontal, MistScheme.pad)
                .padding(.vertical, 8)
            if showsPlaces {
                ScrollView {
                    TaskPlacesView(
                        // The ones that are under the title are always there.
                        model: model, places: model.places.filter { $0 != .today && $0 != .week }, sheet: $sheet,
                        onOpen: { chosen in
                            model.show(chosen)
                            place = chosen
                        }
                    )
                }
                .refreshable { await model.refresh() }
            } else {
                TaskSectionsView(
                    model: model, sheet: $sheet, onOpenTask: { openTaskId = $0 }, onOpenToday: { tab = .today }
                )
            }
        }
        .background { MistBackground() }
        .navigationTitle("Tasks")
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: model.query, prompt: "Search tasks")
        .toolbar {
            ToolbarItem(placement: .principal) {
                TasksTitle(title: String(localized: "Tasks"), detail: tab == .lists ? nil : model.placeDetail)
            }
            ToolbarItemGroup(placement: .primaryAction) {
                TasksSortMenu(model: model, sheet: $sheet)
                NewTaskButton(model: model, sheet: $sheet)
            }
        }
        .onChange(of: tab) {
            model.perform { $0.search(query: "") }
            model.show(tab.place)
        }
        .navigationDestination(item: $place) { _ in
            TasksPlaceScreen(model: model)
                // Once it has gone, and not as soon as the way back starts: it would be seen changing.
                .onDisappear { if place == nil { model.show(tab.place) } }
        }
        .navigationDestination(item: $openTaskId) { TaskScreen(taskId: $0, model: model) }
        .onAppear {
            // What was open before, if anything. Only when it comes in, and not each time that what is on top goes.
            guard !isIn else { return }
            isIn = true
            if model.place != tab.place { place = model.place } else { openTaskId = model.openTaskId }
        }
        .onChange(of: openTaskId) { if openTaskId == nil { model.closeTask() } }
        .opensNewTask(model, isOnTop: place == nil && openTaskId == nil) { openTaskId = $0 }
        .tasksSheets($sheet, model: model)
        .tasksNotices(model)
    }
}

/// One of the lists, or a view of all of them.
private struct TasksPlaceScreen: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var model: TasksModel
    @State private var sheet: TasksSheet?
    @State private var openTaskId: Int64?
    @State private var isIn = false

    var body: some View {
        TaskSectionsView(
            model: model, sheet: $sheet, onOpenTask: { openTaskId = $0 }, onOpenToday: {}
        )
        .background { MistBackground() }
        .navigationTitle(model.placeName)
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: model.query, prompt: "Search tasks")
        .toolbar {
            ToolbarItem(placement: .principal) { TasksTitle(title: model.placeName, detail: model.placeDetail) }
            ToolbarItemGroup(placement: .primaryAction) {
                TasksSortMenu(model: model, sheet: $sheet)
                TaskListMenu(model: model, sheet: $sheet)
                NewTaskButton(model: model, sheet: $sheet)
            }
        }
        .navigationDestination(item: $openTaskId) { TaskScreen(taskId: $0, model: model) }
        .onAppear {
            guard !isIn else { return }
            isIn = true
            openTaskId = model.openTaskId
        }
        // There is nothing left to see in it. The notice says why.
        .onChange(of: model.state.isListGone) { if model.state.isListGone { dismiss() } }
        .onChange(of: openTaskId) { if openTaskId == nil { model.closeTask() } }
        .opensNewTask(model, isOnTop: openTaskId == nil) { openTaskId = $0 }
        .tasksSheets($sheet, model: model)
        .tasksNotices(model)
    }
}

/// An open task, which takes the whole screen. The ones inside it are opened on top.
struct TaskScreen: View {
    @Environment(\.dismiss) private var dismiss
    let taskId: Int64
    /// The task this one was opened from.
    var below: Int64?
    @ObservedObject var model: TasksModel
    /// What is seen of it. While another one is on top, the last there was.
    @State private var detail: TaskDetail?
    @State private var sheet: TasksSheet?
    @State private var openTaskId: Int64?
    @State private var isLeaving = false

    var body: some View {
        Group {
            if let detail {
                TaskDetailView(detail: detail, model: model, sheet: $sheet, onOpenTask: open)
            } else {
                Color.clear
            }
        }
        .background { MistBackground(spansSplitView: true) }
        .navigationTitle("")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if let detail {
                ToolbarItem(placement: .primaryAction) {
                    TaskMoreMenu(detail: detail, model: model, sheet: $sheet)
                }
            }
        }
        .navigationDestination(item: $openTaskId) { TaskScreen(taskId: $0, below: taskId, model: model) }
        .opensNewTask(model, isOnTop: openTaskId == nil) { openTaskId = $0 }
        .tasksSheets($sheet, model: model)
        .tasksNotices(model)
        .onAppear { if openTaskId == nil { show() } }
        // Back from the one that was on top.
        .onChange(of: openTaskId) { if openTaskId == nil { show() } }
        .onChange(of: model.state) { take() }
    }

    private func show() {
        model.open(taskId)
        take()
    }

    private func take() {
        if let open = model.state.openTask, open.task.id == taskId {
            detail = open
        } else if model.isGone(taskId), !isLeaving {
            isLeaving = true
            dismiss()
        }
    }

    /// The one it is part of may be right below.
    private func open(_ id: Int64) { if id == below { dismiss() } else { openTaskId = id } }
}

/// The name of a place with what goes with it, in the bar.
struct TasksTitle: View {
    @Environment(\.colorScheme) private var colorScheme
    let title: String
    let detail: String?

    var body: some View {
        VStack(spacing: 0) {
            Text(title).font(.headline)
            if let detail {
                Text(detail)
                    .font(.caption)
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
            }
        }
        .lineLimit(1)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

private struct NewTaskOpener: ViewModifier {
    @ObservedObject var model: TasksModel
    let isOnTop: Bool
    let onOpen: (Int64) -> Void

    func body(content: Content) -> some View {
        content.onChange(of: model.state.taskToOpen) {
            // What there is now: a screen that was covered is told late of what changed meanwhile.
            guard isOnTop, let id = model.state.taskToOpen?.int64Value else { return }
            model.perform { $0.taskOpened() }
            onOpen(id)
        }
    }
}

extension View {
    /// Opens the task that has just been created to go on writing in it.
    func opensNewTask(_ model: TasksModel, isOnTop: Bool, onOpen: @escaping (Int64) -> Void) -> some View {
        modifier(NewTaskOpener(model: model, isOnTop: isOnTop, onOpen: onOpen))
    }
}
