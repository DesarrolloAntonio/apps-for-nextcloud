import SwiftUI

// MARK: - Tokens

/// The visual style of the app, **"Mist"**: pastel and frost. A lavender background with three very open colour
/// blobs (peach top left, violet top right, aqua at the bottom), thick glass cards that are almost white, and
/// very large corner radii (32-34).
///
/// The navigation bar, the toolbar and the search field are iOS's own, so they have no tokens here. `fieldBg`
/// is for chips, segmented controls and headers, never for the background of a search field.
///
/// Only this file and `MistComponents` should hard-code a colour or a radius.
struct MistScheme {
    let isDark: Bool

    let canvas: Color
    let label: Color
    let secondary: Color
    let tertiary: Color
    let separator: Color
    // There is no `tint` token on purpose: the accent is the one the user picks in Settings
    // (`\.appAccent`), and the ink on top of it is computed with `Color.mistOnColor`, because it can be
    // any colour, yellow included.

    /// Background for minor surfaces: muted chips, segmented controls, kanban column headers,
    /// the progress bar track. It is **not** the background of a search bar: that one is native.
    let fieldBg: Color

    /// Tint that goes **on top of** the material to reach about 68 % white: plain
    /// `.ultraThinMaterial` falls short, and `.regularMaterial` hides the wash behind it.
    let cardTint: Color
    /// Highlight on the top edge (the CSS `inset 0 1px 0`) and the card border.
    let cardShine: Color
    let cardRim: Color
    let shadows: [MistShadow]

    // Status colours. The light `warn` is a vivid orange because a brown is hard to read on the glass.
    let warn: Color
    let warnBg: Color
    let error: Color
    let errorBg: Color
    let ok: Color
    let okBg: Color

    /// The six tonal `[background, text]` pairs for labels, avatars and row icons.
    let accents: [MistAccent: MistAccentPair]

    /// Background blobs, in paint order.
    let washes: [MistWash]

    func accent(_ a: MistAccent) -> MistAccentPair { accents[a] ?? accents[.lilac]! }

    // Radii and spacing.
    static let cardRadius: CGFloat = 34
    static let tileRadius: CGFloat = 32
    /// Radius of the minor boxes: the "More apps" row, the quick-access groups.
    static let smallRadius: CGFloat = 26
    static let tileGap: CGFloat = 12
    static let pad: CGFloat = 16
    static let headPad: CGFloat = 24

    // Geometry of the app tile. The space left under a one-line description is intentional: the two
    // columns have to line up.
    static let tilePadTop: CGFloat = 18
    static let tilePadSide: CGFloat = 16
    static let tilePadBottom: CGFloat = 16
    static let tileDescMinHeight: CGFloat = 34

    static func current(_ scheme: ColorScheme) -> MistScheme {
        scheme == .dark ? .dark : .light
    }

    static let light = MistScheme(
        isDark: false,
        canvas: Color(hex: "F3EEFA"),
        label: Color(hex: "191428"),
        secondary: Color(hex: "282040").opacity(0.74),
        tertiary: Color(hex: "282040").opacity(0.32),
        separator: Color(hex: "282040").opacity(0.10),
        fieldBg: .white.opacity(0.55),
        cardTint: .white.opacity(0.25),
        cardShine: .white.opacity(0.90),
        cardRim: .white.opacity(0.80),
        shadows: [
            MistShadow(color: Color(hex: "462D8C").opacity(0.10), radius: 18, y: 14),
            MistShadow(color: Color(hex: "462D8C").opacity(0.06), radius: 4, y: 3)
        ],
        warn: Color(hex: "C2410C"),
        warnBg: Color(hex: "FDE6D3"),
        error: Color(hex: "B3261E"),
        errorBg: Color(hex: "FFE0DC"),
        ok: Color(hex: "1D6B45"),
        okBg: Color(hex: "D8F0E2"),
        accents: [
            .coral: MistAccentPair(bg: Color(hex: "FFE1DA"), fg: Color(hex: "8C2F1A")),
            .sage:  MistAccentPair(bg: Color(hex: "D8F0E2"), fg: Color(hex: "175638")),
            .sky:   MistAccentPair(bg: Color(hex: "DAE7FF"), fg: Color(hex: "1B3E8C")),
            .gold:  MistAccentPair(bg: Color(hex: "FBE9C4"), fg: Color(hex: "6E4A05")),
            .lilac: MistAccentPair(bg: Color(hex: "E9E0FF"), fg: Color(hex: "4A2CA8")),
            .rose:  MistAccentPair(bg: Color(hex: "FFDCEA"), fg: Color(hex: "8A1F52"))
        ],
        washes: [
            MistWash(color: Color(hex: "FFA896").opacity(0.60),
                     center: UnitPoint(x: 0.08, y: -0.10), radius: CGSize(width: 0.95, height: 0.55), fade: 0.58),
            MistWash(color: Color(hex: "BA9EFF").opacity(0.62),
                     center: UnitPoint(x: 1.02, y: 0.04), radius: CGSize(width: 0.85, height: 0.52), fade: 0.56),
            MistWash(color: Color(hex: "A0E6EB").opacity(0.52),
                     center: UnitPoint(x: 0.44, y: 1.06), radius: CGSize(width: 1.20, height: 0.62), fade: 0.54)
        ]
    )

