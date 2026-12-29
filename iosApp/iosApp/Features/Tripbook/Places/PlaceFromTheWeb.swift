import SwiftUI
import ComposeApp

/// The name of a new place, which can be enough: the server looks on the web for the rest.
struct FillInCard: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var form: PlaceFormModel
    @Binding var name: String
    @FocusState private var isWriting: Bool
    @Environment(\.dynamicTypeSize) private var textSize

    var body: some View {
        let gold = MistScheme.current(colorScheme).accent(.gold)
        let isBusy = form.state.isFillingIn
        // With the largest letters the name needs all the width, and the button goes under it.
        let row = textSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: 10)) : AnyLayout(HStackLayout(spacing: 10))
        VStack(alignment: .leading, spacing: 8) {
            row {
                if !textSize.isAccessibilitySize { Image(systemName: "wand.and.sparkles").accessibilityHidden(true) }
                TextField("Name", text: $name, prompt: Text("Name").foregroundStyle(gold.fg.opacity(0.6)))
                    .accessibilityLabel("Name")
                    .font(.headline)
                    .submitLabel(.done)
                    .focused($isWriting)
                    .accessibilityIdentifier("tb_place_name")
                Button {
                    isWriting = false
                    if isBusy { form.viewModel.stopFillingIn() } else { form.viewModel.fillIn() }
                } label: {
                    Text(isBusy ? TripbookText.stopFillingIn : String(localized: "Fill in"))
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(MistScheme.current(colorScheme).inkPair(.gold).fg)
                        .padding(.horizontal, 16)
                        .frame(minHeight: 40)
                        .background { Capsule().fill(gold.fg) }
                        .contentShape(Capsule())
                }
                .buttonStyle(.plain)
                .disabled(name.isBlank)
                .opacity(name.isBlank ? 0.45 : 1)
                .accessibilityIdentifier("tb_fill_in")
            }
            TooLongNotice(excess: name.excess(over: TripbookLimits.shared.NAME))
            HStack(spacing: 10) {
                if isBusy { ProgressView().tint(gold.fg) }
                Text(isBusy
                    ? "Your server is looking on the web. It can take up to 5 minutes, and you can go on writing."
                    : "Type the name and your server looks for the rest on the web.")
                    .font(.footnote)
            }
        }
        .foregroundStyle(gold.fg)
        .tint(gold.fg)
        .padding(EdgeInsets(top: 12, leading: 18, bottom: 14, trailing: 12))
        .background { RoundedRectangle(cornerRadius: MistScheme.photoCardRadius, style: .continuous).fill(gold.bg) }
        .padding(.horizontal, MistScheme.pad)
        .onAppear { isWriting = name.isEmpty }
    }
}

/// Free photos of the place. The server brings the ones that are chosen, with the name of their author.
struct SuggestedPhotos: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    @ObservedObject var form: PlaceFormModel

    var body: some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Suggested photos"))
            ScrollView(.horizontal) {
                HStack(spacing: 8) {
                    ForEach(form.state.suggestions, id: \.fullUrl) { photo in
                        suggestion(photo, isOn: form.state.chosenSuggestions.contains(photo.fullUrl))
                    }
                }
                .padding(.horizontal, MistScheme.pad)
            }
            .scrollIndicators(.hidden)
            MistGroupFooter(String(localized: "From Wikimedia Commons, saved with the name of their author."))
        }
    }

    private func suggestion(_ photo: PhotoSuggestion, isOn: Bool) -> some View {
        let s = MistScheme.current(colorScheme)
        let fill = accent.mistInk(dark: false)
        return Button { form.viewModel.toggleSuggestion(photo: photo) } label: {
            // Without the session: it is an image of Wikimedia and not of the user's server.
            CachedAsyncImage(url: URL(string: photo.thumbUrl)) { phase in
                ZStack {
                    s.separator
                    if let image = phase.image { image.resizable().aspectRatio(contentMode: .fill) }
                }
                .frame(width: 118, height: 108)
            }
            .clipShape(RoundedRectangle(cornerRadius: MistScheme.photoRadius, style: .continuous))
            // What sticks out of the photo is not seen, but it would take the touches of the next one.
            .contentShape(Rectangle())
            .overlay(alignment: .topTrailing) {
                Image(systemName: "checkmark")
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(isOn ? fill.mistOnColor : .clear)
                    .frame(width: 25, height: 25)
                    .background { Circle().fill(isOn ? fill : MistScheme.photoControl) }
                    .overlay { Circle().strokeBorder(.white, lineWidth: 2) }
                    .padding(9)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(String(localized: "Photo by \(photo.author)"))
        .accessibilityAddTraits(isOn ? .isSelected : [])
    }
}

/// What was found for an address, to choose one.
struct LocationsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    let locations: [FoundLocation]
    let onChoose: (FoundLocation) -> Void

    var body: some View {
        NavigationStack {
            List(Array(locations.enumerated()), id: \.offset) { index, location in
                Button { onChoose(location) } label: { option(location) }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("tb_location_\(index)")
            }
            .mistList()
            .overlay {
                if locations.isEmpty {
                    AppEmptyStateView(
                        icon: "mappin.slash",
                        title: String(localized: "No address was found. Try with fewer words."),
                        description: ""
                    )
                }
            }
            .navigationTitle(locations.isEmpty ? "Look for the address" : "Choose the address")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
        }
        .presentationDetents([.medium, .large])
    }

    /// It looks like what it is, a button, also when it is the only one.
    private func option(_ location: FoundLocation) -> some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 12) {
            Image(systemName: "mappin.circle.fill")
                .font(.title2)
                .foregroundStyle(.tint)
            VStack(alignment: .leading, spacing: 2) {
                Text(location.title)
                    .fontWeight(.semibold)
                    .foregroundStyle(s.label)
                if !location.area.isEmpty {
                    Text(location.area)
                        .font(.subheadline)
                        .foregroundStyle(s.secondary)
                }
            }
            Spacer(minLength: 0)
            Image(systemName: "chevron.right")
                .font(.footnote.weight(.semibold))
                .foregroundStyle(s.secondary)
        }
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
    }
}

