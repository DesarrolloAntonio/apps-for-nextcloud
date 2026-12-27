import SwiftUI
import ComposeApp

/// Chooses a point by moving the map under a pin that stays in the middle.
struct LocationPicker: View {
    @Environment(\.dismiss) private var dismiss
    let initial: GeoPoint?
    /// What to show when there is no point yet: the other places are a better guess than the whole world.
    let nearby: [GeoPoint]
    let style: CategoryStyle
    let onChoose: (GeoPoint) -> Void
    @State private var map = TripbookMapState()

    var body: some View {
        NavigationStack {
            TripbookMap(state: map) { point in
                if let camera = map.camera { map.moveTo(MapCamera(center: point, zoom: camera.zoom)) }
            }
            .overlay {
                PlacePin(name: String(localized: "Chosen point"), style: style, isVisited: false, isSelected: true)
                    .allowsHitTesting(false)
            }
            .ignoresSafeArea()
            .overlay(alignment: .bottom) {
                VStack(spacing: 12) {
                    Button {
                        guard let camera = map.camera else { return }
                        onChoose(camera.center)
                        dismiss()
                    } label: {
                        Text("Use this point").font(.headline).padding(.horizontal, 12)
                    }
                    .buttonStyle(.glassProminent)
                    .controlSize(.large)
                    .disabled(map.camera == nil)
                    .accessibilityIdentifier("tb_use_point")
                    MapCredit()
                }
                .padding(.bottom, 8)
            }
            .navigationTitle("Choose on the map")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
        }
        .onAppear {
            if let initial {
                map.fit([initial], maxZoom: 14)
            } else if !nearby.isEmpty {
                map.fit(nearby)
            } else {
                map.moveTo(MapCamera(center: GeoPoint(latitude: 47, longitude: 10), zoom: 3), isAnimated: false)
            }
        }
        // It is moved with the finger, and the sheet would go down with it.
        .interactiveDismissDisabled()
    }
}
