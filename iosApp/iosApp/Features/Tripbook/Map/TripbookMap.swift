import SwiftUI
import ComposeApp
import MapLibre

/// A line on the map: part of a route, or the way between two stops when the road is not known.
struct MapLine: Equatable {
    let points: [GeoPoint]
    let color: Color
    var isDashed = false
}

/// Where the map is.
@MainActor
@Observable
final class TripbookMapState {
    fileprivate enum Move {
        case fit([GeoPoint], MapPadding, maxZoom: Double)
        case to(MapCamera)
    }

    /// `nil` until the map has been put somewhere.
    fileprivate(set) var camera: MapCamera? {
        didSet {
            let zoom = ((camera?.zoom ?? 0) * 2).rounded(.down) / 2
            if zoom != groupZoom { groupZoom = zoom }
        }
    }
    /// The zoom that groups the pins. In halves: they would be grouped again in every frame of a pinch.
    private(set) var groupZoom: Double = 0
    fileprivate(set) var size: CGSize = .zero

    @ObservationIgnored fileprivate var waiting: (move: Move, isAnimated: Bool)?
    @ObservationIgnored fileprivate weak var map: MLNMapView?
    /// What it was put to show, until a finger moves it.
    @ObservationIgnored fileprivate var shown: (points: [GeoPoint], maxZoom: Double)?

    /// Shows all of `points`, leaving `padding` around them. It waits for the map to have a size.
    func fit(
        _ points: [GeoPoint],
        padding: MapPadding = MapPadding(all: 48),
        maxZoom: Double = MapGeometryKt.CLOSE_ZOOM,
        isAnimated: Bool = false
    ) {
        guard !points.isEmpty else { return }
        shown = (points, maxZoom)
        waiting = (.fit(points, padding, maxZoom: maxZoom), isAnimated)
        applyMove()
    }

    /// The same as before between the bars, which are not known until the map is on screen: what is under them can be
    /// neither seen nor touched.
    func keepShown(in padding: MapPadding) {
        guard let shown else { return }
        fit(shown.points, padding: padding, maxZoom: shown.maxZoom)
    }

    func moveTo(_ camera: MapCamera, isAnimated: Bool = true) {
        shown = nil
        waiting = (.to(camera), isAnimated)
        applyMove()
    }

    fileprivate func applyMove() {
        guard let waiting, let map, map.bounds.width > 0, map.bounds.height > 0 else { return }
        self.waiting = nil
        let target: MapCamera? = switch waiting.move {
        case .fit(let points, let padding, let maxZoom):
            MapGeometryKt.cameraFor(
                points: points, width: map.bounds.width, height: map.bounds.height, padding: padding, maxZoom: maxZoom
            )
        case .to(let camera): camera
        }
        guard let target else { return }
        map.setCenter(target.center.coordinate, zoomLevel: target.zoom, animated: waiting.isAnimated)
        if !waiting.isAnimated { readCamera() }
    }

    /// Asked to the map and not taken from what was asked for: it does not go past the edge of the world.
    fileprivate func readCamera() {
        guard let map else { return }
        camera = MapCamera(center: GeoPoint(map.centerCoordinate), zoom: map.zoomLevel)
    }
}

/// A map of OpenFreeMap that always looks north, with `pins` on top of it.
///
/// It neither turns nor tilts, so where each thing falls is worked out here and what is on the map are views of the
/// app, with their own touch and their own words for VoiceOver. It does not ask where the user is either.
struct TripbookMap<Pins: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    let state: TripbookMapState
    var lines: [MapLine] = []
    var isInteractive = true
    /// With a map that does not move, what touching it does.
    var tapLabel: String = ""
    var onTap: ((GeoPoint) -> Void)?
    @ViewBuilder var pins: () -> Pins

    var body: some View {
        ZStack {
            MistScheme.current(colorScheme).canvas
            MapSurface(state: state, lines: lines, onTap: isInteractive ? onTap : nil)
                // A still map leaves the touches to what it is in: it would keep them, and the list would not scroll.
                .allowsHitTesting(isInteractive)
                .accessibilityHidden(true)
            // Clipped, or a pin outside the map would be drawn over what is beside it.
            ZStack { pins() }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .clipped()
                .allowsHitTesting(isInteractive)
                .accessibilityHidden(!isInteractive)
            if !isInteractive, let onTap {
                Button {
                    if let center = state.camera?.center { onTap(center) }
                } label: {
                    Color.clear.contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(tapLabel)
            }
        }
    }
}

