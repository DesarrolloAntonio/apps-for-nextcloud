import SwiftUI
import ComposeApp

struct NewTaskListSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TasksModel

    /// The same one while the sheet is open: trying again must not make another list.
    @State private var id = TasksModel.newListId()
    @State private var name = ""
    @State private var color = Self.colors[0]
    @FocusState private var isFocused: Bool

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

    private var isCreating: Bool { model.state.isCreatingList }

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
                    if let error = model.state.createListError {
                        Text(error.localized)
                            .font(.system(size: 14))
                            .foregroundStyle(s.error)
                            .padding(.horizontal, 8)
                    }
                    HStack {
                        ForEach(Self.colors, id: \.self) { option in
                            swatch(option)
                            if option != Self.colors.last { Spacer(minLength: 0) }
                        }
                    }
                    .padding(.horizontal, 6)
                }
                .padding(MistScheme.pad)
            }
            .background { MistBackground() }
            .navigationTitle("New list")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    if isCreating {
                        ProgressView()
                    } else {
                        Button("Create") {
                            model.perform { $0.createList(list: NewTaskList(id: id, name: name, color: color.hex)) }
                        }
                            .disabled(name.isBlank)
                            .accessibilityIdentifier("tasks_create_list")
                    }
                }
            }
        }
        .presentationDetents([.medium])
        .onAppear { isFocused = true }
        // It closes when the list is there, and not before: with a failure, what was written stays.
        .onChange(of: isCreating) { if !isCreating && model.state.createListError == nil { dismiss() } }
        .onDisappear { model.perform { $0.clearCreateListError() } }
    }

    private func swatch(_ option: ListColor) -> some View {
        let isSelected = option == color
        return Button { color = option } label: {
            Circle()
                .fill(Color(hex: option.hex))
                .frame(width: 36, height: 36)
                .overlay {
                    if isSelected {
                        Image(systemName: "checkmark").font(.system(size: 15, weight: .bold)).foregroundStyle(.white)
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
