import SwiftUI
import ComposeApp

/// The form of a place, new or not.
struct PlaceFormSheet: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var model: TripbookViewModelWrapper
    private let placeId: String?
    @StateObject private var form: PlaceFormModel
    @State private var isAskingToDiscard = false
    @State private var isChoosingPoint = false
    @State private var isMakingCollection = false
    @State private var isChoosingCollections = false
    @State private var editedCategory: PlaceCategory?
    @FocusState private var isWritingLocation: Bool

    /// - Parameter initial: what a new one starts with.
    init(placeId: String?, initial: PlaceDraft? = nil, model: TripbookViewModelWrapper) {
        self.model = model
        self.placeId = placeId
        _form = StateObject(wrappedValue: PlaceFormModel(placeId: placeId, initial: initial ?? .empty()))
    }

    private var state: PlaceFormUiState { form.state }
    private var isGone: Bool { placeId.map(model.isPlaceGone) ?? false }

    // The server refuses what is longer, and without a connection it would only be known hours later.
    private var tooLongName: String? { form.draft.name.excess(over: TripbookLimits.shared.NAME) }
    private var tooLongLocation: String? { form.draft.locationText.excess(over: TripbookLimits.shared.NAME) }
    private var tooLongNotes: String? { form.draft.description_.excess(over: TripbookLimits.shared.TEXT) }

    private var canSave: Bool {
        state.canSave && !isGone
            && tooLongName == nil && tooLongLocation == nil && tooLongNotes == nil
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    if state.isReady { fields } else { ProgressView().padding(.top, 80) }
                }
                .padding(.top, 8)
                .padding(.bottom, 40)
                .frame(maxWidth: 640)
                .frame(maxWidth: .infinity)
            }
            .scrollDismissesKeyboard(.interactively)
            .safeAreaInset(edge: .top, spacing: 0) {
                VStack(spacing: 0) {
                    if isGone { DeletedElsewhereNotice() }
                    // Not in the form, which can be anywhere when they touch "Save".
                    if let error = state.error { FormErrorNotice(text: error.localized) }
                }
            }
            .background { MistBackground() }
            .navigationTitle(state.isNew ? "New place" : "Edit place")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                SheetCloseItem { if form.hasChanges { isAskingToDiscard = true } else { dismiss() } }
                SheetSaveItem(label: "Save", isEnabled: canSave, identifier: "tb_place_save") {
                    form.viewModel.save()
                }
            }
        }
        // The server is asked for minutes, and nobody is waiting for the answer any more.
        .onDisappear { form.viewModel.stopFillingIn() }
        .interactiveDismissDisabled(form.hasChanges)
        .discardConfirmation(isPresented: $isAskingToDiscard) { dismiss() }
        .onChange(of: state.savedId) { _, id in
            guard let id else { return }
            model.viewModel.placeSaved(placeId: id, photos: state.photosToImport, fromStopId: state.original.fromStopId)
            dismiss()
        }
        .sheet(isPresented: $isChoosingPoint) {
            LocationPicker(
                initial: form.draft.point,
                nearby: model.state.library.places.compactMap(\.place.point),
                style: form.look.style
            ) { form.draft = form.draft.with(point: .some($0)) }
        }
        .sheet(isPresented: Binding(
            get: { state.locations != nil }, set: { if !$0 { form.viewModel.closeLocations() } }
        )) {
            LocationsSheet(locations: state.locations ?? []) { form.viewModel.chooseLocation(location: $0) }
        }
        .sheet(isPresented: $isChoosingCollections) {
            CollectionPicker(
                collections: state.collections, chosen: form.draft.collectionIds,
                onToggle: { form.viewModel.toggleCollection(collectionId: $0) },
                onNew: { form.viewModel.createCollection(collection: $0) }
            )
        }
        .sheet(isPresented: $isMakingCollection) {
            CollectionSheet(collection: CollectionSheet.new) { collection, _ in
                form.viewModel.createCollection(collection: collection)
            }
        }
        .sheet(item: $editedCategory) { category in
            CategorySheet(
                category: category,
                onSave: { form.viewModel.saveCategory(category: $0, before: $1) },
                onDelete: { form.viewModel.deleteCategory(categoryId: category.id) }
            )
        }
    }

    /// Edits one field of the draft.
    private func bind(
        _ get: @escaping (PlaceDraft) -> String, _ set: @escaping (PlaceDraft, String) -> PlaceDraft
    ) -> Binding<String> {
        Binding(get: { get(form.draft) }, set: { form.draft = set(form.draft, $0) })
    }

    @ViewBuilder
    private var fields: some View {
        if state.isNew { FillInCard(form: form, name: name) }
        if !state.duplicates.isEmpty {
            Text("You may already have it: \(state.duplicates.prefix(3).map(\.place.name).joined(separator: ", "))")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, MistScheme.pad + 4)
                .accessibilityIdentifier("tb_place_duplicates")
        }
        MistGroup(radius: MistScheme.photoCardRadius) {
            if !state.isNew {
                FormRow("Name", tooLong: tooLongName) {
                    FormField("Name", text: name).accessibilityIdentifier("tb_place_name")
                }
            }
            location
        }
        CategoryChoice(form: form, editedCategory: $editedCategory)
        MistSegmented(
            items: PlaceStatus.entries,
            selection: Binding(get: { form.draft.status }, set: { form.draft = form.draft.with(status: $0) }),
            title: { $0 == .visited ? String(localized: "Visited") : String(localized: "Planned") },
            identifier: { "tb_status_\($0.name.lowercased())" }
        )
        .padding(.horizontal, MistScheme.pad)
        if !state.suggestions.isEmpty { SuggestedPhotos(form: form) }
        MistGroup(radius: MistScheme.photoCardRadius) {
            MistRow(title: String(localized: "Your rating"), systemImage: "star.fill", accent: .gold, isLast: true) {
                RatingInput(rating: form.draft.rating?.intValue ?? 0) { star in
                    form.draft = form.draft.with(rating: .some(star == form.draft.rating?.intValue ? nil : star))
                }
                .padding(.trailing, -6)
            }
        }
        MistGroup(radius: MistScheme.photoCardRadius) {
            FormTextArea(
                placeholder: String(localized: "Opening hours, what to see, where to park…"),
                text: bind({ $0.description_ }, { $0.with(description: $1) }),
                tooLong: tooLongNotes,
                identifier: "tb_place_description"
            )
            FormSeparator()
            FormRow("Link", isLast: true) {
                FormField("Link", text: bind({ $0.link }, { $0.with(link: $1) }), example: "https://example.com")
                    .keyboardType(.URL)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .accessibilityIdentifier("tb_place_link")
            }
        }
        TagsField(form: form)
        collections
    }

    private var name: Binding<String> { bind({ $0.name }, { $0.with(name: $1) }) }

    // MARK: - Where it is

    @ViewBuilder
    private var location: some View {
        FormRow("Location", isLast: true, tooLong: tooLongLocation) {
            FormField("Location", text: bind({ $0.locationText }, { $0.with(locationText: $1) }))
                .focused($isWritingLocation)
                .submitLabel(.search)
                .onSubmit { form.viewModel.findLocations() }
                .accessibilityIdentifier("tb_place_location")
            if state.isFindingLocations {
                ProgressView()
            } else if !form.draft.locationText.isBlank {
                Button {
                    // Or the keyboard is back over the map when the list of addresses closes.
                    isWritingLocation = false
                    form.viewModel.findLocations()
                } label: {
                    Image(systemName: "magnifyingglass")
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                // It has the size of a finger without making the row taller.
                .padding(.trailing, -12)
                .padding(.vertical, -11)
                .accessibilityLabel("Look for the address")
                .accessibilityIdentifier("tb_find_location")
            }
        }
        PointField(
            point: form.draft.point, name: form.draft.name, style: form.look.style,
            isVisited: form.draft.status == .visited
        ) {
            isChoosingPoint = true
        } onRemove: {
            form.draft = form.draft.with(point: .some(nil))
        }
    }

    // MARK: - Collections

    private var collections: some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Collections"))
            FlowLayout {
                // Only the ones it is in: all of them can be a hundred.
                ForEach(state.collections.filter { form.draft.collectionIds.contains($0.id) }) { item in
                    FilterChip(
                        text: item.collection.name,
                        isSelected: true,
                        systemImage: "folder",
                        size: .regular
                    ) { form.viewModel.toggleCollection(collectionId: item.id) }
                }
                FilterChip(
                    text: state.collections.isEmpty
                        ? String(localized: "New collection") : String(localized: "Choose collections"),
                    isSelected: false, systemImage: "plus", size: .regular
                ) {
                    if state.collections.isEmpty { isMakingCollection = true } else { isChoosingCollections = true }
                }
                .accessibilityIdentifier("tb_choose_collections")
            }
            .padding(.horizontal, MistScheme.pad)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

// MARK: - Pieces of a form

/// A field of a form in a `MistGroup`, with what it is on its left.
struct FormRow<Content: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    let label: LocalizedStringKey
    var isLast = false
    /// How long the text is, when it is longer than it can be.
    var tooLong: String?
    @ViewBuilder let content: () -> Content

    init(
        _ label: LocalizedStringKey, isLast: Bool = false, tooLong: String? = nil,
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.label = label
        self.isLast = isLast
        self.tooLong = tooLong
        self.content = content
    }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 12) {
            Text(label)
                .foregroundStyle(s.secondary)
                .frame(minWidth: 82, alignment: .leading)
                .fixedSize(horizontal: true, vertical: false)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 12) { content() }
                TooLongNotice(excess: tooLong)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .font(.callout)
        .padding(.vertical, 13)
        .padding(.horizontal, 18)
        .frame(minHeight: 50)
        .overlay(alignment: .bottom) {
            if !isLast { FormSeparator() }
        }
    }
}