    static let dark = MistScheme(
        isDark: true,
        canvas: Color(hex: "0C0A14"),
        label: .white,
        secondary: Color(hex: "EEE8FA").opacity(0.70),
        tertiary: Color(hex: "EEE8FA").opacity(0.32),
        separator: .white.opacity(0.08),
        // The material already comes out light grey on the almost black canvas: tinting with more white turns it into
        // grey slabs. It is darkened with the canvas colour so the glass sits only slightly above the background.
        fieldBg: .white.opacity(0.04),
        cardTint: Color(hex: "0C0A14").opacity(0.40),
        cardShine: .white.opacity(0.18),
        cardRim: .white.opacity(0.11),
        shadows: [
            MistShadow(color: .black.opacity(0.46), radius: 22, y: 18)
        ],
        warn: Color(hex: "FFB84D"),
        warnBg: Color(hex: "FFB84D").opacity(0.18),
        error: Color(hex: "FF9B92"),
        errorBg: Color(hex: "FF786E").opacity(0.18),
        ok: Color(hex: "7ED9AE"),
        okBg: Color(hex: "6EDCB4").opacity(0.18),
        accents: [
            .coral: MistAccentPair(bg: Color(hex: "FF8C78").opacity(0.20), fg: Color(hex: "FFB4A2")),
            .sage:  MistAccentPair(bg: Color(hex: "6EDCB4").opacity(0.18), fg: Color(hex: "8EE0BC")),
            .sky:   MistAccentPair(bg: Color(hex: "78AAFF").opacity(0.20), fg: Color(hex: "A9C8FF")),
            .gold:  MistAccentPair(bg: Color(hex: "FFC85A").opacity(0.18), fg: Color(hex: "F5CE87")),
            .lilac: MistAccentPair(bg: Color(hex: "B49BFF").opacity(0.22), fg: Color(hex: "CDBAFF")),
            .rose:  MistAccentPair(bg: Color(hex: "FF82B4").opacity(0.20), fg: Color(hex: "FFAFCE"))
        ],
        washes: [
            MistWash(color: Color(hex: "FF8C78").opacity(0.34),
                     center: UnitPoint(x: 0.10, y: -0.08), radius: CGSize(width: 0.95, height: 0.55), fade: 0.58),
            MistWash(color: Color(hex: "966EFF").opacity(0.38),
                     center: UnitPoint(x: 1.00, y: 0.06), radius: CGSize(width: 0.85, height: 0.50), fade: 0.56),
            MistWash(color: Color(hex: "6EDCE1").opacity(0.24),
                     center: UnitPoint(x: 0.45, y: 1.06), radius: CGSize(width: 1.20, height: 0.60), fade: 0.54)
        ]
    )
}

enum MistAccent: Hashable {
    case coral, sage, sky, gold, lilac, rose
}

struct MistAccentPair {
    let bg: Color
    let fg: Color
}

struct MistShadow {
    let color: Color
    let radius: CGFloat
    let y: CGFloat
}

/// A background blob. `radius` is a fraction of the screen width/height and `fade` is the
/// stop where the colour is already transparent, like the CSS `radial-gradient`.
struct MistWash {
    let color: Color
    let center: UnitPoint
    let radius: CGSize
    let fade: Double
}

// MARK: - Over a map or a photo

/// Over a map or a photo there is anything behind, and the glass lets it through: here everything is opaque.
extension MistScheme {
    /// What cards, badges and the edges of the pins are made of.
    var solidSurface: Color { isDark ? Color(hex: "221E30") : .white }

