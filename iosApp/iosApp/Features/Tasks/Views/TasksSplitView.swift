import SwiftUI
import ComposeApp

/// The tasks on an iPad: where to go is in the sidebar, and beside it the tasks. With room for it, the open one stays
/// beside its list.
struct TasksSplitView: View {
    @ObservedObject private var model: TasksModel
    private let onDismiss: (() -> Void)?

    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var sheet: TasksSheet?
    /// Beside the list or on top of it, depending on the room there is.
    @State private var path: [Int64]
    @State private var width: CGFloat = 0

    init(model: TasksModel, onDismiss: (() -> Void)?) {
        self.model = model
        self.onDismiss = onDismiss
        // The one that was open, if this comes from the interface of an iPhone in a window that has become wide.
        _path = State(initialValue: model.openTaskId.map { [$0] } ?? [])
    }

    private static let paneWidth: CGFloat = 400
    private static let sidebarWidth: CGFloat = 300

    /// The room there is beside the sidebar.
    private var isWide: Bool { width - (columnVisibility == .detailOnly ? 0 : Self.sidebarWidth) >= 760 }
    private var taskInPane: Int64? { isWide ? path.last : nil }

    var body: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            sidebar.navigationSplitViewColumnWidth(min: 280, ideal: Self.sidebarWidth, max: 340)
        } detail: {
            NavigationStack(path: pushed) {
                tasks.navigationDestination(for: Int64.self) {
                    TaskScreenInStack(taskId: $0, model: model, path: $path)
                }
            }
        }
        .navigationSplitViewStyle(.balanced)
        // From outside: what is in the pane is not measured again while there is something on top of it.
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        // A single background for all panes: with one per pane there is a cut at the divider.
        .mistSharedCanvas(tint: nil)
        .onChange(of: path.last) {
            if let id = path.last { model.open(id) } else { model.closeTask() }
        }
        .onChange(of: model.state) {
            if let id = path.last, model.isGone(id) { path.removeLast() }
        }
        // There is nothing left to see in it. The notice says why.
        .onChange(of: model.state.isListGone) { if model.state.isListGone { show(.today) } }
        .opensNewTask(model, isOnTop: true) { path.append($0) }
        .tasksSheets($sheet, model: model)
        .tasksNotices(model)
    }

    /// What is on top of the list. SwiftUI empties it by itself when the task goes to its pane, and that is not to
    /// close it.
    private var pushed: Binding<[Int64]> {
        Binding(get: { isWide ? [] : path }, set: { if !isWide { path = $0 } })
    }

    // MARK: - Panes

    private var sidebar: some View {
        ScrollView {
            TaskPlacesView(
                model: model, places: [.today, .week, .important, .all, .completed], selected: model.place,
                onOpen: show, onNewList: { sheet = .newList }
            )
        }
        .scrollIndicators(.hidden)
        // No background of its own: the sidebar of the system is glass, and an opaque one would cover it.
        .navigationTitle("Tasks")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if let onDismiss { ToolbarItem(placement: .topBarLeading) { TasksBackButton(action: onDismiss) } }
        }
        .refreshable { await model.refresh() }
    }

    private func show(_ place: TasksPlace) {
        // What was open is of what there was before.
        path = []
        model.show(place)
    }

    private var tasks: some View {
        HStack(spacing: 0) {
            TaskSectionsView(
                model: model, selectedTaskId: taskInPane, onOpenTask: { path = [$0] },
                onOpenProblems: { sheet = .problems }, onOpenToday: { show(.today) }
            )
            if let taskInPane {
                pane(taskInPane)
                    .frame(width: Self.paneWidth)
                    .padding(.trailing, MistScheme.pad)
                    .transition(.move(edge: .trailing).combined(with: .opacity))
            }
        }
        .animation(.snappy, value: taskInPane == nil)
        .background { MistBackground(spansSplitView: true) }
        .navigationTitle(model.placeName)
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: model.query, prompt: "Search tasks")
        .toolbar {
            ToolbarItem(placement: .principal) { TasksTitle(title: model.placeName, detail: model.placeDetail) }
            ToolbarItemGroup(placement: .primaryAction) {
                TasksSortMenu(model: model)
                NewTaskButton(model: model, sheet: $sheet)
            }
        }
    }

    private func pane(_ taskId: Int64) -> some View {
        VStack(spacing: 0) {
            if let detail = model.state.openTask, detail.task.id == taskId {
                HStack(spacing: 4) {
                    Spacer()
                    if detail.canChange {
                        TaskMoreMenu(task: detail.task, model: model, sheet: $sheet).paneButton()
                    }
                    Button { path = [] } label: { Image(systemName: "xmark") }
                        .accessibilityLabel("Close")
                        .paneButton()
                }
                .padding(.horizontal, 10)
                .padding(.top, 8)
                TaskDetailView(detail: detail, model: model, sheet: $sheet) { path.append($0) }
            } else {
                Color.clear
            }
        }
        .background(.ultraThinMaterial)
        .clipShape(RoundedRectangle(cornerRadius: MistScheme.cardRadius, style: .continuous))
        .padding(.vertical, 8)
    }
}

/// An open task on top of its list, where the stack is of the split view.
private struct TaskScreenInStack: View {
    let taskId: Int64
    @ObservedObject var model: TasksModel
    @Binding var path: [Int64]
    @State private var detail: TaskDetail?
    @State private var sheet: TasksSheet?

    var body: some View {
        Group {
            if let detail {
                TaskDetailView(detail: detail, model: model, sheet: $sheet) { path.append($0) }
            } else {
                Color.clear
            }
        }
        .background { MistBackground(spansSplitView: true) }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if let detail, detail.canChange {
                ToolbarItem(placement: .primaryAction) {
                    TaskMoreMenu(task: detail.task, model: model, sheet: $sheet)
                }
            }
        }
        .tasksSheets($sheet, model: model)
        .onChange(of: model.state, initial: true) {
            if let open = model.state.openTask, open.task.id == taskId { detail = open }
        }
    }
}

private extension View {
    func paneButton() -> some View {
        font(.system(size: 16, weight: .semibold))
            .foregroundStyle(.secondary)
            .frame(width: 40, height: 40)
            .contentShape(Rectangle())
    }
}
