import SwiftUI
import ComposeApp

/// A trip. On an iPhone the map goes at the top and leaves with the list; with `isWide` it stays beside it, with the
/// notes of the trip under it. While it is in view its way by road is kept up to date.
struct TripDetailView: View {
    @Environment(\.colorScheme) private var colorScheme
    let trip: TripDetails
    @ObservedObject var model: TripbookViewModelWrapper
    @Binding var sheet: TripbookSheet?
    var isWide = false
    let onOpenPlace: (String) -> Void
    let onClose: () -> Void

    @State private var selectedDay: Int?
    @State private var deletedStop: TripStop?
    @State private var isDeleting = false
    @State private var isMapOpen = false
    @State private var isImportingGpx = false
    @State private var isMapGone = false
    @State private var areChipsGone = false
    /// What the bar covers of the list, which goes under it. Nothing with the map beside: there it starts below.
    @State private var barHeight: CGFloat = 0

    private static let mapHeight: CGFloat = 320

    private var id: String { trip.trip.id }
    private var images: ImageAccess? { model.state.images }

    /// The day that was chosen can go away: its only stop has been moved.
    private var day: Int? {
        selectedDay.flatMap { chosen in trip.days.contains { $0.number == chosen } ? chosen : nil }
    }

    var body: some View {
        content
            .navigationTitle(isMapGone && !isWide ? trip.trip.name : "")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbar }
            .gpxFiles(isImporting: $isImportingGpx, tripId: id, model: model)
            .onAppear { model.viewModel.tripOpened(tripId: id) }
            .onDisappear { model.viewModel.tripClosed(tripId: id) }
            .fullScreenCover(isPresented: $isMapOpen) { FullTripMap(trip: trip, images: images, day: day) }
            .deleteConfirmation(
                deletedStop.map { String(localized: "Delete “\($0.title)”?") } ?? "", item: $deletedStop,
                identifier: "tb_stop_delete_confirm"
            ) { _ in
                String(localized: "Its photos stay in the trip, without a stop.")
            } onDelete: { model.viewModel.deleteStop(stopId: $0.id) }
            .alert(String(localized: "Delete “\(trip.trip.name)”?"), isPresented: $isDeleting) {
                Button("Cancel", role: .cancel) { }
                Button("Delete", role: .destructive) {
                    model.viewModel.deleteTrip(tripId: id)
                    onClose()
                }
                .accessibilityIdentifier("tb_trip_delete_confirm")
            } message: {
                Text("The trip, its stops and its notes will be deleted from your Nextcloud too. The photos stay in your files.")
            }
    }

    /// The same itinerary with the map beside it and without: turning an iPad does not start the trip again.
    private var content: some View {
        HStack(alignment: .top, spacing: 0) {
            itinerary
                .frame(maxWidth: .infinity)
            if isWide {
                VStack(spacing: 16) {
                    TripMap(
                        trip: trip, images: images, day: day,
                        padding: MapPadding(left: 48, top: 76, right: 48, bottom: 40)
                    )
                    .overlay(alignment: .bottomLeading) { MapCredit().padding(12) }
                    .clipShape(RoundedRectangle(cornerRadius: MistScheme.cardRadius, style: .continuous))
                    ScrollView { notes }
                        .scrollBounceBehavior(.basedOnSize)
                        .scrollIndicators(.hidden)
                        .scrollClipDisabled()
                        .frame(maxHeight: 320)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(.trailing, MistScheme.pad)
                .padding(.bottom, MistScheme.pad)
                .frame(maxWidth: .infinity)
                // Nothing is written in here: with the keyboard of an editor the map would shrink behind it.
                .ignoresSafeArea(.keyboard, edges: .bottom)
            }
        }
    }

    // MARK: - Itinerary

    private var itinerary: some View {
        ScrollViewReader { scroll in
            ScrollView {
                VStack(spacing: 14) {
                    if !isWide { mapHeader }
                    title
                    figures
                    if trip.days.count > 1 {
                        DayChips(days: trip.days, selected: $selectedDay, isBesideMap: isWide)
                            .id("days")
                            .onGeometryChange(for: Bool.self) { [barHeight] in
                                $0.frame(in: .scrollView).minY < barHeight
                            } action: { areChipsGone = $0 }
                    }
                    if !isWide && day == nil { notes.padding(.horizontal, MistScheme.pad) }
                    if trip.days.isEmpty { empty }
                    LazyVStack(spacing: 12) {
                        ForEach(trip.days.filter { day == nil || Int($0.number) == day }) { section($0) }
                    }
                    .padding(.horizontal, MistScheme.pad)
                }
                .padding(.bottom, 40)
            }
            .scrollIndicators(.hidden)
            .ignoresSafeArea(edges: isWide ? [] : .top)
            // On an iPad the default one cuts the map with a line.
            .scrollEdgeEffectStyle(.soft, for: .top)
            .overlay(alignment: .top) {
                // The chips of the list have gone under the bar: these ones stay.
                if areChipsGone && trip.days.count > 1 {
                    DayChips(days: trip.days, selected: $selectedDay, isBesideMap: isWide)
                        .padding(.vertical, 6)
                        .background { MistBarBackground().ignoresSafeArea(edges: .top) }
                        .transition(.opacity)
                }
            }
            .animation(.easeOut(duration: 0.15), value: areChipsGone)
            .onChange(of: selectedDay) {
                // Its first stop at the top, or the list would stay in the middle of another day.
                if areChipsGone { scroll.scrollTo("days", anchor: UnitPoint(x: 0, y: isWide ? 0 : 0.12)) }
            }
        }
        .background { if !isWide { MistScheme.current(colorScheme).canvas.ignoresSafeArea() } }
        .onGeometryChange(for: CGFloat.self) { [isWide] in
            isWide ? 0 : $0.safeAreaInsets.top
        } action: { barHeight = $0 }
        .accessibilityIdentifier("tb_trip")
    }

    private var mapHeader: some View {
        let s = MistScheme.current(colorScheme)
        return TripMap(
            trip: trip,
            images: images,
            day: day,
            // The buttons are at the top, and the credit and the title at the bottom.
            padding: MapPadding(left: 48, top: 160, right: 48, bottom: 64),
            isInteractive: false,
            onTap: { isMapOpen = true }
        )
        .overlay(alignment: .bottom) {
            LinearGradient(colors: [s.canvas.opacity(0), s.canvas], startPoint: .top, endPoint: .bottom)
                .frame(height: 60)
                .allowsHitTesting(false)
        }
        .overlay(alignment: .bottomLeading) { MapCredit().padding(.leading, 14).padding(.bottom, 26) }
        .frame(height: Self.mapHeight)
        .padding(.bottom, -26)
        // Until then the name of the trip is still in view, right under the map.
        .onGeometryChange(for: Bool.self) { [barHeight] in
            $0.frame(in: .scrollView).maxY < barHeight
        } action: { isMapGone = $0 }
    }

    private var title: some View {
        let s = MistScheme.current(colorScheme)
        return VStack(alignment: .leading, spacing: 0) {
            Text(trip.trip.name)
                .font(.title.bold())
                .foregroundStyle(s.label)
                .accessibilityAddTraits(.isHeader)
            if let dates = TripDate.rangeText(trip.firstDate, trip.lastDate) {
                Text(dates).font(.subheadline).foregroundStyle(s.secondary)
            }
            if let download = model.state.downloads[id] { DownloadLine(download: download).padding(.top, 8) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 20)
    }

    @ViewBuilder
    private var figures: some View {
        let s = MistScheme.current(colorScheme)
        let figures = trip.figures.texts
        if !figures.isEmpty {
            HStack(spacing: 4) {
                ForEach(figures) { figure in
                    VStack(spacing: 0) {
                        Text(figure.value)
                            .font(.title3.bold())
                            .foregroundStyle(s.label)
                            .lineLimit(1)
                            .minimumScaleFactor(0.7)
                        Text(figure.unit).font(.caption).foregroundStyle(s.secondary)
                    }
                    .frame(maxWidth: .infinity)
                    .accessibilityElement(children: .combine)
                }
            }
            // Four in a row: from here on, larger words would be cut.
            .dynamicTypeSize(...DynamicTypeSize.accessibility1)
            .padding(.vertical, 11)
            .padding(.horizontal, 6)
            .mistCard(radius: MistScheme.smallRadius)
            .padding(.horizontal, MistScheme.pad)
        }
    }

    private var notes: some View {
        NotesCard(
            text: trip.trip.notes ?? "",
            emptyText: String(localized: "Tap the pencil to write what you want to remember of this trip."),
            onEdit: { sheet = .tripNotes(id) },
            onToggleTask: { model.viewModel.setTripNotes(tripId: id, notes: $0, before: trip.trip.notes ?? "") }
        )
    }

    private var empty: some View {
        AppEmptyStateView(
            icon: "point.topleft.down.to.point.bottomright.curvepath",
            title: String(localized: "An empty trip"),
            description: String(localized: "Set its dates or add the first stop."),
            actionTitle: String(localized: "Add stop")
        ) { sheet = .stop(.empty(tripId: id)) }
    }

    // MARK: - Days

    @ViewBuilder
    private func section(_ day: TripDay) -> some View {
        let number = Int(day.number)
        DayHeader(
            day: day,
            onAddStop: { sheet = .stop(.empty(tripId: id, date: day.date)) },
            onEditNote: day.date.map { date in { sheet = .dayNote(tripId: id, date: date) } }
        )
        .padding(.top, 4)
        ForEach(Array(day.stops.enumerated()), id: \.element.id) { index, stop in
            VStack(spacing: 0) {
                StopCard(
                    stop: stop,
                    day: number,
                    images: images,
                    onPhoto: { open($0, among: stop.photos) },
                    onOpenPlace: onOpenPlace,
                    onAnswer: { yes in
                        guard let place = stop.suggestedPlace else { return }
                        model.viewModel.answerSuggestion(stopId: stop.id, placeId: place.id, wasThere: yes)
                    },
                    entries: { entries(for: stop, at: index, in: day) }
                )
                if let leg = trip.legs.first(where: { $0.fromStopId == stop.id }), LegRow.isShown(leg) {
                    LegRow(leg: leg, isToNextDay: index == day.stops.count - 1)
                }
            }
        }
        if !day.loosePhotos.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                Text("Photos without a stop")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
                PhotoRow(photos: day.loosePhotos, images: images, name: trip.trip.name) {
                    open($0, among: day.loosePhotos)
                }
            }
            .padding(14)
        }
    }

    private func open(_ photo: TripPhoto, among group: [TripPhoto]) {
        sheet = .tripPhotos(tripId: id, photoId: photo.id, among: group.map(\.id))
    }

    @ViewBuilder
    private func entries(for stop: TripStop, at index: Int, in day: TripDay) -> some View {
        Button { sheet = .stop(StopDraft(stop)) } label: { SwiftUI.Label("Edit", systemImage: "pencil") }
            .accessibilityIdentifier("tb_stop_edit")
        if index > 0 {
            Button { move(index, by: -1, in: day) } label: { SwiftUI.Label("Move earlier", systemImage: "arrow.up") }
        }
        if index < day.stops.count - 1 {
            Button { move(index, by: 1, in: day) } label: { SwiftUI.Label("Move later", systemImage: "arrow.down") }
        }
        if !stop.stop.isConfirmed {
            Button { sheet = .placeFromStop(stop.id) } label: {
                SwiftUI.Label("Save as place", systemImage: "mappin.and.ellipse")
            }
            .accessibilityIdentifier("tb_stop_save_as_place")
        }
        // What was said of its place is taken back: that it was there, or that it was not.
        if stop.stop.match != nil {
            Button { model.viewModel.forgetStopPlace(stopId: stop.id) } label: {
                if stop.stop.isConfirmed {
                    SwiftUI.Label("Unlink from the place", systemImage: "mappin.slash")
                } else {
                    SwiftUI.Label("Suggest a place again", systemImage: "questionmark.circle")
                }
            }
            .accessibilityIdentifier("tb_stop_forget_place")
        }
        if let position = trip.stops.firstIndex(where: { $0.id == stop.id }) {
            if position > 0 {
                Button { model.viewModel.mergeStops(stopId: stop.id, intoId: trip.stops[position - 1].id) } label: {
                    SwiftUI.Label("Join with the previous stop", systemImage: "arrow.triangle.merge")
                }
            }
            if position < trip.stops.count - 1 {
                Button { model.viewModel.mergeStops(stopId: trip.stops[position + 1].id, intoId: stop.id) } label: {
                    SwiftUI.Label("Join with the next stop", systemImage: "arrow.triangle.merge")
                }
            }
        }
        Button(role: .destructive) { deletedStop = stop } label: { SwiftUI.Label("Delete stop", systemImage: "trash") }
            .accessibilityIdentifier("tb_stop_delete")
    }

    private func move(_ index: Int, by step: Int, in day: TripDay) {
        var order = day.stops.map(\.id)
        order.swapAt(index, index + step)
        model.viewModel.orderStops(stopIds: order)
    }

    // MARK: - Bar

    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            Button { sheet = .share(id) } label: { Image(systemName: "square.and.arrow.up") }
                .accessibilityLabel("Share trip")
                .accessibilityIdentifier("tb_trip_share")
            Menu { menu } label: { Image(systemName: "ellipsis") }
                .accessibilityLabel("More options")
                .accessibilityIdentifier("tb_trip_menu")
        }
    }

    @ViewBuilder
    private var menu: some View {
        let download = model.state.downloads[id]
        Button { sheet = .tripForm(id) } label: { SwiftUI.Label("Name and dates", systemImage: "pencil") }
            .accessibilityIdentifier("tb_trip_edit")
        Button { sheet = .importPhotos(id) } label: { SwiftUI.Label("Add photos", systemImage: "photo.badge.plus") }
            .accessibilityIdentifier("tb_trip_import")
        if trip.trip.source != nil {
            Button { model.viewModel.addNewPhotos(tripId: id) } label: {
                SwiftUI.Label("Add new photos", systemImage: "photo.stack")
            }
            .accessibilityIdentifier("tb_trip_new_photos")
        }
        if trip.figures.photos > 0 || !trip.hiddenPhotos.isEmpty {
            Button { model.viewModel.rereadPhotos(tripId: id) } label: {
                SwiftUI.Label("Read the photos again", systemImage: "arrow.clockwise")
            }
            .accessibilityIdentifier("tb_trip_reread_photos")
        }
        Button { isImportingGpx = true } label: { SwiftUI.Label("Import GPX", systemImage: "square.and.arrow.down") }
            .accessibilityIdentifier("tb_trip_import_gpx")
        if trip.stops.contains(where: { $0.position != nil }) {
            Button { model.viewModel.exportGpx(tripId: id) } label: {
                SwiftUI.Label("Export GPX", systemImage: "square.and.arrow.up.on.square")
            }
            .accessibilityIdentifier("tb_trip_export_gpx")
        }
        if trip.trip.coverPhotoId != nil {
            Button { model.viewModel.setTripCover(tripId: id, photoId: nil) } label: {
                SwiftUI.Label("Automatic cover", systemImage: "wand.and.stars")
            }
            .accessibilityIdentifier("tb_trip_automatic_cover")
        }
        if download == nil || download?.status == .incomplete {
            Button { model.viewModel.downloadTrip(tripId: id) } label: {
                SwiftUI.Label("Keep on this device", systemImage: "arrow.down.circle")
            }
            .accessibilityIdentifier("tb_trip_download")
        }
        if download != nil {
            Button { model.viewModel.removeDownload(tripId: id) } label: {
                SwiftUI.Label("Remove from this device", systemImage: "xmark.circle")
            }
            .accessibilityIdentifier("tb_trip_remove_download")
        }
        if !trip.hiddenPhotos.isEmpty {
            Button { sheet = .hiddenPhotos(id) } label: {
                SwiftUI.Label("Hidden photos", systemImage: "eye")
                Text(verbatim: "\(trip.hiddenPhotos.count)")
            }
        }
        Button(role: .destructive) { isDeleting = true } label: { SwiftUI.Label("Delete trip", systemImage: "trash") }
            .accessibilityIdentifier("tb_trip_delete")
    }
}

