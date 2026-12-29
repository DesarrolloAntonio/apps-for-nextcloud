import SwiftUI
import ComposeApp

/// All the collections, there can be a hundred of them: one under the other, or with a photo in as many columns as fit.
/// It has no scroll of its own, as `PlacesContent`.
struct CollectionsContent: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TripbookViewModelWrapper
    let query: String
    @Binding var sheet: TripbookSheet?
    let onOpen: (String) -> Void
    /// Grows with the text: with very large text there is one in each row.
    @ScaledMetric(relativeTo: .subheadline) private var cardWidth: CGFloat = 156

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
            Group {
                if model.state.areCollectionsInGrid { grid(shown) } else { list(shown) }
            }
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("tb_collections")
        }
    }

    private func list(_ shown: [CollectionItem]) -> some View {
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
    }

    private func grid(_ shown: [CollectionItem]) -> some View {
        LazyVGrid(
            columns: [GridItem(.adaptive(minimum: min(cardWidth, 300)), spacing: MistScheme.tileGap)],
            spacing: MistScheme.tileGap
        ) {
            ForEach(shown) { item in
                CollectionCard(item: item, images: model.state.images) { onOpen(item.id) }
                    .accessibilityIdentifier("tb_collection_\(item.id)")
            }
        }
        .padding(.horizontal, MistScheme.pad)
    }
}

/// As the card of a place, with the photo of one of its places.
private struct CollectionCard: View {
    @Environment(\.colorScheme) private var colorScheme
    let item: CollectionItem
    let images: ImageAccess?
    let onTap: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 0) {
                picture
                    .frame(height: 108)
                    .clipShape(RoundedRectangle(cornerRadius: MistScheme.photoRadius, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    // Always as tall as two lines, so that the cards of a row are the same height.
                    Text(item.collection.name)
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(s.label)
                        .lineLimit(2, reservesSpace: true)
                    Text("\(Int(item.placeCount)) places")
                        .font(.footnote)
                        .foregroundStyle(s.secondary)
                }
                .multilineTextAlignment(.leading)
                .padding(8)
            }
            .padding(6)
            .frame(maxWidth: .infinity, alignment: .leading)
            .mistCard(radius: MistScheme.photoCardRadius)
        }
        .buttonStyle(ScaleButtonStyle())
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private var picture: some View {
        if let cover = item.coverPlace {
            PlaceImage(photo: cover.cover, images: images, style: cover.category.style)
        } else {
            let pair = MistScheme.current(colorScheme).accent(.lilac)
            pair.bg.overlay { Image(systemName: "folder").font(.system(size: 34)).foregroundStyle(pair.fg) }
        }
    }
}

/// Between the list and the photos.
struct CollectionsViewButton: View {
    @ObservedObject var model: TripbookViewModelWrapper

    var body: some View {
        let isGrid = model.state.areCollectionsInGrid
        Button { model.viewModel.setCollectionsInGrid(inGrid: !isGrid) } label: {
            Image(systemName: isGrid ? "list.bullet" : "square.grid.2x2")
        }
        .accessibilityLabel(isGrid ? "See as a list" : "See with photos")
        .accessibilityIdentifier("tb_collections_view")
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
