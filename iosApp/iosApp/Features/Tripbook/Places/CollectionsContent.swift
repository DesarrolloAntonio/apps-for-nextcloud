import SwiftUI
import ComposeApp

/// All the collections, one under the other: there can be a hundred of them. It has no scroll of its own, as
/// `PlacesContent`.
struct CollectionsContent: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TripbookViewModelWrapper
    let query: String
    @Binding var sheet: TripbookSheet?
    let onOpen: (String) -> Void

    var body: some View {
        let all = model.state.library.collections
        let shown = SearchTextKt.named(all, query: query)
        if shown.isEmpty {
            if !all.isEmpty {
                AppEmptyStateView(
                    icon: "magnifyingglass",
                    title: String(localized: "Nothing matches"),
                    description: String(localized: "No collection has “\(query)” in its name.")
                )
                .padding(.top, 40)
            } else if model.state.isLoading {
                ProgressView().controlSize(.large).padding(.top, 80)
            } else {
                AppEmptyStateView(
                    icon: "folder",
                    title: String(localized: "No collections yet"),
                    description: String(
                        localized: "Keep together the places that go together: a region, a kind of trip, a wish list."
                    ),
                    actionTitle: String(localized: "New collection")
                ) { sheet = .collection(CollectionSheet.new) }
                .padding(.top, 40)
            }
        } else {
            MistGroup {
                LazyVStack(spacing: 0) {
                    ForEach(Array(shown.enumerated()), id: \.element.id) { index, item in
                        MistGlyphRow(
                            title: item.collection.name, systemImage: "folder", showsTopSeparator: index > 0,
                            action: { onOpen(item.id) }
                        ) {
                            HStack(spacing: 8) {
                                Text("\(Int(item.placeCount))")
                                    .font(.system(size: 15))
                                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
                                MistDisclosure()
                            }
                        }
                        .accessibilityIdentifier("tb_collection_\(item.id)")
                    }
                }
            }
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("tb_collections")
        }
    }
}

/// The places of the collection that is open, on a screen of its own.
struct CollectionScreen: View {
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var sheet: TripbookSheet?
    @State private var openPlaceId: String?
    @State private var isMapOpen = false
    /// While it closes there is none.
    @State private var title = ""

    var body: some View {
        ScrollView {
            PlacesContent(model: model, sheet: $sheet, showsChips: false, onSeeOnMap: { isMapOpen = true }) {
                openPlaceId = $0
            }
            .padding(.top, 8)
            .padding(.bottom, 40)
        }
        .refreshable { await model.refresh() }
        .background { MistBackground() }
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: $model.query, prompt: "Search places")
        .toolbar {
            ToolbarItem(placement: .primaryAction) { FiltersButton(model: model, sheet: $sheet) }
        }
        .onChange(of: model.state.openCollection?.collection.name, initial: true) { _, name in
            if let name { title = name }
        }
        .navigationDestination(item: $openPlaceId) { PlaceScreen(placeId: $0, model: model) }
        .navigationDestination(isPresented: $isMapOpen) { PlacesMapScreen(model: model) }
        .tripbookSheets($sheet, model: model)
        .tripbookMessages(model)
    }
}

/// The collections a place is in, to be ticked.
struct CollectionPicker: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var form: PlaceFormModel
    @State private var query = ""
    @State private var isMakingCollection = false

    var body: some View {
        NavigationStack {
            List(SearchTextKt.named(form.state.collections, query: query)) { item in
                let isOn = form.draft.collectionIds.contains(item.id)
                Button { form.viewModel.toggleCollection(collectionId: item.id) } label: {
                    HStack {
                        Text(item.collection.name)
                        Spacer(minLength: 8)
                        if isOn { Image(systemName: "checkmark").fontWeight(.semibold).foregroundStyle(.tint) }
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isOn ? .isSelected : [])
                .accessibilityIdentifier("tb_pick_\(item.id)")
            }
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search collections")
            .navigationTitle("Collections")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                SheetCloseItem { dismiss() }
                ToolbarItem(placement: .primaryAction) {
                    Button { isMakingCollection = true } label: { Image(systemName: "plus") }
                        .accessibilityLabel("New collection")
                        .accessibilityIdentifier("tb_picker_new")
                }
            }
        }
        .sheet(isPresented: $isMakingCollection) {
            CollectionSheet(collection: CollectionSheet.new) { collection, _ in
                form.viewModel.createCollection(collection: collection)
            }
        }
    }
}
