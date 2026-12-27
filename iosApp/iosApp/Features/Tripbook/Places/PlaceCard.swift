import SwiftUI
import ComposeApp

struct PlaceCard: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let item: PlaceItem
    let images: ImageAccess?
    /// The one that is open beside the list, on an iPad.
    var isSelected = false
    let onTap: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let place = item.place
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 0) {
                PlaceImage(photo: item.cover, images: images, style: item.category.style)
                    .frame(height: 108)
                    .clipShape(RoundedRectangle(cornerRadius: MistScheme.photoRadius, style: .continuous))
                    .overlay(alignment: .topTrailing) {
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
    }
}

/// Nothing when the server has not worked it out.
struct DriveTime: View {
    @Environment(\.colorScheme) private var colorScheme
    let item: PlaceItem

    var body: some View {
        if let text = item.travel?.durationText {
            HStack(spacing: 5) {
                Image(systemName: "car.fill").imageScale(.small)
                Text(text).lineLimit(1)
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

/// What is still to be visited, with the photo of one of the places.
struct NextAdventuresCard: View {
    let item: PlaceItem
    let plannedCount: Int
    let images: ImageAccess?
    let onTap: () -> Void
    @ScaledMetric(relativeTo: .title2) private var height: CGFloat = 150

    var body: some View {
        Button(action: onTap) {
            PlaceImage(photo: item.cover, images: images, style: item.category.style, size: .large, glyphSize: 64)
                .overlay { MistScheme.photoScrim }
                .overlay(alignment: .bottom) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("Your next adventures")
                            .font(.title2.bold())
                        HStack(alignment: .lastTextBaseline, spacing: 12) {
                            Text("\(plannedCount) places to visit")
                                .font(.subheadline)
                            Spacer(minLength: 0)
                            Text(item.place.name)
                                .font(.footnote)
                                .lineLimit(1)
                        }
                    }
                    .foregroundStyle(.white)
                    .padding(.horizontal, 20)
                    .padding(.bottom, 14)
                }
                .frame(height: height)
                .clipShape(RoundedRectangle(cornerRadius: MistScheme.cardRadius, style: .continuous))
        }
        .buttonStyle(ScaleButtonStyle())
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("tb_next_adventures")
    }
}
