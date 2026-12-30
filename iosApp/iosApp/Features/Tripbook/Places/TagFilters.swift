import SwiftUI
import ComposeApp

/// The tags at hand, and the way to all of them.
struct TagFilters: View {
    let tags: [PlaceTag]
    let chosen: Set<String>
    let onChange: (Set<String>) -> Void
    /// The ones there were on opening: touching one does not move it from under the finger.
    @State private var first: Set<String>
    @State private var isPickerOpen = false

    init(tags: [PlaceTag], chosen: Set<String>, onChange: @escaping (Set<String>) -> Void) {
        self.tags = tags
        self.chosen = chosen
        self.onChange = onChange
        _first = State(initialValue: chosen)
    }

    private static let atHand = Int(PlaceTagKt.TAGS_AT_HAND)

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            FlowLayout {
                ForEach(PlaceTagKt.atHand(tags, chosen: first, size: Int32(Self.atHand)), id: \.key) { tag in
                    FilterChip(
                        text: "\(tag.name) · \(tag.placeCount)", isSelected: chosen.contains(tag.key),
                        systemImage: "tag", size: .regular
                    ) { onChange(chosen.toggling(tag.key)) }
                    .accessibilityLabel(Text(tag.name) + Text(verbatim: ", ") + Text("\(Int(tag.placeCount)) places"))
                    .accessibilityIdentifier("tb_filter_tag_\(tag.key)")
                }
            }
            if tags.count > Self.atHand {
                Button("See all (\(tags.count))") { isPickerOpen = true }
                    .font(.subheadline.weight(.semibold))
                    .buttonStyle(.borderless)
                    .accessibilityIdentifier("tb_all_tags")
            }
        }
        .sheet(isPresented: $isPickerOpen) {
            TagPicker(tags: tags, chosen: chosen) { onChange(chosen.toggling($0)) }
        }
        // Not in `onDismiss`, which still has the ones there were when the sheet was opened.
        .onChange(of: isPickerOpen) { _, isOpen in if !isOpen { first = chosen } }
    }
}

/// All the tags, the most used first, to look for one.
private struct TagPicker: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    let tags: [PlaceTag]
    let chosen: Set<String>
    let onToggle: (String) -> Void
    @State private var query = ""

    var body: some View {
        let shown = PlaceTagKt.withText(tags, query: query)
        NavigationStack {
            List(shown, id: \.key) { tag in
                let isOn = chosen.contains(tag.key)
                Button { onToggle(tag.key) } label: {
                    HStack(spacing: 12) {
                        Text(tag.name)
                        Spacer(minLength: 8)
                        Text("\(Int(tag.placeCount)) places")
                            .font(.subheadline)
                            .foregroundStyle(MistScheme.current(colorScheme).secondary)
                        Image(systemName: "checkmark")
                            .fontWeight(.semibold)
                            .foregroundStyle(.tint)
                            .opacity(isOn ? 1 : 0)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(isOn ? .isSelected : [])
                .accessibilityIdentifier("tb_tag_\(tag.key)")
            }
            .overlay { if shown.isEmpty { ContentUnavailableView.search(text: query) } }
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search tags")
            .navigationTitle("Tags")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
        }
    }
}