    /// A line on the map that is not the one that is being looked at.
    var mapFaded: Color { isDark ? Color(hex: "6B6480") : Color(hex: "9A93AD") }

    /// The ink of an accent as a fill, with what is written on it: the pins, the numbers of the stops.
    func inkPair(_ a: MistAccent) -> MistAccentPair {
        MistAccentPair(bg: accent(a).fg, fg: isDark ? canvas : .white)
    }

    /// The same with the accent of the user, which can be any colour: what is chosen, the pins of what is planned.
    func inkPair(_ accent: Color) -> MistAccentPair {
        let ink = accent.mistInk(dark: isDark)
        return MistAccentPair(bg: ink, fg: isDark ? canvas : ink.mistOnColor)
    }

    /// Makes white text readable on any photo.
    static let photoScrim = LinearGradient(
        stops: [
            .init(color: Color(hex: "0C0A14").opacity(0), location: 0.28),
            .init(color: Color(hex: "0C0A14").opacity(0.78), location: 1)
        ],
        startPoint: .top, endPoint: .bottom
    )

    /// Darker than `photoScrim`: for a title that takes half of a photo, which can be of a white wall.
    static let titleScrim = LinearGradient(
        stops: [
            .init(color: Color(hex: "0C0A14").opacity(0.32), location: 0),
            .init(color: Color(hex: "0C0A14").opacity(0.58), location: 0.45),
            .init(color: Color(hex: "0C0A14").opacity(0.82), location: 1)
        ],
        startPoint: .top, endPoint: .bottom
    )
    /// Behind a control or a text that goes on a photo.
    static let photoControl = Color(hex: "0C0A14").opacity(0.45)
    /// Around a photo that takes the whole screen.
    static let photoBackdrop = Color.black

    // Radii of what has a photo in it.
    static let photoCardRadius: CGFloat = 28
    static let photoRadius: CGFloat = 22
    static let thumbnailRadius: CGFloat = 15
}

extension View {
    /// The shadow of what is over a map. The long one of the cards would be lost there.
    func mistMapShadow() -> some View {
        shadow(color: .black.opacity(0.32), radius: 3, y: 2)
    }
}

// MARK: - Background

/// The lavender with the three blobs. It goes under everything and is what the glass refracts.
struct MistBackground: View {
    @Environment(\.colorScheme) private var colorScheme

    /// The screen's own colour, if it has one: the board's colour in the kanban. It takes the place of the
    /// violet blob (top right) with the same intensity; the other two do not change.
    var tint: Color? = nil

    /// Paints its slice of a single background spanning the whole `NavigationSplitView`, instead of one
    /// of its own. Without this, on iPad each pane paints its blobs at its own size and there is a hard
    /// cut at the divider. It only has an effect if a `\.mistCanvas` is set (see
    /// `mistSharedCanvas(tint:)`); on iPhone there is none.
    var spansSplitView: Bool = false

    @Environment(\.mistCanvas) private var canvas

    /// The blob that gives up its colour to `tint`: the violet one, second in paint order.
    private static let tintedWashIndex = 1

    var body: some View {
        GeometryReader { geo in
            if spansSplitView, let canvas, canvas.frame.width > 0 {
                // The whole background, offset so that this pane gets its part.
                let mine = geo.frame(in: .global)
                layers(size: canvas.frame.size, tint: canvas.tint)
                    .frame(width: canvas.frame.width, height: canvas.frame.height)
                    .offset(x: canvas.frame.minX - mine.minX, y: canvas.frame.minY - mine.minY)
                    .frame(width: geo.size.width, height: geo.size.height, alignment: .topLeading)
                    .clipped()
            } else {
                layers(size: geo.size, tint: tint)
            }
        }
        .ignoresSafeArea()
    }

    private func layers(size: CGSize, tint: Color?) -> some View {
        let s = MistScheme.current(colorScheme)
        return ZStack {
            s.canvas
            ForEach(s.washes.indices, id: \.self) { i in
                let w = s.washes[i]
                let color = washColor(w, index: i, tint: tint)
                EllipticalGradient(
                    stops: [
                        .init(color: color, location: 0),
                        .init(color: color.opacity(0), location: w.fade)
                    ],
                    center: .center,
                    endRadiusFraction: 0.5
                )
                .frame(width: size.width * w.radius.width * 2,
                       height: size.height * w.radius.height * 2)
                .position(x: size.width * w.center.x,
                          y: size.height * w.center.y)
            }
            if !s.isDark {
                // The white veil at the top: without it the blobs reach the bar raw.
                LinearGradient(
                    stops: [
                        .init(color: .white.opacity(0.30), location: 0),
                        .init(color: .white.opacity(0), location: 0.40)
                    ],
                    startPoint: .top, endPoint: .bottom
                )
            }
        }
    }

