import SwiftUI
import ComposeApp

/// The collection that is open, over its places.
struct CollectionHeader: View {
    @Environment(\.colorScheme) private var colorScheme
    let item: CollectionItem
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?
    let onSeeOnMap: () -> Void
    @State private var deleted: PlaceCollection?

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(item.collection.name)
                    .font(.title3.bold())
                    .foregroundStyle(s.label)
                Text(subtitle)
                    .font(.subheadline)
                    .foregroundStyle(s.secondary)
            }
            Spacer(minLength: 0)
            MistMoreMenu {
                Button(action: onSeeOnMap) {
                    SwiftUI.Label("See on the map", systemImage: "map")
                }
                .accessibilityIdentifier("tb_collection_map")
                Button { sheet = .collection(item.collection) } label: {
                    SwiftUI.Label("Rename", systemImage: "pencil")
                }
                Button(role: .destructive) { deleted = item.collection } label: {
                    SwiftUI.Label("Delete", systemImage: "trash")
                }
            }
            .accessibilityLabel("More options")
            .accessibilityIdentifier("tb_collection_menu")
        }
        .padding(.horizontal, MistScheme.pad + 6)
        .alert(
            deleted.map { String(localized: "Delete “\($0.name)”?") } ?? "",
            isPresented: Binding(get: { deleted != nil }, set: { if !$0 { deleted = nil } }),
            presenting: deleted
        ) { collection in
            Button("Cancel", role: .cancel) { }
            Button("Delete", role: .destructive) {
                model.viewModel.deleteCollection(collectionId: collection.id)
            }
            .accessibilityIdentifier("tb_collection_delete")
        } message: { _ in
            Text("The places in it are not deleted.")
        }
    }

    private var subtitle: String {
        if let description = item.collection.description_, !description.isBlank { return description }
        return String(localized: "\(Int(item.placeCount)) places")
    }
}

/// The name of a collection. For a new one, `collection` has no id.
struct CollectionSheet: View {
    let collection: PlaceCollection
    /// It has been deleted somewhere else while its name was being changed.
    var isGone = false
    /// With the one it opened with, which is `nil` for a new one: only what has been changed goes up.
    let onSave: (_ collection: PlaceCollection, _ before: PlaceCollection?) -> Void

    static let new = PlaceCollection(id: "", name: "", description: nil)

    var body: some View {
        NameSheet(
            title: collection.id.isEmpty ? String(localized: "New collection") : String(localized: "Rename collection"),
            placeholder: String(localized: "Name"),
            initialName: collection.name,
            fieldIdentifier: "tb_collection_name",
            saveIdentifier: "tb_collection_save",
            limit: TripbookLimits.shared.NAME,
            isGone: isGone
        ) { name in
            onSave(
                PlaceCollection(id: collection.id, name: name, description: collection.description_),
                collection.id.isEmpty ? nil : collection
            )
        }
        .presentationDetents([.medium])
    }
}
