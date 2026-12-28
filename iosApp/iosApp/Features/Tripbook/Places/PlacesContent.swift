import SwiftUI
import ComposeApp

/// The places that pass the filter, with what goes above them. It has no scroll of its own: the title of the screen and
/// the tabs go in the same one.
struct PlacesContent: View {
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?
    /// On an iPad the sidebar has them.
    var showsChips = true
    /// The one that is open beside the list, on an iPad.
    var selectedPlaceId: String?
    /// Of the collection that is open.
    var onSeeOnMap: () -> Void = {}
    let onOpen: (String) -> Void
    /// Grows with the text: with very large text there is one place in each row.
    @ScaledMetric(relativeTo: .subheadline) private var cardWidth: CGFloat = 156

    private var state: TripbookUiState { model.state }

    var body: some View {
        VStack(spacing: 12) {
            if showsChips { PlaceChips(model: model) }

            if state.library.places.isEmpty && state.isLoading {
                ProgressView()
                    .controlSize(.large)
                    .padding(.top, 80)
            } else if state.library.places.isEmpty, let error = state.error {
                LoadErrorView(message: error.localized) { model.viewModel.refresh() }
            } else {
                loaded
            }
        }
    }

    @ViewBuilder
    private var loaded: some View {
        if !state.attention.isEmpty {
            AttentionBanner(count: state.attention.count) { sheet = .attention }
        }
        if let open = state.openCollection {
            CollectionHeader(item: open, model: model, sheet: $sheet, onSeeOnMap: onSeeOnMap)
        }
        if !state.filter.isActive, let next = state.places.first(where: { !$0.place.isVisited && $0.cover != nil }) {
            NextAdventuresCard(item: next, plannedCount: Int(state.library.plannedCount), images: state.images) {
                model.viewModel.setStatus(status: .planned)
            }
            .padding(.horizontal, MistScheme.pad)
        }
        if state.places.isEmpty {
            empty
        } else {
            LazyVGrid(
                columns: [GridItem(.adaptive(minimum: min(cardWidth, 300)), spacing: MistScheme.tileGap)],
                spacing: MistScheme.tileGap
            ) {
                ForEach(state.places) { item in
                    PlaceCard(item: item, images: state.images, isSelected: item.id == selectedPlaceId) {
                        onOpen(item.id)
                    }
                }
            }
            .padding(.horizontal, MistScheme.pad)
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("tb_places")
        }
    }

    @ViewBuilder
    private var empty: some View {
        if state.library.places.isEmpty {
            AppEmptyStateView(
                icon: "suitcase.rolling",
                title: String(localized: "No places yet"),
                description: String(localized: "Save the places you want to go to, and mark them when you have been there."),
                actionTitle: String(localized: "New place")
            ) { sheet = .placeForm(nil) }
            .padding(.top, 40)
        } else if state.openCollection?.placeCount == 0 {
            AppEmptyStateView(
                icon: "folder",
                title: String(localized: "No places in this collection"),
                description: String(localized: "Open or create a place, and choose this collection when you edit it.")
            )
            .padding(.top, 40)
        } else {
            AppEmptyStateView(
                icon: "magnifyingglass",
                title: String(localized: "Nothing matches"),
                description: String(localized: "No place passes the search and the filters you have set."),
                actionTitle: String(localized: "Clear filters")
            ) { model.viewModel.clearFilter() }
            .padding(.top, 40)
        }
    }
}

private struct PlaceChips: View {
    @ObservedObject var model: TripbookViewModelWrapper

    var body: some View {
        let filter = model.state.filter
        let library = model.state.library
        FilterChipRow {
            FilterChip(
                text: String(localized: "All \(library.places.count)"),
                isSelected: filter.status == nil,
                size: .regular
            ) { model.viewModel.setStatus(status: nil) }
            .accessibilityIdentifier("tb_chip_all")
            FilterChip(
                text: String(localized: "Planned \(Int(library.plannedCount))"),
                isSelected: filter.status == .planned,
                size: .regular
            ) { model.viewModel.setStatus(status: filter.status == .planned ? nil : .planned) }
            .accessibilityIdentifier("tb_chip_planned")
            FilterChip(
                text: String(localized: "Visited \(Int(library.visitedCount))"),
                isSelected: filter.status == .visited,
                size: .regular
            ) { model.viewModel.setStatus(status: filter.status == .visited ? nil : .visited) }
            .accessibilityIdentifier("tb_chip_visited")
        }
    }
}

/// A row of chips that goes from side to side of the screen.
struct FilterChipRow<Content: View>: View {
    @ViewBuilder let content: () -> Content

    var body: some View {
        ScrollView(.horizontal) {
            HStack(spacing: 8) { content() }
                .padding(.horizontal, MistScheme.pad)
        }
        .scrollIndicators(.hidden)
    }
}

/// Nothing to show and why, with the way to try again.
struct LoadErrorView: View {
    let message: String
    let onRetry: () -> Void

    var body: some View {
        AppEmptyStateView(
            icon: "wifi.exclamationmark",
            title: message,
            description: "",
            actionTitle: String(localized: "Try again"),
            onAction: onRetry
        )
        .padding(.top, 40)
    }
}
