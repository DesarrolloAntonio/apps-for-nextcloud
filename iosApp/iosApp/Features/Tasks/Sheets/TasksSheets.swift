import SwiftUI
import ComposeApp

/// What opens over a screen of the tasks.
enum TasksSheet: Identifiable {
    /// With the title of the task the new one goes inside of.
    case add(TaskDraft, parentTitle: String?)
    case dates(NextcloudTask, startsWithStart: Bool)
    case tags(NextcloudTask)
    case move(NextcloudTask)
    case newList
    case problems

    var id: String {
        switch self {
        case .add: return "add"
        case .dates(let task, _): return "dates-\(task.id)"
        case .tags(let task): return "tags-\(task.id)"
        case .move(let task): return "move-\(task.id)"
        case .newList: return "newList"
        case .problems: return "problems"
        }
    }
}

private struct TasksSheets: ViewModifier {
    @EnvironmentObject private var themeManager: ThemeManager
    @EnvironmentObject private var authManager: AuthManager
    @Binding var sheet: TasksSheet?
    let model: TasksModel

    func body(content: Content) -> some View {
        content.sheet(item: $sheet) { sheet in
            view(of: sheet)
                .presentationCornerRadius(MistScheme.cardRadius)
                .appEnvironment(themeManager, authManager)
        }
    }

    @ViewBuilder
    private func view(of sheet: TasksSheet) -> some View {
        switch sheet {
        case .add(let draft, let parentTitle):
            AddTaskSheet(
                draft: draft, parentTitle: parentTitle, lists: model.state.writableLists, now: model.state.now
            ) { draft, opens in model.perform { $0.add(draft: draft, opens: opens) } }
        case .dates(let task, let startsWithStart):
            TaskDatesSheet(
                dates: TaskDates(start: task.start, due: task.due), startsWithStart: startsWithStart,
                now: model.state.now
            ) { dates, from in model.perform { $0.setDates(taskId: task.id, dates: dates, from: from) } }
        case .tags(let task):
            TaskTagsSheet(tags: task.tags, known: model.viewModel.knownTags()) { tags, from in
                model.perform { $0.setTags(taskId: task.id, tags: tags, from: from) }
            }
        case .move(let task):
            MoveTaskSheet(lists: model.state.writableLists, selectedId: task.listId) { list in
                model.perform { $0.moveTo(taskId: task.id, listId: list.id) }
            }
        case .newList: NewTaskListSheet(model: model)
        case .problems: TaskProblemsSheet(model: model)
        }
    }
}

extension View {
    func tasksSheets(_ sheet: Binding<TasksSheet?>, model: TasksModel) -> some View {
        modifier(TasksSheets(sheet: sheet, model: model))
    }
}

/// Chooses the list a task goes to. The one it is in is not another choice.
private struct MoveTaskSheet: View {
    @Environment(\.dismiss) private var dismiss
    let lists: [TaskList]
    let selectedId: Int64
    let onPick: (TaskList) -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                TaskListChoice(lists: lists, selectedId: selectedId) { list in
                    dismiss()
                    if list.id != selectedId { onPick(list) }
                }
            }
            .background { MistBackground() }
            .navigationTitle("Move to another list")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

struct TaskListChoice: View {
    let lists: [TaskList]
    var selectedId: Int64?
    let onPick: (TaskList) -> Void

    var body: some View {
        MistGroup { TaskListRows(lists: lists, selectedId: selectedId, onPick: onPick) }
            .padding(.vertical, 16)
    }
}
