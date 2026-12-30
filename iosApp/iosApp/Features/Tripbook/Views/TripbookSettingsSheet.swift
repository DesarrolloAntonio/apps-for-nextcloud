import SwiftUI
import ComposeApp

/// What is set once for all of Tripbook. It is kept on the server, so it is the same on the web.
struct TripbookSettingsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TripbookViewModelWrapper
    @StateObject private var search = AddressSearchModel()
    @FocusState private var isWriting: Bool
    @State private var isChoosingPoint = false
    @State private var isAskingToRemove = false

    private var home: HomePoint? { model.state.library.settings.home }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 0) {
                    MistGroupLabel(String(localized: "My home"))
                    MistGroup {
                        VStack(alignment: .leading, spacing: 14) {
                            text
                            if let home {
                                PlaceMiniMap(
                                    point: GeoPoint(latitude: home.lat, longitude: home.lon),
                                    name: String(localized: "Home"), style: .home, isVisited: false,
                                    tapLabel: String(localized: "Choose on the map")
                                ) { isChoosingPoint = true }
                                .frame(height: 160)
                            }
                            address
                            buttons
                        }
                        .padding(18)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    PhotoFolderGroup(model: model)
                    MatchRadiusGroup(model: model)
                    TagsGroup(model: model)
                    if let immich = model.state.immich, immich.configured { ImmichGroup(status: immich, model: model) }
                }
                .padding(.vertical, 16)
            }
            .background { MistBackground() }
            .navigationTitle("Tripbook settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
        }
        // A smaller one goes down on an iPad when the keyboard hides, and the button that was being touched is lost.
        .presentationSizing(.page)
        .sheet(isPresented: $isChoosingPoint) {
            LocationPicker(
                initial: home.map { GeoPoint(latitude: $0.lat, longitude: $0.lon) },
                nearby: model.state.library.places.compactMap(\.place.point),
                style: .home
            ) { model.viewModel.setHome(home: HomePoint(lat: $0.latitude, lon: $0.longitude, label: nil)) }
        }
        .sheet(isPresented: Binding(
            get: { search.state.found != nil }, set: { if !$0 { search.viewModel.closeFound() } }
        )) {
            LocationsSheet(locations: search.state.found ?? []) {
                search.clear()
                model.viewModel.setHome(home: HomePoint(lat: $0.lat, lon: $0.lon, label: $0.label))
            }
        }
        .alert("Remove your home?", isPresented: $isAskingToRemove) {
            Button("Cancel", role: .cancel) { }
            Button("Remove home", role: .destructive) { model.viewModel.setHome(home: nil) }
                .accessibilityIdentifier("tb_remove_home_confirm")
        } message: {
            Text("It is removed from the web too, and there are no drive times until you set it again.")
        }
        .tripbookMessages(model)
        .task { model.viewModel.loadImmich() }
    }

    private var text: some View {
        let s = MistScheme.current(colorScheme)
        return VStack(alignment: .leading, spacing: 4) {
            // One that was chosen on the map has no address.
            if let label = home?.label, !label.isBlank {
                Text(label)
                    .foregroundStyle(s.label)
            }
            Text(
                home == nil ? "Set your home to see how long it takes to get to each place."
                    : "Drive times are counted from here. It is saved on your server, so it is the same on the web."
            )
            .font(.subheadline)
            .foregroundStyle(s.secondary)
        }
    }

    private var address: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                TextField("Search for your address", text: $search.query)
                    .textContentType(.fullStreetAddress)
                    .focused($isWriting)
                    .submitLabel(.search)
                    .onSubmit { search.viewModel.search() }
                    .accessibilityIdentifier("tb_home_address")
                if search.state.isSearching {
                    ProgressView()
                } else {
                    Button {
                        // Or the keyboard is back when the list of addresses closes.
                        isWriting = false
                        search.viewModel.search()
                    } label: {
                        Image(systemName: "magnifyingglass")
                            .frame(width: 44, height: 44)
                            .contentShape(Rectangle())
                    }
                    .disabled(search.query.isBlank)
                    .accessibilityLabel("Look for the address")
                    .accessibilityIdentifier("tb_home_search")
                }
            }
            .frame(minHeight: 44)
            Divider()
            if let error = search.state.error {
                Text(error.localized)
                    .font(.footnote)
                    .foregroundStyle(MistScheme.current(colorScheme).error)
            }
        }
    }

    private var buttons: some View {
        VStack(alignment: .leading, spacing: 14) {
            Button { isChoosingPoint = true } label: {
                SwiftUI.Label("Choose on the map", systemImage: "map")
            }
            .accessibilityIdentifier("tb_home_on_map")
            if home != nil {
                Button("Remove home", role: .destructive) { isAskingToRemove = true }
                    .accessibilityIdentifier("tb_remove_home")
            }
        }
        .font(.subheadline.weight(.semibold))
        .buttonStyle(.borderless)
        .disabled(model.state.isWorking)
    }
}
