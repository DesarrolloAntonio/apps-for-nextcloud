import SwiftUI
import ComposeApp

/// The filters change the list behind the sheet at once, so that the button can say how many places are left.
struct PlaceFiltersSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var isChoosingHome = false
    @State private var isMakingCollection = false

    private var state: TripbookUiState { model.state }
    private var filter: PlaceFilter { model.state.filter }

    private func set(_ filter: PlaceFilter) { model.viewModel.setFilter(filter: filter) }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 22) {
                    MistGroup {
                        MistRow(
                            title: String(localized: "Sort by"), systemImage: "arrow.up.arrow.down", accent: .lilac,
                            isLast: true
                        ) {
                            Picker(
                                "Sort by", selection: Binding(get: { filter.sort }, set: { set(filter.with(sort: $0)) })
                            ) {
                                ForEach(PlaceSort.entries, id: \.self) { Text($0.label).tag($0) }
                            }
                            .labelsHidden()
                            .fixedSize()
                            .accessibilityIdentifier("tb_sort")
                        }
                    }
                    driveTime
                    section("Category") { categories }
                    section("Rating") { ratings }
                    section("Collection") { collections }
                    if !state.library.tags.isEmpty { section("Tags") { tags } }
                }
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .background { MistBackground() }
            .safeAreaInset(edge: .bottom) {
                Button { dismiss() } label: {
                    Text("Show \(state.places.count) places")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.glassProminent)
                .controlSize(.large)
                .padding(.horizontal, MistScheme.pad)
                .padding(.bottom, 8)
                .accessibilityIdentifier("tb_show_places")
            }
            .navigationTitle("Filters")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                SheetCloseItem { dismiss() }
                ToolbarItem(placement: .primaryAction) {
                    Button("Clear all") { model.viewModel.clearFilter() }
                        .disabled(!filter.isActive)
                }
            }
        }
        .sheet(isPresented: $isChoosingHome) {
            LocationPicker(
                initial: state.library.settings.home.map { GeoPoint(latitude: $0.lat, longitude: $0.lon) },
                nearby: state.library.places.compactMap(\.place.point),
                style: .home
            ) { model.viewModel.setHome(home: HomePoint(lat: $0.latitude, lon: $0.longitude, label: nil)) }
        }
        .sheet(isPresented: $isMakingCollection) {
            CollectionSheet(collection: CollectionSheet.new) {
                model.viewModel.saveCollection(collection: $0, before: $1)
            }
        }
        .tripbookMessages(model)
    }

    private func section<Content: View>(
        _ title: LocalizedStringResource, @ViewBuilder content: () -> Content
    ) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            MistGroupLabel(String(localized: title))
            FlowLayout { content() }
                .padding(.horizontal, MistScheme.pad)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    // MARK: - Drive time

    private var driveTime: some View {
        let home = state.library.settings.home
        let s = MistScheme.current(colorScheme)
        return VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Drive time from home"))
            MistGroup {
                VStack(alignment: .leading, spacing: 10) {
                    if home != nil {
                        DriveTimeSlider(minutes: filter.maxDriveMinutes?.intValue) {
                            set(filter.with(maxDriveMinutes: .some($0)))
                        }
                    } else {
                        Text("Set your home to see how long it takes to get to each place.")
                            .font(.subheadline)
                            .foregroundStyle(s.secondary)
                    }
                    HStack(spacing: 20) {
                        Button(home == nil ? "Set home" : "Change home") { isChoosingHome = true }
                            .accessibilityIdentifier("tb_home")
                        if home != nil {
                            Button("Remove home") { model.viewModel.setHome(home: nil) }
                        }
                    }
                    .font(.subheadline.weight(.semibold))
                    .buttonStyle(.borderless)
                }
                .padding(18)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }

    // MARK: - Chips

    private var categories: some View {
        ForEach(CategoryLook.all(with: state.library.categories)) { look in
            let isOn = filter.categories.contains(look.key)
            FilterChip(text: look.chipText, isSelected: isOn, systemImage: look.style.systemImage, size: .regular) {
                set(filter.with(categories: filter.categories.toggling(look.key)))
            }
            .accessibilityIdentifier("tb_filter_category_\(look.key)")
        }
    }

    private var ratings: some View {
        ForEach(2...5, id: \.self) { stars in
            let isOn = filter.minRating?.intValue == stars
            FilterChip(
                text: stars == 5 ? "5" : "\(stars)+", isSelected: isOn, systemImage: "star.fill", size: .regular
            ) {
                set(filter.with(minRating: .some(isOn ? nil : stars)))
            }
            .accessibilityLabel(String(localized: "At least \(stars) stars"))
        }
    }

    @ViewBuilder
    private var collections: some View {
        ForEach(state.library.collections) { item in
            let isOn = filter.collectionId == item.id
            FilterChip(text: item.collection.name, isSelected: isOn, systemImage: "folder", size: .regular) {
                set(filter.with(collectionId: .some(isOn ? nil : item.id)))
            }
        }
        FilterChip(text: String(localized: "New collection"), isSelected: false, systemImage: "plus", size: .regular) {
            isMakingCollection = true
        }
        .accessibilityIdentifier("tb_new_collection")
    }

    private var tags: some View {
        ForEach(state.library.tags, id: \.self) { tag in
            FilterChip(text: tag, isSelected: filter.tags.contains(tag), systemImage: "tag", size: .regular) {
                set(filter.with(tags: filter.tags.toggling(tag)))
            }
        }
    }
}

extension CategoryLook {
    /// An emoji goes with the text: a chip only has room for a symbol.
    var chipText: String {
        if case .emoji(let emoji) = style.glyph { return "\(emoji) \(name)" }
        return name
    }
}

extension Set {
    func toggling(_ element: Element) -> Set { contains(element) ? subtracting([element]) : union([element]) }
}

private extension PlaceSort {
    var label: String {
        switch self {
        case .updated: return String(localized: "Last Modified")
        case .rating: return String(localized: "Rating")
        case .driveTime: return String(localized: "Drive time")
        default: return String(localized: "Name")
        }
    }
}

private struct DriveTimeSlider: View {
    private static let steps = [30, 60, 90, 120, 180, 240, 360, 480]

    let minutes: Int?
    let onChange: (Int?) -> Void
    /// The last one is "any": it takes the filter away.
    @State private var position: Double

    init(minutes: Int?, onChange: @escaping (Int?) -> Void) {
        self.minutes = minutes
        self.onChange = onChange
        _position = State(initialValue: Self.position(of: minutes))
    }

    private static func position(of minutes: Int?) -> Double {
        Double(minutes.flatMap { value in steps.firstIndex { $0 >= value } } ?? steps.count)
    }

    private var text: String {
        guard let step = Self.steps[safe: Int(position)] else { return String(localized: "Any time") }
        return String(localized: "Up to \(TripbookFormat.duration(seconds: step * 60))")
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(text).font(.headline)
            Slider(value: $position, in: 0...Double(Self.steps.count), step: 1) { isMoving in
                if !isMoving { onChange(Self.steps[safe: Int(position)]) }
            }
            .accessibilityLabel("Drive time from home")
            .accessibilityValue(text)
        }
        // "Clear all" moves it from outside.
        .onChange(of: minutes) { _, minutes in position = Self.position(of: minutes) }
    }
}