/// The text of a `FormRow`. Its name is on its left already, so it is only said by VoiceOver.
struct FormField: View {
    let label: LocalizedStringKey
    @Binding var text: String
    var example = ""

    init(_ label: LocalizedStringKey, text: Binding<String>, example: String = "") {
        self.label = label
        _text = text
        self.example = example
    }

    var body: some View {
        TextField(label, text: $text, prompt: Text(verbatim: example)).accessibilityLabel(label)
    }
}

struct FormSeparator: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Rectangle()
            .fill(MistScheme.current(colorScheme).separator)
            .frame(height: 0.5)
            .padding(.leading, 18)
    }
}

/// The notes of something, which take the whole width of the group.
struct FormTextArea: View {
    @Environment(\.colorScheme) private var colorScheme
    var placeholder: String = ""
    @Binding var text: String
    /// How long the text is, when it is longer than it can be.
    var tooLong: String?
    let identifier: String

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(TripbookText.notes)
                .foregroundStyle(MistScheme.current(colorScheme).secondary)
                .accessibilityHidden(true)
            TextField(TripbookText.notes, text: $text, prompt: Text(verbatim: placeholder), axis: .vertical)
                .lineLimit(3...12)
                .accessibilityLabel(TripbookText.notes)
                .accessibilityIdentifier(identifier)
            TooLongNotice(excess: tooLong)
        }
        .font(.callout)
        .padding(.vertical, 13)
        .padding(.horizontal, 18)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Where something is, on a small map, or the way to say it.