    private func washColor(_ wash: MistWash, index: Int, tint: Color?) -> Color {
        guard let tint, index == Self.tintedWashIndex else { return wash.color }
        // The opacity is inside the token's colour; it is extracted to give it to the tint.
        return tint.opacity(Double(UIColor(wash.color).cgColor.alpha))
    }
}

/// The shared canvas of a `NavigationSplitView`: its frame in global coordinates and the tint that
/// rules in all panes. See `MistBackground.spansSplitView`.
struct MistCanvas: Equatable {
    var frame: CGRect
    var tint: Color?
}

/// `false` inside a split view (set by `mistSharedCanvas`): card shadows fall only downwards,
/// without spilling over the sides. Each column clips whatever goes past the divider, and the
/// accumulated side shadow of the cards would leave a darker strip there with a straight cut.
private struct MistShadowSideSpillKey: EnvironmentKey {
    static let defaultValue = true
}

private struct MistCanvasKey: EnvironmentKey {
    static let defaultValue: MistCanvas? = nil
}

extension EnvironmentValues {
    var mistCanvas: MistCanvas? {
        get { self[MistCanvasKey.self] }
        set { self[MistCanvasKey.self] = newValue }
    }

    var mistShadowSideSpill: Bool {
        get { self[MistShadowSideSpillKey.self] }
        set { self[MistShadowSideSpillKey.self] = newValue }
    }
}

private struct MistSharedCanvas: ViewModifier {
    let tint: Color?
    @State private var frame: CGRect = .zero

    func body(content: Content) -> some View {
        content
            .environment(\.mistCanvas, MistCanvas(frame: frame, tint: tint))
            // Each column clips whatever goes past the divider: a side shadow reaching it would be cut
            // straight. This way the cards only cast shadow downwards.
            .environment(\.mistShadowSideSpill, false)
            .background {
                GeometryReader { geo in
                    Color.clear
                        .onAppear { frame = geo.frame(in: .global) }
                        .onChange(of: geo.frame(in: .global)) { _, new in frame = new }
                }
                .ignoresSafeArea()
            }
    }
}

extension View {
    /// A single Mist background for all the panes of this container (those that ask for it with
    /// `MistBackground(spansSplitView: true)`), tinted with `tint`.
    func mistSharedCanvas(tint: Color?) -> some View {
        modifier(MistSharedCanvas(tint: tint))
    }
}

// MARK: - Glass surface

private struct MistCardSurface: ViewModifier {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.mistShadowSideSpill) private var sideSpill
    let radius: CGFloat

    func body(content: Content) -> some View {
        let s = MistScheme.current(colorScheme)
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        content
            .background {
                shape
                    .fill(.ultraThinMaterial)
                    .overlay { shape.fill(s.cardTint) }
            }
            .overlay {
                shape.strokeBorder(
                    LinearGradient(colors: [s.cardShine, s.cardRim],
                                   startPoint: .top, endPoint: .bottom),
                    lineWidth: 0.5
                )
            }
            .clipShape(shape)
            .mistShadows(s.shadows, shape: shape, sideSpill: sideSpill)
    }
}

/// The Mist card: thick glass, a border that shines at the top and a long, soft shadow.
extension View {
    func mistCard(radius: CGFloat = MistScheme.tileRadius) -> some View {
        modifier(MistCardSurface(radius: radius))
    }

    /// With `sideSpill` set to `false` the shadow is painted on a separate layer, clipped to the card
    /// width: it still falls downwards, but does not spill over the sides. See `mistShadowSideSpill`.
    @ViewBuilder
    fileprivate func mistShadows<S: Shape>(_ shadows: [MistShadow], shape: S, sideSpill: Bool) -> some View {
        if sideSpill {
            mistShadows(shadows)
        } else {
            background {
                ZStack {
                    ForEach(shadows.indices, id: \.self) { i in
                        shape.fill(.black)
                            .shadow(color: shadows[i].color, radius: shadows[i].radius, y: shadows[i].y)
                    }
                    // Remove the shape and keep only the shadow: the card is translucent and it would show through.
                    shape.fill(.black).blendMode(.destinationOut)
                }
                .compositingGroup()
                // It fades over the 8 pt on each side: cut dead at the card width, the shadow would leave a
                // vertical edge. 8 pt does not reach the divider (the margin is 16).
                .mask {
                    HStack(spacing: 0) {
                        LinearGradient(colors: [.clear, .black], startPoint: .leading, endPoint: .trailing)
                            .frame(width: 16)
                        Color.black
                        LinearGradient(colors: [.black, .clear], startPoint: .leading, endPoint: .trailing)
                            .frame(width: 16)
                    }
                    .padding(.horizontal, -8)
                    .padding(.vertical, -80)
                }
                .allowsHitTesting(false)
            }
        }
    }

