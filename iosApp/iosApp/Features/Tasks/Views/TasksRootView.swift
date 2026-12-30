import SwiftUI
import ComposeApp

/// Root view of the tasks. On an iPhone it is pushed on the stack of Home; on an iPad it is a split view.
struct TasksRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    var onDismiss: (() -> Void)?
    @StateObject private var model = TasksModel()

    var body: some View {
        if model.state.lists.isEmpty {
            if let onDismiss {
                // On an iPad it takes the whole screen, without the stack of Home behind it.
                NavigationStack {
                    WithoutListsView(model: model)
                        .toolbar { ToolbarItem(placement: .topBarLeading) { TasksBackButton(action: onDismiss) } }
                }
            } else {
                WithoutListsView(model: model)
            }
        } else if isPadLayout(horizontalSizeClass) {
            TasksSplitView(model: model, onDismiss: onDismiss)
        } else {
            TasksPhoneView(model: model)
        }
    }
}

/// Back to Home, on an iPad.
struct TasksBackButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: "chevron.left").font(.system(size: 17, weight: .semibold))
        }
        .accessibilityLabel("Back")
    }
}

/// Until there is a list there is nothing else to show: either it is on its way or it could not be created.
private struct WithoutListsView: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TasksModel

    var body: some View {
        let state = model.state
        let s = MistScheme.current(colorScheme)
        VStack(spacing: 14) {
            if let error = state.error {
                Text("You have no lists yet")
                    .font(.system(size: 24, weight: .bold))
                    .foregroundStyle(s.label)
                Group {
                    Text("Your tasks live in lists on your Nextcloud, and the first one could not be created now.")
                    Text(error.localized).font(.system(size: 14))
                }
                .foregroundStyle(s.secondary)
                Button("Try again") { model.viewModel.refresh() }
                    .buttonStyle(.borderedProminent)
                    .buttonBorderShape(.capsule)
                    .padding(.top, 6)
            } else {
                AppLoadingView(
                    message: state.isCreatingList || state.needsFirstList
                        ? String(localized: "Creating your first list…") : nil
                )
            }
        }
        .multilineTextAlignment(.center)
        .padding(.horizontal, 32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background { MistBackground() }
        .navigationTitle("Tasks")
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// How the tasks are ordered, and with which tags. One button for both: the bar has to leave room for the name.
struct TasksSortMenu: View {
    @ObservedObject var model: TasksModel
    @Binding var sheet: TasksSheet?

    var body: some View {
        let state = model.state
        Menu {
            if !state.tags.isEmpty {
                Section {
                    Button { sheet = .filter } label: {
                        SwiftUI.Label("Filter by tags", systemImage: "line.3.horizontal.decrease")
                    }
                    .accessibilityIdentifier("tasks_filter")
                }
            }
            Picker("Sort by", selection: Binding(
                get: { state.sortBy },
                set: { sortBy in withAnimation { model.perform { $0.sortBy(sortBy: sortBy) } } }
            )) {
                ForEach(ComposeApp.TasksSortBy.entries, id: \.self) { Text($0.shownName).tag($0) }
            }
            // A menu of its own: with all of them in this one, what comes next is out of sight.
            .pickerStyle(.menu)
            Picker("Order", selection: Binding(
                get: { state.isSortAscending },
                set: { isAscending in withAnimation { model.perform { $0.setSortAscending(isAscending: isAscending) } } }
            )) {
                Text("Ascending").tag(true)
                Text("Descending").tag(false)
            }
        } label: {
            Image(systemName: "arrow.up.arrow.down" + (state.tagFilter.isEmpty ? "" : ".circle.fill"))
        }
        .accessibilityLabel(state.tags.isEmpty ? "Sort by" : "Sort and filter")
        .accessibilityIdentifier("tasks_sort")
    }
}

/// Writes a new task down, of the place that is being looked at.
struct NewTaskButton: View {
    @ObservedObject var model: TasksModel
    @Binding var sheet: TasksSheet?

    var body: some View {
        let state = model.state
        // Nothing new is already done, and a list to read only takes nothing.
        let isTaken = state.view != .completed && !(state.view == .list && state.list?.canWrite == false)
        if isTaken && !state.writableLists.isEmpty {
            Button {
                sheet = .add(model.viewModel.doNewDraft(parentId: nil), parentTitle: nil)
            } label: {
                Image(systemName: "plus")
            }
            .accessibilityLabel("New task")
            .accessibilityIdentifier("tasks_new_task")
        }
    }
}

/// What can be done with an open task that is not seen in it.
struct TaskMoreMenu: View {
    let detail: TaskDetail
    let model: TasksModel
    @Binding var sheet: TasksSheet?

    var body: some View {
        Menu {
            TaskMenuItems(
                task: detail.task, subtasksDone: Int(detail.subtasksDone), isInside: detail.parent != nil,
                canChange: detail.canChange, model: model, sheet: $sheet
            )
        } label: {
            Image(systemName: "ellipsis")
        }
        .accessibilityLabel("More options")
        .accessibilityIdentifier("task_more")
    }
}

extension TasksModel {
    /// The one that is being looked at.
    var place: TasksPlace {
        switch state.view {
        case .week: return .week
        case .important: return .important
        case .all: return .all
        case .current: return .current
        case .completed: return .completed
        case .list: return state.listId.map { .list($0.int64Value) } ?? .all
        default: return .today
        }
    }

    /// The views to go to, in their order.
    var places: [TasksPlace] { state.views.map(TasksPlace.init) }

    /// Of the place that is being looked at.
    var placeName: String { place.name ?? state.list?.name ?? String(localized: "Tasks") }

    /// What goes with the name of the place that is being looked at.
    var placeDetail: String? {
        switch place {
        case .today: return state.now.text(.dateTime.weekday(.wide).month(.wide).day())
        case .week: return state.now.weekText
        case .list(let id):
            guard state.list != nil else { return nil }
            let open = state.listCounts[KotlinLong(value: id)]?.intValue ?? 0
            return [state.list?.ownerName, String(localized: "\(open) open")]
                .compactMap { $0 }.joined(separator: " · ")
        default: return nil
        }
    }
}
