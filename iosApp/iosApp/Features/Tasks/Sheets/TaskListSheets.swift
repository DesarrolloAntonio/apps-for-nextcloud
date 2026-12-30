import SwiftUI
import ComposeApp

/// Who sees a list, and who can write in it.
struct ShareTaskListSheet: View {
    let list: TaskList
    @ObservedObject var lists: TaskListsModel
    @State private var query = ""

    var body: some View {
        let state = lists.state
        TaskSheetFrame(title: "Share", onSave: nil) {
            Section {
                HStack {
                    TextField("Name of a person, group or team", text: $query)
                        .autocorrectionDisabled()
                        .accessibilityIdentifier("tasks_share_search")
                    if state.isSearching { ProgressView() }
                }
                ForEach(Array(state.people.enumerated()), id: \.element.id) { index, person in
                    Button { lists.viewModel.share(listId: list.id, sharee: person) } label: { name(of: person) }
                        .accessibilityIdentifier("tasks_share_found_\(index)")
                }
                if !query.isBlank && state.people.isEmpty && !state.isSearching {
                    Text("Nobody with that name").foregroundStyle(.secondary)
                }
            }
            if let error = state.error { Text(error.localized).foregroundStyle(.red) }
            Section("Shared with") {
                if let sharees = state.sharees {
                    if sharees.isEmpty { Text("Only you see it").foregroundStyle(.secondary) }
                    ForEach(sharees, id: \.id) { row(of: $0) }
                } else if state.error == nil {
                    ProgressView()
                }
            }
        }
        .disabled(state.isBusy && state.sharees != nil)
        .onAppear { lists.viewModel.openSharing(listId: list.id) }
        .onChange(of: query) { lists.viewModel.findPeople(query: query) }
        // Whoever was looked for sees it now, and there is nobody else with that name.
        .onChange(of: state.sharees?.count) { if state.people.isEmpty { query = "" } }
        .onDisappear { lists.viewModel.clearError() }
    }

    private func row(of person: ListSharee) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                name(of: person)
                Spacer()
                Button { lists.viewModel.stopSharing(listId: list.id, sharee: person) } label: {
                    Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                }
                .buttonStyle(.borderless)
                .accessibilityLabel(String(localized: "Stop sharing with \(person.name)"))
            }
            Toggle("Can edit", isOn: Binding(
                get: { person.canWrite },
                set: { canWrite in
                    let changed = ListSharee(id: person.id, name: person.name, kind: person.kind, canWrite: canWrite)
                    lists.viewModel.share(listId: list.id, sharee: changed)
                }
            ))
        }
    }

    private func name(of person: ListSharee) -> some View {
        SwiftUI.Label {
            VStack(alignment: .leading) {
                Text(person.name)
                switch person.kind {
                case .group: Text("Group").font(.footnote).foregroundStyle(.secondary)
                case .team: Text("Team").font(.footnote).foregroundStyle(.secondary)
                default: EmptyView()
                }
            }
        } icon: {
            Image(systemName: person.kind == .person ? "person" : person.kind == .group ? "person.2" : "person.3")
        }
    }
}

/// What was deleted on the server, tasks and lists, to have it back or to get rid of it.
struct TasksTrashSheet: View {
    @ObservedObject var lists: TaskListsModel
    let now: TaskDate
    @State private var deleting: TrashedItem?
    @State private var isEmptying = false