extension TripbookMap where Pins == EmptyView {
    init(state: TripbookMapState, onTap: ((GeoPoint) -> Void)? = nil) {
        self.init(state: state, onTap: onTap) { EmptyView() }
    }
}

/// Leaves a view on a point of the map, and moves it with the map.
struct MapPin<Content: View>: View {
    let state: TripbookMapState
    let point: GeoPoint
    /// From the middle of the view to what points at the place.
    var offset: CGSize = .zero
    @ViewBuilder var content: () -> Content

    var body: some View {
        if let place = state.camera?.offsetOf(point: point) {
            // One that is out of the map would still take the touches of what is there.
            let isInside = abs(place.x) < state.size.width / 2 + 40 && abs(place.y) < state.size.height / 2 + 40
            if isInside {
                content()
                    .fixedSize()
                    .offset(x: place.x + offset.width, y: place.y + offset.height)
            }
        }
    }
}

/// The credit the data of the map asks for, which leads to its licence.
struct MapCredit: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Link(destination: URL(string: "https://www.openstreetmap.org/copyright")!) {
            Text(verbatim: "© OpenFreeMap © OpenMapTiles © OpenStreetMap")
                .font(.caption2)
                // In one line with any size of text: it is over the map, and larger it covers it.
                .dynamicTypeSize(...DynamicTypeSize.xLarge)
                .foregroundStyle(s.secondary)
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background { Capsule().fill(s.solidSurface.opacity(0.86)) }
        }
        .accessibilityIdentifier("tb_map_credit")
    }
}

// MARK: - The map itself

private final class SizedMapView: MLNMapView {
    var onResize: (() -> Void)?
    private var lastSize: CGSize = .zero

    override func layoutSubviews() {
        super.layoutSubviews()
        guard bounds.size != lastSize else { return }
        lastSize = bounds.size
        onResize?()
    }
}

private struct MapSurface: UIViewRepresentable {
    @Environment(\.colorScheme) private var colorScheme
    let state: TripbookMapState
    let lines: [MapLine]
    let onTap: ((GeoPoint) -> Void)?

    private var styleURL: URL { colorScheme == .dark ? TripbookMapStyle.dark : TripbookMapStyle.light }

    func makeCoordinator() -> Coordinator { Coordinator(state: state) }

