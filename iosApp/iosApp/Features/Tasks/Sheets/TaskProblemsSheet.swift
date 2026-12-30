import SwiftUI
import ComposeApp

/// What was written here and the server did not take. Nothing of it is thrown away without an answer.
struct TaskProblemsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TasksModel
    @State private var savingTaskId: Int64?

    private var problems: [TaskProblem] { model.state.problems }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    Text("They could not be left on the server without asking you.")
                        .font(.system(size: 15))
                        .foregroundStyle(MistScheme.current(colorScheme).secondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 6)
                    ForEach(problems, id: \.task.id) { problem in
                        ProblemCard(problem: problem, now: model.state.now) {
                            savingTaskId = problem.task.id
                        } onAnswer: { answer in
                            withAnimation { model.perform { $0.answer(taskId: problem.task.id, answer: answer) } }
                        }
                    }
                }
                .padding(MistScheme.pad)
            }
            .background { MistBackground() }
            .navigationTitle(String(localized: "\(problems.count) tasks need you"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
            }
            .navigationDestination(item: $savingTaskId) { taskId in
                ScrollView {
                    TaskListChoice(lists: lists(for: taskId)) { list in
                        savingTaskId = nil
                        model.perform { $0.answer(taskId: taskId, answer: TaskAnswerSaveIn(listId: list.id)) }
                    }
                }
                .background { MistBackground() }
                .navigationTitle("Save in another list")
                .navigationBarTitleDisplayMode(.inline)
            }
        }
        // When none is left it closes by itself.
        .onChange(of: problems.isEmpty) { if problems.isEmpty { dismiss() } }
    }

    private func lists(for taskId: Int64) -> [TaskList] {
        problems.first { $0.task.id == taskId }.map { model.state.listsToSave(problem: $0) } ?? []
    }
}

private struct ProblemCard: View {
    @Environment(\.colorScheme) private var colorScheme
    let problem: TaskProblem
    let now: TaskDate
    /// Asks for the list first.
    let onSaveInList: () -> Void
    let onAnswer: (TaskAnswer) -> Void

    private var isDisputed: Bool { problem.kind == .changedOnBothSides }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        VStack(alignment: .leading, spacing: 13) {
            HStack(spacing: 13) {
                MistIconTile(
                    systemImage: isDisputed ? "pencil" : "icloud.slash", accent: isDisputed ? .sage : .rose, size: 40
                )
                .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text(problem.task.shownTitle)
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(s.label)
                    Text(why)
                        .font(.system(size: 14))
                        .foregroundStyle(s.secondary)
                }
            }
            if isDisputed {
                if let title = problem.serverTitle { versions(problem.task.title, title) }
                if let notes = problem.serverNotes { versions(problem.task.notes, notes) }
            }
            if problem.kind == .deletedElsewhere {
                Text("What you had written in it is still on this one.")
                    .font(.system(size: 15))
                    .foregroundStyle(s.label)
            }
            FlowLayout { answers }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .mistCard(radius: MistScheme.smallRadius)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("tasks_problem_\(problem.task.id)")
    }

    private var why: String {
        switch problem.kind {
        case .changedOnBothSides:
            if problem.serverNotes == nil { return String(localized: "The title changed here and on the server") }
            if problem.serverTitle == nil { return String(localized: "The notes changed here and on the server") }
            return String(localized: "The title and the notes changed here and on the server")
        case .deletedElsewhere: return String(localized: "This task was deleted on another device")
        case .listGone: return String(localized: "Its list is not on the server any more")
        case .notAllowed:
            return problem.listName.map { String(localized: "You can't write in “\($0)”") }
                ?? String(localized: "You can't write in its list")
        default: return String(localized: "The server does not take it as it is")
        }
    }

    /// The same thing as it is on each side.
    private func versions(_ mine: String, _ server: String) -> some View {
        HStack(alignment: .top, spacing: 8) {
            version(String(localized: "This device"), nil, mine, isMine: true)
            version(
                String(localized: "version.server", defaultValue: "Server"),
                problem.serverChangedAt?.fullText(now: now), server, isMine: false
            )
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    private func version(_ side: String, _ date: String?, _ text: String, isMine: Bool) -> some View {
        let s = MistScheme.current(colorScheme)
        return VStack(alignment: .leading, spacing: 5) {
            Text(side).font(.system(size: 13, weight: .bold))
            if let date { Text(date).font(.system(size: 12)) }
            Text(text.isBlank ? String(localized: "version.empty", defaultValue: "Empty") : text)
                .font(.system(size: 15))
                .lineLimit(12)
        }
        .foregroundStyle(isMine ? s.accent(.sage).fg : s.label)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .padding(13)
        .background(
            RoundedRectangle(cornerRadius: 18, style: .continuous).fill(isMine ? s.accent(.sage).bg : s.fieldBg)
        )
    }

    /// The first one is the one that loses nothing.
    @ViewBuilder
    private var answers: some View {
        switch problem.kind {
        case .changedOnBothSides:
            if problem.serverNotes != nil {
                best("Keep both") { onAnswer(TaskAnswerKeepBoth.shared) }
                other("Mine") { onAnswer(TaskAnswerKeepMine.shared) }
            } else {
                best("Mine") { onAnswer(TaskAnswerKeepMine.shared) }
            }
            other("Server's") { onAnswer(TaskAnswerKeepServers.shared) }
        case .deletedElsewhere:
            best(LocalizedStringResource("task.createAgain", defaultValue: "Create it again")) { onAnswer(TaskAnswerCreateAgain.shared) }
            other("Discard") { onAnswer(TaskAnswerDiscard.shared) }
        case .listGone, .notAllowed:
            best("Save in another list", action: onSaveInList)
            other("Discard") { onAnswer(TaskAnswerDiscard.shared) }
        default:
            best("Try again") { onAnswer(TaskAnswerTryAgain.shared) }
            other("Discard") { onAnswer(TaskAnswerDiscard.shared) }
        }
    }

    private func best(_ text: LocalizedStringResource, action: @escaping () -> Void) -> some View {
        Button(action: action) { Text(text) }.buttonStyle(.borderedProminent).buttonBorderShape(.capsule)
    }

    private func other(_ text: LocalizedStringKey, action: @escaping () -> Void) -> some View {
        Button(text, action: action).buttonStyle(.bordered).buttonBorderShape(.capsule)
    }
}
