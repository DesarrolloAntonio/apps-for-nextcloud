import SwiftUI
import ComposeApp

/// Where to go: the views that gather tasks of every list, and the lists.
struct TaskPlacesView: View {
    @ObservedObject var model: TasksModel
    /// On an iPhone the ones that are under the title are not repeated here.
    let places: [TasksPlace]
    /// Where one is, on an iPad, where this stays in view.
    var selected: TasksPlace?
    let onOpen: (TasksPlace) -> Void
    let onNewList: () -> Void

    var body: some View {
        let state = model.state
        let own = state.lists.filter { !$0.isShared }
        let shared = state.lists.filter(\.isShared)
        VStack(spacing: 0) {
            MistGroup {
                ForEach(Array(places.enumerated()), id: \.element) { index, place in
                    TaskPlaceRow(
                        name: place.name ?? "", icon: place.icon, count: state.counts[place.view]?.intValue ?? 0,
                        isSelected: place == selected, isFirst: index == 0
                    ) { onOpen(place) }
                        .accessibilityIdentifier(place.identifier)
                }
            }
            .padding(.bottom, 26)

            MistGroupLabel(String(localized: "Your lists")) {
                Button(action: onNewList) {
                    SwiftUI.Label("New list", systemImage: "plus")
                        .font(.system(size: 14, weight: .semibold))
                        .fingerSized()
                }
                .accessibilityIdentifier("tasks_new_list")
            }
            MistGroup { TaskListRows(lists: own, counts: state.listCounts, selectedId: selected?.listId, onPick: open) }

            if !shared.isEmpty {
                MistGroupLabel(String(localized: "Shared with you"))
                    .padding(.top, 26)
                MistGroup {
                    TaskListRows(lists: shared, counts: state.listCounts, selectedId: selected?.listId, onPick: open)
                }
            }
        }
        .padding(.top, 8)
        .padding(.bottom, 40)
    }

    private func open(_ list: TaskList) { onOpen(.list(list.id)) }
}

struct TaskListRows: View {
    let lists: [TaskList]
    /// `nil` where how many tasks they have is beside the point.
    var counts: [KotlinLong: KotlinInt]?
    var selectedId: Int64?
    let onPick: (TaskList) -> Void

    var body: some View {
        ForEach(Array(lists.enumerated()), id: \.element.id) { index, list in
            TaskPlaceRow(
                name: list.name, detail: detail(list), icon: TasksPlace.list(list.id).icon, color: list.ownColor,
                count: counts.map { $0[KotlinLong(value: list.id)]?.intValue ?? 0 },
                isSelected: list.id == selectedId, isLocked: !list.canWrite, isFirst: index == 0
            ) { onPick(list) }
                .accessibilityIdentifier(TasksPlace.list(list.id).identifier)
        }
    }

    private func detail(_ list: TaskList) -> String? {
        list.ownerName.map { list.canWrite ? $0 : String(localized: "\($0) · read only") }
    }
}

private struct TaskPlaceRow: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let name: String
    var detail: String?
    let icon: String
    var color: Color?
    let count: Int?
    let isSelected: Bool
    var isLocked = false
    let isFirst: Bool
    let action: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Button(action: action) {
            HStack(spacing: 13) {
                MistIconTile(systemImage: icon, color: color ?? accent)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text(name)
                        .font(.system(size: 17))
                        .foregroundStyle(isSelected ? accent.mistInk(dark: s.isDark) : s.label)
                    if let detail {
                        Text(detail)
                            .font(.system(size: 13))
                            .foregroundStyle(s.secondary)
                    }
                }
                .lineLimit(1)
                Spacer(minLength: 8)
                if isLocked {
                    Image(systemName: "lock")
                        .font(.system(size: 14))
                        .foregroundStyle(s.secondary)
                        .accessibilityHidden(true)
                }
                if let count {
                    Text("\(count)")
                        .font(.system(size: 15))
                        .foregroundStyle(s.secondary)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .frame(minHeight: 54)
            .background(isSelected ? accent.opacity(0.12) : .clear)
            .contentShape(Rectangle())
            .overlay(alignment: .top) {
                if !isFirst {
                    Rectangle()
                        .fill(s.separator)
                        .frame(height: 0.5)
                        .padding(.leading, 62)
                }
            }
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}
