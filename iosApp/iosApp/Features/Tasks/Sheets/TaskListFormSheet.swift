import SwiftUI
import ComposeApp

/// The name and the color of a list, a new one or one there is.
struct TaskListFormSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TasksModel
    @ObservedObject var lists: TaskListsModel
    /// `nil` for a new one.
    let list: TaskList?

    /// The same one while the sheet is open: trying again must not make another list.
    @State private var id = TasksModel.newListId()
    @State private var name: String
    @State private var color: String
    @State private var done: Int32?
    @FocusState private var isFocused: Bool

    init(model: TasksModel, list: TaskList? = nil) {
        self.model = model
        lists = model.lists
        self.list = list
        _name = State(initialValue: list?.name ?? "")
        _color = State(initialValue: list?.color ?? TasksModel.firstListColor)
    }

    private struct ListColor: Hashable {
        let hex: String
        let name: String
    }

    /// The same as on Android. All of them let a white sign be read on top.
    private static let colors = [
        ListColor(hex: TasksModel.firstListColor, name: String(localized: "color.teal", defaultValue: "Teal")),
        ListColor(hex: "#2F75B5", name: String(localized: "color.blue", defaultValue: "Blue")),
        ListColor(hex: "#4C8038", name: String(localized: "color.green", defaultValue: "Green")),
        ListColor(hex: "#9A6B08", name: String(localized: "color.gold", defaultValue: "Gold")),
        ListColor(hex: "#C2562D", name: String(localized: "color.orange", defaultValue: "Orange")),
        ListColor(hex: "#B5447A", name: String(localized: "color.pink", defaultValue: "Pink"))
    ]

    private var isBusy: Bool { list == nil ? model.state.isCreatingList : lists.state.isBusy }
    private var error: UiText? { list == nil ? model.state.createListError : lists.state.error }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    TextField("Name", text: $name)
                        .focused($isFocused)
                        .submitLabel(.done)
                        .padding(.horizontal, 18)
                        .frame(minHeight: 50)
                        .mistCard(radius: MistScheme.smallRadius)
                        .accessibilityIdentifier("tasks_list_name")
                    if let error {
                        Text(error.localized)
                            .font(.system(size: 14))
                            .foregroundStyle(s.error)
                            .padding(.horizontal, 8)
                    }
                    HStack {
                        ForEach(Self.colors, id: \.self) { option in
                            swatch(option)
                            Spacer(minLength: 0)
                        }
                        ColorPicker("Another color", selection: other, supportsOpacity: false)
                            .labelsHidden()
                            .accessibilityIdentifier("tasks_color_other")
                    }
                    .padding(.horizontal, 6)
                }
                .padding(MistScheme.pad)
            }
            .background { MistBackground() }
            .navigationTitle(list == nil ? "New list" : "Edit list")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    if isBusy {
                        ProgressView()
                    } else {
                        Button(list == nil ? "Create" : "Save", action: save)
                            .disabled(name.isBlank)
                            .accessibilityIdentifier("tasks_create_list")
                    }
                }
            }
        }
        .presentationDetents([.medium])
        .onAppear { isFocused = list == nil }
        // It closes when the list is there, and not before: with a failure, what was written stays.
        .onChange(of: model.state.isCreatingList) {
            if list == nil && !model.state.isCreatingList && model.state.createListError == nil { dismiss() }
        }
        .onChange(of: lists.state.done) { if let done, lists.state.done != done { dismiss() } }
        .onDisappear {
            if list == nil { model.perform { $0.clearCreateListError() } } else { lists.viewModel.clearError() }
        }
    }

    private func save() {
        if let list {
            done = lists.state.done
            lists.viewModel.edit(listId: list.id, name: name, color: color)
        } else {
            model.perform { $0.createList(list: NewTaskList(id: id, name: name, color: color)) }
        }
    }

    private var other: Binding<Color> {
        Binding(get: { Color(hex: color) }, set: { color = $0.hex })
    }

    private func swatch(_ option: ListColor) -> some View {
        let isSelected = option.hex.caseInsensitiveCompare(color) == .orderedSame
        return Button { color = option.hex } label: {
            Circle()
                .fill(Color(hex: option.hex))
                .frame(width: 32, height: 32)
                .overlay {
                    if isSelected {
                        Image(systemName: "checkmark").font(.system(size: 14, weight: .bold)).foregroundStyle(.white)
                    }
                }
                .padding(4)
                .overlay {
                    if isSelected { Circle().strokeBorder(MistScheme.current(colorScheme).label, lineWidth: 2) }
                }
        }
        .buttonStyle(.plain)
        .accessibilityLabel(option.name)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

private extension Color {
    /// `#RRGGBB`. The picker gives some that are out of what a screen of the web can show.
    var hex: String {
        var (red, green, blue, alpha): (CGFloat, CGFloat, CGFloat, CGFloat) = (0, 0, 0, 0)
        UIColor(self).getRed(&red, green: &green, blue: &blue, alpha: &alpha)
        let parts = [red, green, blue].map { Int((min(max($0, 0), 1) * 255).rounded()) }
        return String(format: "#%02X%02X%02X", parts[0], parts[1], parts[2])
    }
}