/// That the trip is on the device, or how much of it.
private struct DownloadLine: View {
    let download: TripDownload

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            SwiftUI.Label(text, systemImage: icon)
                .font(.subheadline)
                .foregroundStyle(.tint)
            if download.status == .downloading {
                ProgressView(value: Double(min(max(download.progress, 0), 1)))
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("tb_download_\(download.status.name.lowercased())")
    }

    private var icon: String {
        switch download.status {
        case .ready: return "checkmark.circle.fill"
        case .incomplete: return "arrow.down.circle.dotted"
        default: return "arrow.down.circle"
        }
    }

    private var text: String {
        switch download.status {
        case .ready: return String(localized: "On this device · \(download.bytes.formatted(.byteCount(style: .file)))")
        case .incomplete: return String(localized: "Not downloaded whole")
        default: return String(localized: "Downloading… \(Int(download.progress * 100))%")
        }
    }
}

private struct FullTripMap: View {
    @Environment(\.dismiss) private var dismiss
    let trip: TripDetails
    let images: ImageAccess?
    @State var day: Int?
    /// Down to where the title and the days go, over the map.
    @State private var titleHeight: CGFloat = 116
    @State private var daysHeight: CGFloat = 0

    /// The highest stop has its photo above it, and that has to be below the bars too.
    private var padding: MapPadding {
        MapPadding(left: 56, top: Double(titleHeight + daysHeight + StopPin.size.height + 4), right: 56, bottom: 72)
    }

    var body: some View {
        NavigationStack {
            TripMap(trip: trip, images: images, day: day, padding: padding)
                .ignoresSafeArea()
                .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.top } action: { titleHeight = $0 }
                .overlay(alignment: .top) {
                    if trip.days.count > 1 {
                        DayChips(days: trip.days, selected: $day)
                            .padding(.vertical, 6)
                            .background { MistBarBackground().ignoresSafeArea(edges: .top) }
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { daysHeight = $0 }
                    }
                }
                .overlay(alignment: .bottom) { MapCredit().padding(.bottom, 8) }
                .navigationTitle(trip.trip.name)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar { SheetCloseItem { dismiss() } }
        }
    }
}