/// The name, the icon and the colour of a category of the user's. For a new one, `category` has no id.
struct CategorySheet: View {
    static let new = PlaceCategory(
        id: "", name: "", icon: CategoryStyle.icons[0].name, color: CategoryStyle.colors[0].name
    )

    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let category: PlaceCategory
    /// With the one it opened with, which is `nil` for a new one: only what has been changed goes up.
    let onSave: (_ category: PlaceCategory, _ before: PlaceCategory?) -> Void
    let onDelete: () -> Void
    @State private var name: String
    @State private var icon: String
    @State private var color: String

    init(
        category: PlaceCategory,
        onSave: @escaping (_ category: PlaceCategory, _ before: PlaceCategory?) -> Void,
        onDelete: @escaping () -> Void
    ) {
        self.category = category
        self.onSave = onSave
        self.onDelete = onDelete
        _name = State(initialValue: category.name)
        _icon = State(initialValue: category.icon)
        _color = State(initialValue: category.color)
    }

    private var isNew: Bool { category.id.isEmpty }

    var body: some View {
        let tooLong = name.excess(over: TripbookLimits.shared.SHORT_NAME)
        NavigationStack {
            ScrollView {
                VStack(spacing: 20) {
                    CategoryMark(style: CategoryStyle(icon: icon, color: color), size: 72)
                    MistGroup(radius: MistScheme.photoCardRadius) {
                        FormRow("Name", isLast: true, tooLong: tooLong) {
                            FormField("Name", text: $name)
                                .accessibilityIdentifier("tb_category_name")
                        }
                    }
                    MistGroup(radius: MistScheme.photoCardRadius) {
                        FlowLayout(spacing: 4) {
                            ForEach(Array(CategoryStyle.colors.enumerated()), id: \.element.name) { index, option in
                                choice(isOn: color == option.name, label: String(localized: "Colour \(index + 1)")) {
                                    CategoryMark(style: CategoryStyle(icon: icon, color: option.name), size: 36)
                                } action: { color = option.name }
                            }
                        }
                        .padding(12)
                    }
                    MistGroup(radius: MistScheme.photoCardRadius) {
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 48), spacing: 4)], spacing: 4) {
                            ForEach(Array(CategoryStyle.icons.enumerated()), id: \.element.name) { index, option in
                                choice(isOn: icon == option.name, label: String(localized: "Icon \(index + 1)")) {
                                    Image(systemName: option.systemImage).font(.title3)
                                } action: { icon = option.name }
                            }
                        }
                        .padding(12)
                    }
                    if !isNew {
                        Button("Delete category", role: .destructive) {
                            onDelete()
                            dismiss()
                        }
                    }
                }
                .padding(.vertical, 16)
            }
            .background { MistBackground() }
            .navigationTitle(isNew ? "New category" : "Edit category")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                SheetCloseItem { dismiss() }
                SheetSaveItem(
                    label: "Save", isEnabled: !name.isBlank && tooLong == nil, identifier: "tb_category_save"
                ) {
                    let written = PlaceCategory(
                        id: category.id, name: name.trimmingCharacters(in: .whitespaces), icon: icon, color: color
                    )
                    onSave(written, isNew ? nil : category)
                    dismiss()
                }
            }
        }
    }

    private func choice<Content: View>(
        isOn: Bool, label: String, @ViewBuilder content: () -> Content, action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            content()
                .foregroundStyle(MistScheme.current(colorScheme).label)
                .frame(width: 48, height: 48)
                .overlay {
                    if isOn {
                        RoundedRectangle(cornerRadius: MistScheme.thumbnailRadius, style: .continuous)
                            .strokeBorder(accent, lineWidth: 2)
                    }
                }
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
        .accessibilityAddTraits(isOn ? .isSelected : [])
    }
}
