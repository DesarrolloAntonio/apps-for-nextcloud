import SwiftUI
import ComposeApp

/// One of the settings under its title.
private struct SettingGroup<Content: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    let title: String
    let hint: LocalizedStringKey
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(spacing: 0) {
            MistGroupLabel(title)
            MistGroup {
                VStack(alignment: .leading, spacing: 14) {
                    Text(hint)
                        .font(.subheadline)
                        .foregroundStyle(MistScheme.current(colorScheme).secondary)
                    content()
                }
                .padding(18)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .padding(.top, 20)
    }
}

/// A field with its button, which is only there to be touched when there is something else in the field.
private struct SavedField: View {
    @Environment(\.colorScheme) private var colorScheme
    let label: LocalizedStringKey
    /// What the server has.
    let saved: String
    let isSaving: Bool
    let identifier: String
    var keyboard: UIKeyboardType = .default
    /// What is wrong with what is written.
    var error: (String) -> String? = { _ in nil }
    let onSave: (String) -> Void
    @State private var written = ""
    @FocusState private var isWriting: Bool

    private var clean: String { written.trimmingCharacters(in: .whitespaces) }

    var body: some View {
        let wrong = clean.isEmpty ? nil : error(clean)
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                TextField(label, text: $written)
                    .keyboardType(keyboard)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .focused($isWriting)
                    .accessibilityIdentifier(identifier)
                Button("Save") {
                    isWriting = false
                    onSave(clean)
                }
                .fontWeight(.semibold)
                .buttonStyle(.borderless)
                .disabled(isSaving || clean.isEmpty || clean == saved || wrong != nil)
                .accessibilityIdentifier("\(identifier)_save")
            }
            .frame(minHeight: 44)
            Divider()
            if let wrong {
                Text(wrong)
                    .font(.footnote)
                    .foregroundStyle(MistScheme.current(colorScheme).error)
            }
        }
        // With what the server has each time it changes.
        .onChange(of: saved, initial: true) { written = saved }
    }
}

struct PhotoFolderGroup: View {
    @ObservedObject var model: TripbookViewModelWrapper

    var body: some View {
        SettingGroup(
            title: String(localized: "Photo folder"),
            hint: "The folder in your Files where the new photos of the places are kept. The ones there are stay where they are."
        ) {
            SavedField(
                label: "Folder", saved: model.state.library.settings.photoFolder, isSaving: model.state.isWorking,
                identifier: "tb_photo_folder"
            ) { model.viewModel.setPhotoFolder(folder: $0) }
        }
    }
}

struct MatchRadiusGroup: View {
    @ObservedObject var model: TripbookViewModelWrapper

    /// The ones of the server.
    private static let limits = 50...5_000

    var body: some View {
        SettingGroup(
            title: String(localized: "Stops and places"),
            hint: "A stop asks whether it is one of your places when the place is this near, or nearer."
        ) {
            SavedField(
                label: "Distance in metres", saved: "\(model.state.library.settings.matchRadiusM)",
                isSaving: model.state.isWorking, identifier: "tb_match_radius", keyboard: .numberPad,
                error: { text in
                    let isValid = Int(text).map(Self.limits.contains) ?? false
                    return isValid ? nil : String(localized: "From 50 to 5000 metres")
                },
                onSave: { text in
                    if let metres = Int32(text) { model.viewModel.setMatchRadius(metres: metres) }
                }
            )
        }
    }
}

struct TagsGroup: View {
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var isOpen = false

    var body: some View {
        let count = model.state.library.tags.count
        SettingGroup(
            title: String(localized: "Tags"), hint: "What you change here changes in every place that has the tag."
        ) {
            if count == 0 {
                Text("No tags yet")
            } else {
                Button("Change tags (\(count))") { isOpen = true }
                    .font(.subheadline.weight(.semibold))
                    .buttonStyle(.borderless)
                    .accessibilityIdentifier("tb_manage_tags")
            }
        }
        .sheet(isPresented: $isOpen) { TagsEditor(model: model) }
    }
}

/// All the tags, to change the name of one, make two into one or take it away from every place.
private struct TagsEditor: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var query = ""
    @State private var edited: PlaceTag?
    @State private var removed: PlaceTag?
    @State private var name = ""

    private var tags: [PlaceTag] { model.state.library.tags }

    var body: some View {
        NavigationStack {
            List(PlaceTagKt.withText(tags, query: query), id: \.key) { tag in
                Button {
                    name = tag.name
                    edited = tag
                } label: {
                    HStack {
                        Text(tag.name)
                        Spacer(minLength: 8)
                        Text("\(Int(tag.placeCount)) places").foregroundStyle(.secondary)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("tb_edit_tag_\(tag.key)")
                .swipeActions {
                    Button("Delete", role: .destructive) { removed = tag }
                }
            }
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search tags")
            .navigationTitle("Tags")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
        }
        .alert(
            "Rename the tag", isPresented: Binding(get: { edited != nil }, set: { if !$0 { edited = nil } }), presenting: edited
        ) { tag in
            TextField("Name", text: $name)
                .accessibilityIdentifier("tb_tag_name")
            Button("Save") { model.viewModel.renameTag(tag: tag, name: name) }
            Button("Remove from all places", role: .destructive) { removed = tag }
            Button("Cancel", role: .cancel) { }
        } message: { tag in
            // With the name of another one there is no way back: it is said before.
            if let joined = tags.first(where: { $0.key != tag.key && $0.key == PlaceTagKt.tagKey(name) }) {
                Text("It becomes one with “\(joined.name)”")
            }
        }
        .deleteConfirmation(
            removed.map { String(localized: "Remove “\($0.name)”?") } ?? "", item: $removed, identifier: "tb_tag_remove_confirm"
        ) { _ in
            String(localized: "It is taken away from all the places that have it. The places stay.")
        } onDelete: { model.viewModel.removeTag(tag: $0) }
    }
}

/// Only where the administrator of the server has set an Immich.
struct ImmichGroup: View {
    let status: ImmichStatus
    @ObservedObject var model: TripbookViewModelWrapper
    /// Not kept: it is a secret, and the server never gives it back.
    @State private var key = ""

    var body: some View {
        SettingGroup(
            title: "Immich",
            hint: "With your Immich API key you can make trips with its albums, without copying the photos to your Files. It only needs to read: album.read, asset.read and asset.view."
        ) {
            if status.connected { Text("Your Immich account is connected.") }
            SecureField("Immich API key", text: $key)
                .frame(minHeight: 44)
                .accessibilityIdentifier("tb_immich_key")
            Divider()
            HStack(spacing: 20) {
                Button("Connect") { model.viewModel.connectImmich(apiKey: key) }
                    .disabled(key.isBlank)
                    .accessibilityIdentifier("tb_immich_connect")
                if status.connected {
                    Button("Disconnect", role: .destructive) { model.viewModel.disconnectImmich() }
                        .accessibilityIdentifier("tb_immich_disconnect")
                }
            }
            .font(.subheadline.weight(.semibold))
            .buttonStyle(.borderless)
            .disabled(model.state.isWorking)
        }
        .onChange(of: status.connected) { key = "" }
    }
}
