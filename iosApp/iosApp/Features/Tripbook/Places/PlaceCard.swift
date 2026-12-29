import SwiftUI
import ComposeApp

struct PlaceCard: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let item: PlaceItem
    let images: ImageAccess?
    /// The one that is open beside the list, on an iPad.
    var isSelected = false
    var menu: PlaceMenuActions?
    let onTap: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let place = item.place
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 0) {
                PlaceImage(photo: item.cover, images: images, style: item.category.style)
                    .frame(height: 108)
                    .clipShape(RoundedRectangle(cornerRadius: MistScheme.photoRadius, style: .continuous))
                    .overlay(alignment: .topLeading) {
                        if place.isVisited {
                            MistPhotoBadge(
                                text: String(localized: "Visited"), systemImage: "checkmark.circle.fill", accent: .sage
                            )
                            .padding(9)
                        }
                    }
                    .overlay(alignment: .bottomLeading) {
                        CategoryMark(style: item.category.style, isInverted: item.cover == nil)
                            .offset(x: 8, y: 12)
                    }

                VStack(alignment: .leading, spacing: 0) {
                    // Always as tall as two lines, so that the cards of a row are the same height.
                    Text(place.name)
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(s.label)
                        .lineLimit(2, reservesSpace: true)
                    Text(place.whereText ?? item.category.name)
                        .font(.footnote)
                        .foregroundStyle(s.secondary)
                        .lineLimit(1)
                }
                .multilineTextAlignment(.leading)
                .padding(.horizontal, 8)
                .padding(.top, 17)

                HStack(spacing: 4) {
                    DriveTime(item: item)
                    Spacer(minLength: 0)
                    if let rating = place.rating { RatingLabel(rating: rating.intValue) }
                }
                .frame(minHeight: 18)
                .padding(.horizontal, 8)
                .padding(.top, 8)

                // Also without any, so that the cards of a row are the same height.
                Text(place.tags.isEmpty ? " " : place.tags.joined(separator: " · "))
                    .font(.caption)
                    .foregroundStyle(s.secondary)
                    .lineLimit(1)
                    .padding(.horizontal, 8)
                    .padding(.top, 4)
                    .accessibilityHidden(place.tags.isEmpty)
            }
            .padding(6)
            .padding(.bottom, 6)
            .frame(maxWidth: .infinity, alignment: .leading)
            .mistCard(radius: MistScheme.photoCardRadius)
            .overlay {
                if isSelected {
                    RoundedRectangle(cornerRadius: MistScheme.photoCardRadius, style: .continuous)
                        .strokeBorder(accent, lineWidth: 2)
                }
            }
        }
        .buttonStyle(ScaleButtonStyle())
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        .accessibilityIdentifier("tb_place_\(item.id)")
        .overlay(alignment: .topTrailing) {
            // Over the button and not in it: what is touched there does not open the place.
            if let menu { PlaceCardMenu(item: item, actions: menu) }
        }
    }
}

/// What can be done with a place without opening it.
struct PlaceMenuActions {
    let onVisited: (PlaceItem) -> Void
    let onEdit: (PlaceItem) -> Void
    let onCollections: (PlaceItem) -> Void
    let onMap: (PlaceItem) -> Void
    let onDelete: (PlaceItem) -> Void
}

private struct PlaceCardMenu: View {
    @Environment(\.colorScheme) private var colorScheme
    let item: PlaceItem
    let actions: PlaceMenuActions

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let isVisited = item.place.isVisited
        Menu {
            Button { actions.onVisited(item) } label: {
                SwiftUI.Label(
                    isVisited ? "Mark as planned" : "Mark as visited", systemImage: isVisited ? "bookmark" : "checkmark.circle"
                )
            }
            .accessibilityIdentifier("tb_card_visited")
            Button { actions.onEdit(item) } label: { SwiftUI.Label("Edit", systemImage: "pencil") }
            Button { actions.onCollections(item) } label: { SwiftUI.Label("Collections", systemImage: "folder") }
                .accessibilityIdentifier("tb_card_collections")
            if item.place.hasPosition {
                Button { actions.onMap(item) } label: { SwiftUI.Label("Show on the map", systemImage: "map") }
                    .accessibilityIdentifier("tb_card_map")
            }
            Button(role: .destructive) { actions.onDelete(item) } label: {
                SwiftUI.Label("Delete place", systemImage: "trash")
            }
            .accessibilityIdentifier("tb_card_delete")
        } label: {
            Image(systemName: "ellipsis")
                .font(.footnote.weight(.bold))
                .foregroundStyle(s.label)
                .frame(width: 30, height: 30)
                .background { Circle().fill(s.solidSurface) }
                .padding(12)
                .contentShape(Rectangle())
        }
        .accessibilityLabel(String(localized: "Options for \(item.place.name)"))
        .accessibilityIdentifier("tb_place_menu_\(item.id)")
    }
}

/// Nothing when the server has not worked it out.
struct DriveTime: View {
    @Environment(\.colorScheme) private var colorScheme
    let item: PlaceItem

    var body: some View {
        if let text = item.travel?.text {
            HStack(spacing: 5) {
                Image(systemName: "car.fill").imageScale(.small)
                // Smaller before being cut: in a narrow card the kilometres would not fit.
                Text(text).lineLimit(1).minimumScaleFactor(0.75)
            }
            .font(.footnote)
            .foregroundStyle(MistScheme.current(colorScheme).secondary)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(String(localized: "\(text) by car from home"))
        }
    }
}

struct RatingLabel: View {
    @Environment(\.colorScheme) private var colorScheme
    let rating: Int

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 3) {
            Image(systemName: "star.fill")
                .imageScale(.small)
                .foregroundStyle(s.accent(.gold).fg)
            Text("\(rating)")
                .fontWeight(.semibold)
                .foregroundStyle(s.label)
        }
        .font(.footnote)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(String(localized: "\(rating) stars"))
    }
}
