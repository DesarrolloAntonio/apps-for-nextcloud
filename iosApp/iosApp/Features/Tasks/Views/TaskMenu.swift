import SwiftUI
import ComposeApp

/// What can be done with a task without opening it: the same in its row and when it is open.
struct TaskMenuItems: View {
    let task: NextcloudTask
    /// How many of the ones inside are closed.
    let subtasksDone: Int
    /// Whether it is in another one.
    let isInside: Bool
    /// `false` leaves only what does not change it.
    let canChange: Bool
    let model: TasksModel
    @Binding var sheet: TasksSheet?

    // With `Section` the buttons would lose their identifiers.
    var body: some View {
        if canChange {
            item("Add a subtask", "plus", "task_menu_subtask") {
                let id = KotlinLong(value: task.id)
                sheet = .add(model.viewModel.doNewDraft(parentId: id), parentTitle: task.shownTitle)
            }
            item(task.pinned ? "Unpin" : "Pin", task.pinned ? "pin.slash" : "pin", "task_pin") {
                model.perform { $0.setPinned(taskId: task.id, isPinned: !task.pinned) }
            }
            if subtasksDone > 0 {
                let isHidden = task.hidesClosedSubtasks
                item(
                    isHidden ? "Show completed subtasks" : "Hide completed subtasks",
                    isHidden ? "eye" : "eye.slash", "task_hide_closed"
                ) { model.perform { $0.setClosedSubtasksHidden(taskId: task.id, isHidden: !isHidden) } }
            }
            Divider()
            item("Duplicate", "plus.square.on.square", "task_duplicate") {
                model.perform { $0.duplicate(taskId: task.id) }
            }
            item("Move to another list", "folder", "task_move") { sheet = .move(task) }
            item("Put inside another task", "arrow.turn.down.right", "task_put_inside") { sheet = .nest(task) }
            if isInside {
                item("Take out of the other task", "arrow.turn.left.up", "task_take_out") {
                    model.perform { $0.nest(taskId: task.id, parentId: nil) }
                }
            }
            Divider()
        }
        if let date = task.due ?? task.start {
            item("See the day in Calendar", "calendar", "task_calendar") {
                model.lists.viewModel.openInCalendar(epochDay: date.epochDay)
            }
        }
        item("Export", "square.and.arrow.up", "task_export") { model.perform { $0.export(taskId: task.id) } }
        if canChange {
            Divider()
            Button(role: .destructive) {
                model.perform { $0.delete(taskId: task.id) }
            } label: {
                SwiftUI.Label("Delete", systemImage: "trash")
            }
            .accessibilityIdentifier("task_delete")
        }
    }

    private func item(
        _ name: LocalizedStringKey, _ icon: String, _ identifier: String, action: @escaping () -> Void
    ) -> some View {
        Button(action: action) { SwiftUI.Label(name, systemImage: icon) }.accessibilityIdentifier(identifier)
    }
}

/// What can be done with a list, the same among the others and when it is open.
struct TaskListMenuItems: View {
    let list: TaskList
    let model: TasksModel
    @Binding var sheet: TasksSheet?

    var body: some View {
        Group {
            if list.canWrite {
                Button { sheet = .editList(list) } label: { SwiftUI.Label("Edit list", systemImage: "pencil") }
                    .accessibilityIdentifier("tasks_edit_list")
            }
            if !list.isShared {
                Button { sheet = .shareList(list) } label: { SwiftUI.Label("Share", systemImage: "person.2") }
                    .accessibilityIdentifier("tasks_share_list")
            }
            Button { model.lists.viewModel.doCopyAddress(listId: list.id) } label: {
                SwiftUI.Label("Copy private link", systemImage: "link")
            }
            .accessibilityIdentifier("tasks_copy_address")
            Button { model.lists.viewModel.export(list: list) } label: {
                SwiftUI.Label("Export", systemImage: "square.and.arrow.up")
            }
            .accessibilityIdentifier("tasks_export_list")
            Divider()
            if list.canWrite {
                Button { sheet = .deleteClosed(list) } label: {
                    SwiftUI.Label("Delete completed tasks", systemImage: "checkmark.circle.badge.xmark")
                }
                .accessibilityIdentifier("tasks_delete_closed")
            }
            Button(role: .destructive) { sheet = .deleteList(list) } label: {
                if list.isShared {
                    SwiftUI.Label("Stop seeing it", systemImage: "eye.slash")
                } else {
                    SwiftUI.Label("Delete list", systemImage: "trash")
                }
            }
            .accessibilityIdentifier("tasks_delete_list")
        }
    }
}

/// The menu of the list that is being looked at.
struct TaskListMenu: View {
    @ObservedObject var model: TasksModel
    @Binding var sheet: TasksSheet?

    var body: some View {
        if model.state.view == .list, let list = model.state.list {
            Menu {
                TaskListMenuItems(list: list, model: model, sheet: $sheet)
            } label: {
                Image(systemName: "ellipsis")
            }
            .accessibilityLabel(String(localized: "Options of the list \(list.name)"))
            .accessibilityIdentifier("tasks_list_menu")
        }
    }
}