    var body: some View {
        let state = lists.state
        TaskSheetFrame(title: "Trash", onSave: nil) {
            if let error = state.error {
                Text(error.localized).foregroundStyle(.red)
                if state.trash == nil { Button("Try again") { lists.viewModel.openTrash() } }
            }
            if let trash = state.trash {
                if !trash.isThere {
                    Text("Your server does not keep what is deleted")
                } else if trash.items.isEmpty {
                    Text("Nothing deleted").foregroundStyle(.secondary)
                } else {
                    Section {
                        ForEach(trash.items, id: \.id) { row(of: $0) }
                    } footer: {
                        if let days = trash.keptDays?.intValue {
                            Text("What is here is deleted for good after \(days) days")
                        }
                    }
                    Button("Empty trash", role: .destructive) { isEmptying = true }
                        .accessibilityIdentifier("tasks_trash_empty")
                }
            } else if state.error == nil {
                ProgressView()
            }
        }
        .disabled(state.isBusy && state.trash != nil)
        .onAppear { lists.viewModel.openTrash() }
        .onDisappear { lists.viewModel.clearError() }
        .alert("Empty the trash?", isPresented: $isEmptying) {
            Button("Empty trash", role: .destructive) {
                lists.viewModel.deleteForGood(items: lists.state.trash?.items ?? [])
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Nothing in it can be recovered afterwards.")
        }
        .alert(
            "Delete it for good?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }),
            presenting: deleting
        ) { item in
            Button("Delete", role: .destructive) { lists.viewModel.deleteForGood(items: [item]) }
            Button("Cancel", role: .cancel) {}
        } message: { item in
            Text("“\(item.title)” can't be recovered afterwards.")
        }
    }

    private func row(of item: TrashedItem) -> some View {
        let title = item.title.isBlank ? String(localized: "Untitled") : item.title
        let place = item.isList ? String(localized: "trash.list", defaultValue: "List") : item.listName
        let since = item.deletedAt.map { String(localized: "Deleted: \($0.fullText(now: now))") }
        return HStack(spacing: 14) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).fontWeight(.medium)
                Text([place, since].compactMap { $0 }.joined(separator: " · "))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
            Button { lists.viewModel.restore(item: item) } label: { Image(systemName: "arrow.uturn.backward") }
                .accessibilityLabel(String(localized: "Restore \(title)"))
            Button { deleting = item } label: { Image(systemName: "trash").foregroundStyle(.red) }
                .accessibilityLabel(String(localized: "Delete \(title) for good"))
        }
        .buttonStyle(.borderless)
    }
}

/// How the tasks are seen on this device.
struct TasksOptionsSheet: View {
    @ObservedObject var model: TasksModel
    /// The ones that may be there or not.
    let places: [TasksPlace]

    var body: some View {
        let state = model.state
        TaskSheetFrame(title: "tasks.options", onSave: nil) {
            Section {
                Picker("List for new tasks", selection: Binding(
                    get: { state.writableLists.first { $0.id == state.defaultListId?.int64Value }?.id },
                    set: { id in model.perform { $0.setDefaultList(listId: id.map(KotlinLong.init(value:))) } }
                )) {
                    Text("The last one used").tag(Int64?.none)
                    ForEach(state.writableLists, id: \.id) { Text($0.name).tag(Int64?.some($0.id)) }
                }
            }
            Section("What is shown above the lists") {
                ForEach(places, id: \.self) { place in
                    Picker(place.name ?? "", selection: Binding(
                        get: { state.visibilityOf(view: place.view) },
                        set: { chosen in model.perform { $0.setViewVisibility(view: place.view, visibility: chosen) } }
                    )) {
                        Text("Always").tag(ViewVisibility.always)
                        Text("With tasks").tag(ViewVisibility.withTasks)
                        Text("Never").tag(ViewVisibility.never)
                    }
                }
            }
        }
    }
}

struct OrderTaskListsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var lists: TaskListsModel
    @State var order: [TaskList]
    @State private var done: Int32?

    var body: some View {
        TaskSheetFrame(
            title: "Order of the lists", canSave: !lists.state.isBusy, closesOnSave: false,
            saveIdentifier: "tasks_order_save",
            onSave: {
                done = lists.state.done
                lists.viewModel.order(listIds: order.map { KotlinLong(value: $0.id) })
            }
        ) {
            if let error = lists.state.error { Text(error.localized).foregroundStyle(.red) }
            ForEach(order, id: \.id) { TaskListName(list: $0) }
                .onMove { order.move(fromOffsets: $0, toOffset: $1) }
        }
        .environment(\.editMode, .constant(.active))
        // It closes when it is on the server, and not before.
        .onChange(of: lists.state.done) { if let done, lists.state.done != done { dismiss() } }
        .onDisappear { lists.viewModel.clearError() }
    }
}
