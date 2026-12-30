import SwiftUI
import UniformTypeIdentifiers
import ComposeApp

/// What opens over a screen of the tasks.
enum TasksSheet: Identifiable {
    /// With the title of the task the new one goes inside of.
    case add(TaskDraft, parentTitle: String?)
    case dates(NextcloudTask, startsWithStart: Bool)
    case tags(NextcloudTask)
    case move(NextcloudTask)
    /// Inside another one.
    case nest(NextcloudTask)
    case repetition(NextcloudTask)
    case reminders(NextcloudTask)
    case progress(NextcloudTask)
    case completedAt(NextcloudTask)
    case location(NextcloudTask)
    case url(NextcloudTask)
    case filter
    case newList
    case editList(TaskList)
    case shareList(TaskList)
    /// These two ask before doing it.
    case deleteClosed(TaskList)
    case deleteList(TaskList)
    case orderLists
    case trash
    /// With the views that may be among the lists or not.
    case options([TasksPlace])
    case problems

    var id: String {
        switch self {
        case .add: return "add"
        case .dates(let task, _): return "dates-\(task.id)"
        case .tags(let task): return "tags-\(task.id)"
        case .move(let task): return "move-\(task.id)"
        case .nest(let task): return "nest-\(task.id)"
        case .repetition(let task): return "repeat-\(task.id)"
        case .reminders(let task): return "reminders-\(task.id)"
        case .progress(let task): return "progress-\(task.id)"
        case .completedAt(let task): return "completedAt-\(task.id)"
        case .location(let task): return "location-\(task.id)"
        case .url(let task): return "url-\(task.id)"
        case .filter: return "filter"
        case .newList: return "newList"
        case .editList(let list): return "editList-\(list.id)"
        case .shareList(let list): return "shareList-\(list.id)"
        case .deleteClosed(let list): return "deleteClosed-\(list.id)"
        case .deleteList(let list): return "deleteList-\(list.id)"
        case .orderLists: return "orderLists"
        case .trash: return "trash"
        case .options: return "options"
        case .problems: return "problems"
        }
    }

    fileprivate var isQuestion: Bool {
        switch self {
        case .deleteClosed, .deleteList: return true
        default: return false
        }
    }
}

private struct TasksSheets: ViewModifier {
    @EnvironmentObject private var themeManager: ThemeManager
    @EnvironmentObject private var authManager: AuthManager
    @Binding var sheet: TasksSheet?
    let model: TasksModel

    func body(content: Content) -> some View {
        content
            .sheet(item: Binding(get: { sheet?.isQuestion == true ? nil : sheet }, set: { sheet = $0 })) { sheet in
                view(of: sheet)
                    .presentationCornerRadius(MistScheme.cardRadius)
                    .appEnvironment(themeManager, authManager)
            }
            .alert(
                question?.title ?? "",
                isPresented: Binding(get: { question != nil }, set: { if !$0 && question != nil { sheet = nil } }),
                presenting: question
            ) { question in
                Button(question.action, role: .destructive, action: question.onConfirm)
                Button("Cancel", role: .cancel) {}
            } message: { Text($0.message) }
            .background { TasksFiles(model: model, lists: model.lists, isFree: sheet == nil) }
    }

    private struct Question {
        let title: String
        let message: String
        let action: String
        let onConfirm: () -> Void
    }

    private var question: Question? {
        switch sheet {
        case .deleteClosed(let list):
            return Question(
                title: String(localized: "Delete completed tasks?"),
                message: String(localized: "The completed tasks of “\(list.name)” go to the trash of your Nextcloud."),
                action: String(localized: "Delete")
            ) { model.perform { $0.deleteClosed(listId: list.id) } }
        case .deleteList(let list) where list.isShared:
            return Question(
                title: String(localized: "Stop seeing “\(list.name)”?"),
                message: String(localized: "Its owner keeps it, and would have to share it with you again."),
                action: String(localized: "Stop seeing it")
            ) { model.lists.viewModel.delete(listId: list.id) }
        case .deleteList(let list):
            return Question(
                title: String(localized: "Delete “\(list.name)”?"),
                message: String(
                    localized: "It goes with all its tasks. It can be recovered from the trash of your Nextcloud."
                ),
                action: String(localized: "Delete")
            ) { model.lists.viewModel.delete(listId: list.id) }
        default: return nil
        }
    }