    func makeUIView(context: Context) -> MLNMapView {
        let view = SizedMapView(frame: .zero, styleURL: styleURL)
        view.delegate = context.coordinator
        view.showsLogoView = false
        view.showsAttributionButton = false
        view.showsCompassView = false
        view.isRotateEnabled = false
        view.isPitchEnabled = false
        view.automaticallyAdjustsContentInset = false
        view.shouldRequestAuthorizationToUseLocationServices = false
        let coordinator = context.coordinator
        view.onResize = { [weak coordinator] in coordinator?.resized() }
        let tap = UITapGestureRecognizer(target: coordinator, action: #selector(Coordinator.tapped))
        // Two taps zoom in: the first of them is not one.
        let taps = (view.gestureRecognizers ?? []).compactMap { $0 as? UITapGestureRecognizer }
        for other in taps where other.numberOfTapsRequired == 2 {
            tap.require(toFail: other)
        }
        view.addGestureRecognizer(tap)
        state.map = view
        return view
    }

    func updateUIView(_ view: MLNMapView, context: Context) {
        let coordinator = context.coordinator
        coordinator.onTap = onTap
        coordinator.lines = lines
        coordinator.casing = UIColor(MistScheme.current(colorScheme).solidSurface)
        if state.map !== view { state.map = view }
        if view.styleURL != styleURL {
            // The lines go with the style: they are drawn again when the new one arrives.
            view.styleURL = styleURL
        } else if let style = view.style {
            coordinator.draw(on: style)
        }
    }

    static func dismantleUIView(_ view: MLNMapView, coordinator: Coordinator) {
        view.delegate = nil
    }

    @MainActor
    final class Coordinator: NSObject, @preconcurrency MLNMapViewDelegate {
        private let state: TripbookMapState
        var onTap: ((GeoPoint) -> Void)?
        var lines: [MapLine] = []
        var casing: UIColor = .white
        private var drawn: (style: ObjectIdentifier, lines: [MapLine], casing: UIColor)?

        init(state: TripbookMapState) { self.state = state }

        func resized() {
            // In the middle of a layout, which is not the moment to change what other views are drawn with.
            DispatchQueue.main.async { [state] in
                guard let map = state.map else { return }
                state.size = map.bounds.size
                state.applyMove()
                if state.camera != nil { state.readCamera() }
            }
        }

        @objc func tapped(_ gesture: UITapGestureRecognizer) {
            guard let map = state.map else { return }
            onTap?(GeoPoint(map.convert(gesture.location(in: map), toCoordinateFrom: map)))
        }

        func mapView(
            _ mapView: MLNMapView, regionWillChangeWith reason: MLNCameraChangeReason, animated: Bool
        ) {
            if !reason.contains(.programmatic) { state.shown = nil }
        }

        func mapViewRegionIsChanging(_ mapView: MLNMapView) {
            if state.camera != nil { state.readCamera() }
        }

        func mapView(_ mapView: MLNMapView, regionDidChangeAnimated animated: Bool) {
            if state.camera != nil { state.readCamera() }
        }

        func mapView(_ mapView: MLNMapView, didFinishLoading style: MLNStyle) {
            draw(on: style)
        }

        func draw(on style: MLNStyle) {
            let now = (style: ObjectIdentifier(style), lines: lines, casing: casing)
            if let drawn, drawn == now { return }
            drawn = now
            let features = lines.filter { $0.points.count > 1 }.map { line in
                let points = line.points.map(\.coordinate)
                let feature = MLNPolylineFeature(coordinates: points, count: UInt(points.count))
                feature.attributes = ["color": UIColor(line.color).hexString, "dashed": line.isDashed]
                return feature
            }
            let shape = MLNShapeCollectionFeature(shapes: features)
            if let source = style.source(withIdentifier: Self.name) as? MLNShapeSource {
                source.shape = shape
                (style.layer(withIdentifier: "\(Self.name)-casing") as? MLNLineStyleLayer)?.lineColor =
                    NSExpression(forConstantValue: casing)
                return
            }
            guard !features.isEmpty else {
                drawn = nil
                return
            }
            let source = MLNShapeSource(identifier: Self.name, shape: shape, options: nil)
            style.addSource(source)
            let color = NSExpression(format: "CAST(color, 'UIColor')")
            let casingColor = NSExpression(forConstantValue: casing)
            style.addLayer(layer("casing", source, isDashed: false, color: casingColor, width: 8))
            style.addLayer(layer("solid", source, isDashed: false, color: color, width: 4.5))
            let dashed = layer("dashed", source, isDashed: true, color: color, width: 3.5)
            dashed.lineDashPattern = NSExpression(forConstantValue: [0.2, 2.2])
            style.addLayer(dashed)
        }

        private func layer(
            _ name: String, _ source: MLNSource, isDashed: Bool, color: NSExpression, width: Double
        ) -> MLNLineStyleLayer {
            let layer = MLNLineStyleLayer(identifier: "\(Self.name)-\(name)", source: source)
            layer.predicate = NSPredicate(format: "dashed == %@", NSNumber(value: isDashed))
            layer.lineCap = NSExpression(forConstantValue: "round")
            layer.lineJoin = NSExpression(forConstantValue: "round")
            layer.lineColor = color
            layer.lineWidth = NSExpression(forConstantValue: width)
            return layer
        }

        private static let name = "tripbook-lines"
    }
}

private extension UIColor {
    /// `#RRGGBB`, which is how the style of a map writes a colour.
    var hexString: String {
        var (red, green, blue, alpha): (CGFloat, CGFloat, CGFloat, CGFloat) = (0, 0, 0, 0)
        getRed(&red, green: &green, blue: &blue, alpha: &alpha)
        let parts = [red, green, blue].map { Int((min(max($0, 0), 1) * 255).rounded()) }
        return String(format: "#%02X%02X%02X", parts[0], parts[1], parts[2])
    }
}
