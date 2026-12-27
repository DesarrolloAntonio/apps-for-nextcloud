import SwiftUI
import ComposeApp

/// The name and the dates of a trip, new or not. The dates can be left out: then they are the ones of the photos.
struct TripFormSheet: View {
    @Environment(\.dismiss) private var dismiss
    /// The days its photos and its stops are of, to begin with them when choosing the dates.
    let days: ClosedRange<String>?
    /// It has been deleted somewhere else while the form was open.
    let isGone: Bool
    /// `nil` for a trip that is there already.
    var onImport: ((TripDraft, ImportStep) -> Void)?
    /// With what the form opened with, which is `nil` for a new trip.
    let onSave: (_ draft: TripDraft, _ before: TripDraft?) -> Void
    /// Kept from the start: with the sheet open, a sync can bring another trip from the server.
    @State private var before: TripDraft
    @State private var name: String
    @State private var start: String?
    @State private var end: String?
    @State private var isAskingToDiscard = false

    init(
        draft: TripDraft,
        days: ClosedRange<String>? = nil,
        isGone: Bool = false,
        onImport: ((TripDraft, ImportStep) -> Void)? = nil,
        onSave: @escaping (_ draft: TripDraft, _ before: TripDraft?) -> Void
    ) {
        self.days = days
        self.isGone = isGone
        self.onImport = onImport
        self.onSave = onSave
        _before = State(initialValue: draft)
        _name = State(initialValue: draft.name)
        _start = State(initialValue: draft.startDate)
        _end = State(initialValue: draft.endDate)
    }

    private var isNew: Bool { before.id == nil }
    private var written: TripDraft { TripDraft(id: before.id, name: name, startDate: start, endDate: end) }

    var body: some View {
        let tooLong = name.excess(over: TripbookLimits.shared.NAME)
        NavigationStack {
            ScrollView {
                VStack(spacing: 20) {
                    MistGroup(radius: MistScheme.photoCardRadius) {
                        FormRow("Name", tooLong: tooLong) {
                            FormField("Name", text: $name)
                                .accessibilityIdentifier("tb_trip_name")
                        }
                        DateRangeRows(start: $start, end: $end, days: days)
                    }
                    if let onImport {
                        VStack(spacing: 0) {
                            MistGroupLabel(String(localized: "Or start from your photos"))
                            ImportSources { onImport(written, $0) }
                        }
                        .disabled(tooLong != nil)
                    }
                }
                .padding(.top, 8)
                .padding(.bottom, 32)
            }
            .scrollDismissesKeyboard(.interactively)
            .safeAreaInset(edge: .top) { if isGone { DeletedElsewhereNotice() } }
            .background { MistBackground() }
            .navigationTitle(isNew ? "New trip" : "Edit trip")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                SheetCloseItem { if written != before { isAskingToDiscard = true } else { dismiss() } }
                SheetSaveItem(
                    label: isNew ? "Create" : "Save", isEnabled: !name.isBlank && tooLong == nil && !isGone,
                    identifier: "tb_trip_save"
                ) {
                    onSave(written, isNew ? nil : before)
                    dismiss()
                }
            }
        }
        .presentationDetents(isNew ? [.large] : [.medium, .large])
        .interactiveDismissDisabled(written != before)
        .discardConfirmation(isPresented: $isAskingToDiscard) { dismiss() }
    }
}

/// Two days, both included, or none. A single day is the same start and end.
struct DateRangeRows: View {
    @Binding var start: String?
    @Binding var end: String?
    /// What to begin with. Today, without it.
    var days: ClosedRange<String>?

    var body: some View {
        if start == nil && end == nil {
            Button {
                let today = TripDate.string(Date())
                start = days?.lowerBound ?? today
                end = days?.upperBound ?? today
            } label: {
                SwiftUI.Label("Choose the dates", systemImage: "calendar")
                    .font(.subheadline.weight(.semibold))
                    .frame(maxWidth: .infinity, minHeight: 50)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.borderless)
            .accessibilityIdentifier("tb_trip_dates")
        } else {
            FormRow("Starts") { picker("Starts", from) }
            FormRow("Ends") { picker("Ends", to, after: from.wrappedValue) }
            Button("Remove the dates") {
                start = nil
                end = nil
            }
            .buttonStyle(.borderless)
            .font(.subheadline.weight(.semibold))
            .frame(minHeight: 50)
        }
    }

    private var first: Date { TripDate.parse(start ?? end) ?? Date() }
    private var last: Date { max(TripDate.parse(end ?? start) ?? Date(), first) }

    private var from: Binding<Date> {
        Binding(get: { first }, set: { date in
            // The trip keeps its length: moving the start past the end would leave it with none.
            let length = last.timeIntervalSince(first)
            start = TripDate.string(date)
            end = TripDate.string(date.addingTimeInterval(length))
        })
    }

    private var to: Binding<Date> {
        Binding(get: { last }, set: { date in
            if start == nil { start = end }
            end = TripDate.string(date)
        })
    }

    @ViewBuilder
    private func picker(_ label: LocalizedStringKey, _ date: Binding<Date>, after: Date? = nil) -> some View {
        if let after {
            DatePicker(label, selection: date, in: after..., displayedComponents: .date).labelsHidden()
        } else {
            DatePicker(label, selection: date, displayedComponents: .date).labelsHidden()
        }
    }
}