    @ViewBuilder
    private func view(of sheet: TasksSheet) -> some View {
        switch sheet {
        case .add(let draft, let parentTitle):
            AddTaskSheet(
                draft: draft, parentTitle: parentTitle, lists: model.state.writableLists, now: model.state.now
            ) { draft, opens in
                model.perform { $0.add(draft: draft, opens: opens) }
            } onAddEach: { draft in
                model.perform { $0.addEach(draft: draft) }
            }
        case .dates(let task, let startsWithStart):
            TaskDatesSheet(
                dates: TaskDates(start: task.start, due: task.due), startsWithStart: startsWithStart,
                now: model.state.now
            ) { dates, from in model.perform { $0.setDates(taskId: task.id, dates: dates, from: from) } }
        case .tags(let task):
            TaskTagsSheet(tags: task.tags, known: model.state.tags) { tags, from in
                model.perform { $0.setTags(taskId: task.id, tags: tags, from: from) }
            }
        case .move(let task):
            MoveTaskSheet(lists: model.state.writableLists, selectedId: task.listId) { list in
                model.perform { $0.moveTo(taskId: task.id, listId: list.id) }
            }
        case .nest(let task):
            TaskParentSheet(options: model.viewModel.parentsFor(taskId: task.id).map(TasksModel.Row.init)) { parent in
                model.perform { $0.nest(taskId: task.id, parentId: KotlinLong(value: parent)) }
            }
        case .repetition(let task):
            TaskRepeatSheet(initial: task.repeat, day: task.due ?? task.start ?? model.state.now) { chosen in
                model.perform { $0.setRepeat(taskId: task.id, repeat: chosen) }
            }
        case .reminders(let task):
            TaskRemindersSheet(
                reminders: task.reminders, dates: TaskDates(start: task.start, due: task.due), now: model.state.now
            ) { reminders, from in
                model.perform { $0.setReminders(taskId: task.id, reminders: reminders, from: from) }
            }
        case .progress(let task):
            TaskProgressSheet(percent: Double(task.percent)) { percent in
                if percent != task.percent { model.perform { $0.setPercent(taskId: task.id, percent: percent) } }
            }
        case .completedAt(let task):
            TaskMomentSheet(date: (task.completedAt ?? model.state.now).date) { date in
                model.perform { $0.setCompletedAt(taskId: task.id, date: date) }
            }
        case .location(let task):
            TaskLineSheet(title: "task.location", hint: "Address or place", isAddress: false, text: task.location) { text in
                model.perform { $0.setLocation(taskId: task.id, location: text) }
            }
        case .url(let task):
            TaskLineSheet(title: "Link", hint: "Web address", isAddress: true, text: task.url) { text in
                model.perform { $0.setUrl(taskId: task.id, url: text) }
            }
        case .filter: TaskFilterSheet(model: model)
        case .newList: TaskListFormSheet(model: model)
        case .editList(let list): TaskListFormSheet(model: model, list: list)
        case .shareList(let list): ShareTaskListSheet(list: list, lists: model.lists)
        case .orderLists: OrderTaskListsSheet(lists: model.lists, order: model.state.lists)
        case .trash: TasksTrashSheet(lists: model.lists, now: model.state.now)
        case .options(let places): TasksOptionsSheet(model: model, places: places)
        // They are asked in an alert.
        case .deleteClosed, .deleteList: EmptyView()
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

// MARK: - Files

private struct CalendarDocument: FileDocument {
    static let readableContentTypes: [UTType] = [.calendarEvent]
    let text: String

    init(text: String) { self.text = text }

    init(configuration: ReadConfiguration) throws {
        text = configuration.file.regularFileContents.flatMap { String(data: $0, encoding: .utf8) } ?? ""
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}

/// Asks where to keep the file of a task or of a list once there is one, and tells what went wrong with a list.
private struct TasksFiles: View {
    @ObservedObject var model: TasksModel
    @ObservedObject var lists: TaskListsModel
    /// Whether there is nothing open where a failure is told.
    let isFree: Bool

    var body: some View {
        let file = model.state.file ?? lists.state.file
        Color.clear
            .fileExporter(
                isPresented: Binding(get: { file != nil }, set: { _ in }),
                document: file.map { CalendarDocument(text: $0.text) }, contentTypes: [.calendarEvent],
                defaultFilename: file?.name
            ) { result in
                forget()
                if case .success = result {
                    model.tell(String(localized: "File saved"))
                } else {
                    model.tell(String(localized: "The file could not be saved"))
                }
            } onCancellation: {
                forget()
            }
            .onChange(of: lists.state.error) { if isFree { lists.tellError() } }
    }

    private func forget() {
        if model.state.file != nil { model.perform { $0.fileKept() } } else { lists.viewModel.fileKept() }
    }
}