    @ViewBuilder
    fileprivate func mistShadows(_ shadows: [MistShadow]) -> some View {
        switch shadows.count {
        case 0: self
        case 1: shadow(color: shadows[0].color, radius: shadows[0].radius, y: shadows[0].y)
        default:
            shadow(color: shadows[0].color, radius: shadows[0].radius, y: shadows[0].y)
                .shadow(color: shadows[1].color, radius: shadows[1].radius, y: shadows[1].y)
        }
    }
}

// MARK: - App mark

/// The mark of an app: a circle with a very diluted gradient of its colour and the glyph in the dark
/// tone.
struct MistAppMark: View {
    @Environment(\.colorScheme) private var colorScheme
    let palette: MistAppPalette
    let systemImage: String
    var size: CGFloat = 50

    var body: some View {
        let dark = colorScheme == .dark
        Image(systemName: systemImage)
            .font(.system(size: round(size * 0.44), weight: .semibold))
            .foregroundStyle(dark ? palette.from : palette.glyph)
            .frame(width: size, height: size)
            .background {
                Circle().fill(
                    LinearGradient(
                        colors: [palette.from.opacity(dark ? 0.26 : 0.34),
                                 palette.to.opacity(dark ? 0.14 : 0.18)],
                        startPoint: UnitPoint(x: 0.15, y: 0),
                        endPoint: UnitPoint(x: 0.85, y: 1)
                    )
                )
            }
            .overlay { Circle().strokeBorder(palette.from.opacity(0.30), lineWidth: 0.5) }
    }
}

/// The two colours of each app, plus the glyph tone in light mode.
struct MistAppPalette {
    let from: Color
    let to: Color
    /// `to` darkened by 16 % (the CSS `color-mix(… 84 %, #000)`). In dark mode `from` is used.
    let glyph: Color

    init(from: String, to: String, glyph: String) {
        self.from = Color(hex: from)
        self.to = Color(hex: to)
        self.glyph = Color(hex: glyph)
    }
}

/// It lives here and not in `NextcloudApp` so all the colours are in one file.
extension NextcloudApp {
    var mistPalette: MistAppPalette {
        switch self {
        case .deck:      return MistAppPalette(from: "8E6BF5", to: "4B2CB0", glyph: "3F2594")
        case .bookmarks: return MistAppPalette(from: "5AA9F5", to: "0A6FD0", glyph: "085DAF")
        case .news:      return MistAppPalette(from: "FF8C78", to: "D6412A", glyph: "B43723")
        case .notes:     return MistAppPalette(from: "FFC24B", to: "D98A00", glyph: "B67400")
        case .tripbook:  return MistAppPalette(from: "4CCBA6", to: "0E8F72", glyph: "0A6650")
        case .tasks:     return MistAppPalette(from: "4FC3D9", to: "0B7A8F", glyph: "096678")
        }
    }
}

// MARK: - Hero surface

extension Color {
    /// Mixes the colour towards white (`amount` > 0) or towards black (`amount` < 0).
    ///
    /// The hero derives its gradient stops with it from the colour its caller passes in.
    func mistShifted(_ amount: Double) -> Color {
        guard let comps = UIColor(self).cgColor.components, comps.count >= 3 else { return self }
        let target: Double = amount > 0 ? 1 : 0
        let t = min(abs(amount), 1)
        return Color(.sRGB,
                     red: Double(comps[0]) + (target - Double(comps[0])) * t,
                     green: Double(comps[1]) + (target - Double(comps[1])) * t,
                     blue: Double(comps[2]) + (target - Double(comps[2])) * t,
                     opacity: 1)
    }
}

