import SwiftUI
import ComposeApp

/// The collection that is open, over its places. Its name is the title of the screen.
struct CollectionHeader: View {
    @Environment(\.colorScheme) private var colorScheme
    let item: CollectionItem
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?
    let onSeeOnMap: () -> Void
    @State private var deleted: PlaceCollection?

    var body: some View {
        let s = MistScheme.current(colorScheme)
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 12) {
                Text("\(Int(item.placeCount)) places")
                    .font(.subheadline)
                    .foregroundStyle(s.secondary)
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
            // What is being looked for goes first.
            if let description, model.state.filter.query.isBlank {
                CollectionDescription(text: description)
            }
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

    private var description: String? {
        item.collection.description_.flatMap { $0.isBlank ? nil : $0.trimmingCharacters(in: .whitespacesAndNewlines) }
    }
}

/// The first lines of what a collection says of itself, and the rest with a tap: it is above the places, not instead.
private struct CollectionDescription: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let text: String
    @State private var isWhole = false
    @State private var shownHeight: CGFloat = 0
    @State private var wholeHeight: CGFloat = 0

    /// Half a point: the two are measured apart.
    private var isLong: Bool { isWhole || wholeHeight > shownHeight + 0.5 }

    var body: some View {
        Button { withAnimation { isWhole.toggle() } } label: {
            VStack(alignment: .leading, spacing: 4) {
                Text(text)
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
                    .lineLimit(isWhole ? nil : 2)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { shownHeight = $0 }
                    .background(alignment: .top) {
                        Text(text)
                            .fixedSize(horizontal: false, vertical: true)
                            .hidden()
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { wholeHeight = $0 }
                    }
                if isLong {
                    Text(isWhole ? "Show less" : "Show more")
                        .fontWeight(.semibold)
                        .foregroundStyle(MistScheme.current(colorScheme).inkPair(accent).bg)
                }
            }
            .font(.subheadline)
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!isLong)
        .accessibilityIdentifier("tb_collection_description")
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