struct PointField: View {
    let point: GeoPoint?
    let name: String
    let style: CategoryStyle
    var isVisited = false
    let onChoose: () -> Void
    let onRemove: () -> Void

    var body: some View {
        Group {
            if let point {
                PlaceMiniMap(
                    point: point, name: name, style: style, isVisited: isVisited,
                    tapLabel: String(localized: "Choose on the map"), onTap: onChoose
                )
                .frame(height: 124)
                .overlay(alignment: .topTrailing) {
                    Button(action: onRemove) {
                        Image(systemName: "xmark")
                            .font(.footnote.weight(.bold))
                            .frame(width: 32, height: 32)
                            .contentShape(Circle())
                    }
                    .buttonStyle(.plain)
                    .glassEffect(.regular.interactive(), in: .circle)
                    .padding(8)
                    .accessibilityLabel("Remove from the map")
                }
                .padding([.horizontal, .bottom], 6)
            } else {
                Button(action: onChoose) {
                    SwiftUI.Label("Choose on the map", systemImage: "mappin.and.ellipse")
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity)
                        .frame(minHeight: 44)
                }
                .buttonStyle(.borderless)
                .padding(.bottom, 6)
            }
        }
        .accessibilityIdentifier("tb_place_point")
    }
}

private struct CategoryChoice: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var form: PlaceFormModel
    @Binding var editedCategory: PlaceCategory?
    /// It grows with the text, or the names would be cut in the middle of a word.
    @ScaledMetric(relativeTo: .caption) private var optionWidth: CGFloat = 68

    var body: some View {
        let selected = form.look
        MistGroup(radius: MistScheme.photoCardRadius) {
            ScrollView(.horizontal) {
                HStack(alignment: .top, spacing: 0) {
                    ForEach(form.looks) { look in
                        option(look.name, isOn: look.key == selected.key) {
                            CategoryMark(style: look.style, size: 38)
                        } action: {
                            form.draft = form.draft.with(category: look.key)
                        }
                        .accessibilityIdentifier("tb_category_\(look.key)")
                    }
                    option(String(localized: "New category"), isOn: false) {
                        Image(systemName: "plus").font(.title3).frame(width: 38, height: 38)
                    } action: {
                        editedCategory = CategorySheet.new
                    }
                    .accessibilityIdentifier("tb_category_new")
                }
                .padding(6)
            }
            .scrollIndicators(.hidden)
            if let own = selected.custom {
                Button("Edit category") { editedCategory = own }
                    .buttonStyle(.borderless)
                    .font(.subheadline.weight(.semibold))
                    .padding(.bottom, 12)
            }
        }
    }

    private func option<Mark: View>(
        _ name: String, isOn: Bool, @ViewBuilder mark: () -> Mark, action: @escaping () -> Void
    ) -> some View {
        let s = MistScheme.current(colorScheme)
        return Button(action: action) {
            VStack(spacing: 4) {
                mark()
                Text(name)
                    .font(.caption)
                    .fontWeight(isOn ? .semibold : .medium)
                    .foregroundStyle(s.label)
                    .lineLimit(2)
                    .multilineTextAlignment(.center)
            }
            .frame(width: optionWidth)
            .padding(.vertical, 8)
            .background {
                RoundedRectangle(cornerRadius: MistScheme.photoRadius, style: .continuous)
                    .fill(isOn ? s.solidSurface : .clear)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(isOn ? .isSelected : [])
    }
}

private struct TagsField: View {
    private static let maxSuggestions = 8

    @ObservedObject var form: PlaceFormModel

    private var suggestions: [String] {
        let used = Set(form.draft.tags.map { $0.lowercased() })
        let query = form.tagText.trimmingCharacters(in: .whitespaces)
        return Array(
            form.state.knownTags
                .filter { !used.contains($0.lowercased()) }
                .filter { query.isEmpty || $0.localizedCaseInsensitiveContains(query) }
                .prefix(Self.maxSuggestions)
        )
    }

    var body: some View {
        VStack(spacing: 10) {
            MistGroup(radius: MistScheme.photoCardRadius) {
                FormRow("Tags", isLast: true) {
                    FormField("Tags", text: $form.tagText)
                        .submitLabel(.done)
                        .onSubmit { form.viewModel.addTag(tag: form.tagText) }
                        .accessibilityIdentifier("tb_place_tag")
                    if !form.tagText.isBlank {
                        Button { form.viewModel.addTag(tag: form.tagText) } label: {
                            Image(systemName: "plus.circle.fill").font(.title3)
                        }
                        .accessibilityLabel("Add")
                    }
                }
            }
            if !form.draft.tags.isEmpty || !suggestions.isEmpty {
                FlowLayout {
                    ForEach(form.draft.tags, id: \.self) { tag in
                        FilterChip(text: tag, isSelected: true, systemImage: "xmark", size: .regular) {
                            form.viewModel.removeTag(tag: tag)
                        }
                        .accessibilityHint("Remove")
                    }
                    ForEach(suggestions, id: \.self) { tag in
                        FilterChip(text: tag, isSelected: false, systemImage: "plus", size: .regular) {
                            form.viewModel.addTag(tag: tag)
                        }
                    }
                }
                .padding(.horizontal, MistScheme.pad)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }
}

/// Why the place could not be saved, under the bar where the button is.
private struct FormErrorNotice: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Text(text)
            .font(.subheadline)
            .foregroundStyle(s.error)
            .padding(.vertical, 12)
            .padding(.horizontal, 18)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(s.errorBg)
            .accessibilityIdentifier("tb_place_error")
    }
}