/// Background of the highlighted cards: a gradient of the section's own colour, a white edge at the
/// top and a soft patch of light at the top right.
struct MistHeroSurface: View {
    @Environment(\.mistShadowSideSpill) private var sideSpill
    let tint: Color
    var radius: CGFloat = MistScheme.cardRadius

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        shape
            .fill(
                LinearGradient(
                    stops: [
                        .init(color: tint.mistShifted(0.22), location: 0),
                        .init(color: tint, location: 0.55),
                        .init(color: tint.mistShifted(-0.22), location: 1)
                    ],
                    startPoint: UnitPoint(x: 0.25, y: 0),
                    endPoint: UnitPoint(x: 0.75, y: 1)
                )
            )
            .overlay(alignment: .topTrailing) {
                Circle()
                    .fill(
                        RadialGradient(
                            colors: [.white.opacity(0.26), .white.opacity(0)],
                            center: .center, startRadius: 0, endRadius: 95
                        )
                    )
                    .frame(width: 190, height: 190)
                    .offset(x: 40, y: -70)
                    .allowsHitTesting(false)
            }
            .clipShape(shape)
            .overlay { shape.strokeBorder(.white.opacity(0.30), lineWidth: 0.5) }
            .mistShadows([MistShadow(color: Color(hex: "462D8C").opacity(0.30), radius: 19, y: 16)],
                         shape: shape, sideSpill: sideSpill)
    }
}

extension Color {
    /// Legible ink **on top of** this colour: luminance > 0.45 gives dark ink, otherwise white.
    ///
    /// Needed because the Deck board colours are picked by the user and range from
    /// pale yellow to purple: a fixed white disappears on the light ones.
    var mistOnColor: Color {
        mistLuminance > 0.45 ? Color(hex: "231917") : .white
    }
}

extension Color {
    /// The accent used as **ink** (text and small glyphs). Surfaces (fills, sheets) use the accent as is.
    ///
    /// In dark mode it is lightened: Nextcloud blue (`#0082C9`) is hard to read on a dark background. In
    /// light mode only a very bright accent (the palette's yellow, `#FFEB3B`) is darkened, because as text
    /// on white it is unreadable.
    func mistInk(dark: Bool) -> Color {
        if dark { return mistShifted(0.40) }
        return mistLuminance > 0.55 ? mistShifted(-0.48) : self
    }

    /// Like `mistInk`, but for **loose text on the canvas** with a colour the user picks
    /// (a Deck board's): in light mode it darkens in steps down to luminance <= 0.21, which is
    /// about 3.5:1 against the lavender background. `mistInk`'s 0.55 threshold lets through mid greens
    /// (`#4ECB7F`, luminance 0.46, 1.8:1) that are unreadable on "Add Card".
    /// Colours that already pass (Nextcloud blue, 0.20) stay untouched.
    func mistCanvasInk(dark: Bool) -> Color {
        if dark { return mistInk(dark: true) }
        var ink = self
        var step = 0
        while ink.mistLuminance > 0.21 && step < 12 {
            ink = ink.mistShifted(-0.08)
            step += 1
        }
        return ink
    }

    /// WCAG relative luminance (0 black ... 1 white). Shared by `mistOnColor` and `mistInk`.
    var mistLuminance: Double {
        guard let c = UIColor(self).cgColor.components, c.count >= 3 else { return 0.5 }
        func linear(_ v: CGFloat) -> Double {
            let x = Double(v)
            return x <= 0.03928 ? x / 12.92 : pow((x + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(c[0]) + 0.7152 * linear(c[1]) + 0.0722 * linear(c[2])
    }
}

extension Color {
    /// The accent as the app's **root tint** (`.tint`), which is where native controls take their
    /// colour from: the "Done" and the ⋯ in the bars, `Menu` texts, links.
    ///
    /// With the accent as is, the palette's yellow (`#FFEB3B`) makes all those controls
    /// unreadable on a light background. So:
    /// - in **light** mode, a very bright accent is darkened;
    /// - in **dark** mode, a very dull one (brown, blue-grey) is lightened.
    /// The rest stays untouched, Nextcloud blue included.
    ///
    /// Resolved according to the current appearance (dynamic `UIColor`), so switching between
    /// light and dark needs no recomputation. The fills Mist paints still use the untouched accent
    /// (`\.appAccent`); this is only for what the system tints.
    var mistControlTint: Color {
        let base = self
        return Color(UIColor { traits in
            let luminance = base.mistLuminance
            if traits.userInterfaceStyle == .dark {
                return UIColor(luminance < 0.12 ? base.mistShifted(0.35) : base)
            }
            return UIColor(luminance > 0.55 ? base.mistShifted(-0.48) : base)
        })
    }
}