/// A stop, new or not. One with photos is where and when they were taken: there it only has a name, a place and a note.
struct StopFormSheet: View {
    @Environment(\.dismiss) private var dismiss
    let trip: TripDetails
    let places: [PlaceItem]
    /// The stop or its trip has been deleted somewhere else while the form was open.
    let isGone: Bool
    /// With what the form opened with, which is `nil` for a new stop.
    let onSave: (_ draft: StopDraft, _ before: StopDraft?) -> Void
    /// Kept from the start, as in the form of a trip.
    @State private var before: StopDraft
    @State private var hasPhotos: Bool
    @State private var name: String
    @State private var date: String?
    @State private var placeId: String?
    @State private var note: String
    @State private var point: GeoPoint?
    @State private var isChoosingPlace = false
    @State private var isChoosingPoint = false
    @State private var isAskingToDiscard = false

    init(
        draft: StopDraft, trip: TripDetails, places: [PlaceItem], isGone: Bool,
        onSave: @escaping (_ draft: StopDraft, _ before: StopDraft?) -> Void
    ) {
        _before = State(initialValue: draft)
        _hasPhotos = State(initialValue: trip.stops.first { $0.id == draft.id }?.photos.isEmpty == false)
        self.trip = trip
        self.places = places
        self.isGone = isGone
        self.onSave = onSave
        _name = State(initialValue: draft.name)
        _date = State(initialValue: draft.date)
        _placeId = State(initialValue: draft.placeId)
        _note = State(initialValue: draft.note)
        _point = State(initialValue: .of(draft.latitude, draft.longitude))
    }

    private var place: PlaceItem? { places.first { $0.id == placeId } }
    /// Without anything it would not be a stop: the trip would not show it.
    private var hasSomething: Bool { !name.isBlank || place != nil || point != nil || hasPhotos }

    private var written: StopDraft {
        StopDraft(
            id: before.id, tripId: before.tripId, name: name, date: date, placeId: placeId,
            latitude: point.map { KotlinDouble(double: $0.latitude) },
            longitude: point.map { KotlinDouble(double: $0.longitude) },
            note: note
        )
    }

    var body: some View {
        let tooLongName = name.excess(over: TripbookLimits.shared.NAME)
        let tooLongNote = note.excess(over: TripbookLimits.shared.TEXT)
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    MistGroup(radius: MistScheme.photoCardRadius) {
                        FormRow("Name", tooLong: tooLongName) {
                            FormField("Name", text: $name)
                                .accessibilityIdentifier("tb_stop_name")
                        }
                        placeRow
                        // Where it is comes from the place when it has one.
                        if !hasPhotos && place?.place.hasPosition != true {
                            PointField(point: point, name: name, style: .general) {
                                isChoosingPoint = true
                            } onRemove: { point = nil }
                                .padding(.top, 6)
                        }
                    }
                    if !hasPhotos { days }
                    MistGroup(radius: MistScheme.photoCardRadius) {
                        FormTextArea(text: $note, tooLong: tooLongNote, identifier: "tb_stop_note")
                    }
                }
                .padding(.top, 8)
                .padding(.bottom, 32)
            }
            .scrollDismissesKeyboard(.interactively)
            .safeAreaInset(edge: .top) { if isGone { DeletedElsewhereNotice() } }
            .background { MistBackground() }
            .navigationTitle(before.id == nil ? "New stop" : "Edit stop")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                SheetCloseItem { if written != before { isAskingToDiscard = true } else { dismiss() } }
                SheetSaveItem(
                    label: "Save", isEnabled: hasSomething && tooLongName == nil && tooLongNote == nil && !isGone,
                    identifier: "tb_stop_save"
                ) {
                    onSave(written, before.id == nil ? nil : before)
                    dismiss()
                }
            }
        }
        .interactiveDismissDisabled(written != before)
        .discardConfirmation(isPresented: $isAskingToDiscard) { dismiss() }
        .sheet(isPresented: $isChoosingPlace) { PlaceChooserSheet(places: places) { placeId = $0 } }
        .sheet(isPresented: $isChoosingPoint) {
            let stops = trip.stops.compactMap(\.position)
            LocationPicker(
                initial: point, nearby: stops.isEmpty ? places.compactMap(\.place.point) : stops, style: .general
            ) { point = $0 }
        }
    }

    private var placeRow: some View {
        FormRow("Place", isLast: true) {
            Button { isChoosingPlace = true } label: {
                Text(place?.place.name ?? String(localized: "Choose one of your places"))
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.borderless)
            .accessibilityIdentifier("tb_stop_place")
            if place != nil {
                Button { placeId = nil } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary) }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Remove the place")
            }
        }
    }

    @ViewBuilder
    private var days: some View {
        let dated = trip.days.filter { $0.date != nil }
        if !dated.isEmpty {
            FilterChipRow {
                ForEach(dated) { day in
                    let isOn = day.date == date
                    FilterChip(
                        text: String(localized: "Day \(Int(day.number)) · \(day.shortText)"), isSelected: isOn,
                        size: .regular
                    ) { date = isOn ? nil : day.date }
                }
            }
        }
    }
}

/// The places of the user, to say that a stop was at one of them.
private struct PlaceChooserSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    let places: [PlaceItem]
    let onChoose: (String) -> Void
    @State private var query = ""

    var body: some View {
        let s = MistScheme.current(colorScheme)
        NavigationStack {
            List(KoinIOSHelperKt.koinHelper.placesMatching(places: places, query: query)) { item in
                Button {
                    onChoose(item.id)
                    dismiss()
                } label: {
                    HStack(spacing: 12) {
                        CategoryMark(style: item.category.style)
                        VStack(alignment: .leading, spacing: 0) {
                            Text(item.place.name).foregroundStyle(s.label)
                            Text(item.place.whereText ?? item.category.name)
                                .font(.footnote)
                                .foregroundStyle(s.secondary)
                        }
                    }
                }
                .accessibilityIdentifier("tb_choose_\(item.id)")
            }
            .mistList()
            .searchable(text: $query, prompt: "Search places")
            .navigationTitle("Places")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
        }
    }
}
