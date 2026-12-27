import SwiftUI
import ComposeApp

extension MistScheme {
    /// The colours of a pin: what is planned, with the accent of the app, stands out over what has been visited.
    func pinPair(isVisited: Bool, accent: Color) -> MistAccentPair {
        isVisited ? inkPair(.sage) : inkPair(accent)
    }
}

/// A place on the map. With `onTap` it has the size of a finger, whatever the one it is seen with.
struct PlacePin: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let name: String
    let style: CategoryStyle
    let isVisited: Bool
    var isSelected = false
    var onTap: (() -> Void)?

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let colors = s.pinPair(isVisited: isVisited, accent: accent)
        let size: CGFloat = isSelected ? 50 : 36
        let pin = CategoryGlyph(style: style, size: isSelected ? 23 : 16, color: colors.fg)
            .frame(width: size, height: size)
            .background { Circle().fill(colors.bg) }
            .overlay { Circle().strokeBorder(s.solidSurface, lineWidth: 3) }
            .mistMapShadow()
            .frame(width: max(size, 44), height: max(size, 44))
            .contentShape(Circle())
        if let onTap {
            Button(action: onTap) { pin }
                .buttonStyle(.plain)
                .accessibilityLabel(name)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
        } else {
            pin.accessibilityElement().accessibilityLabel(name)
        }
    }
}

/// Several places that would be one on top of another.
struct ClusterPin: View {
    @Environment(\.colorScheme) private var colorScheme
    let count: Int
    let onTap: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Button(action: onTap) {
            Text("\(count)")
                .font(.headline)
                .foregroundStyle(s.canvas)
                .frame(width: 46, height: 46)
                .background { Circle().fill(s.label) }
                .overlay { Circle().strokeBorder(s.solidSurface, lineWidth: 3) }
                .mistMapShadow()
                .contentShape(Circle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(String(localized: "\(count) places here"))
    }
}

struct HomePin: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Image(systemName: "house.fill")
            .font(.system(size: 18, weight: .semibold))
            .foregroundStyle(s.accent(.gold).fg)
            .frame(width: 42, height: 42)
            .background { Circle().fill(s.solidSurface) }
            .mistMapShadow()
            .accessibilityElement()
            .accessibilityLabel("Home")
    }
}

/// Where one place is. It does not move: touching it does what `onTap` says.
struct PlaceMiniMap: View {
    let point: GeoPoint
    let name: String
    let style: CategoryStyle
    let isVisited: Bool
    let tapLabel: String
    let onTap: () -> Void
    @State private var map = TripbookMapState()

    var body: some View {
        TripbookMap(state: map, isInteractive: false, tapLabel: tapLabel, onTap: { _ in onTap() }) {
            MapPin(state: map, point: point) { PlacePin(name: name, style: style, isVisited: isVisited) }
        }
        .overlay(alignment: .bottomLeading) { MapCredit().padding(8) }
        .clipShape(RoundedRectangle(cornerRadius: MistScheme.photoRadius, style: .continuous))
        .onChange(of: point, initial: true) { _, point in
            map.fit([point], maxZoom: 11.5)
        }
    }
}
