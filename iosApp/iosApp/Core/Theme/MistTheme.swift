import SwiftUI

// MARK: - Tokens

/// Dirección visual **«Mist»** del rediseño de iOS — lienzo `Apps iOS Mist.html` de Claude Design
/// (proyecto `019df306-2420-7818-96ca-738b41118141`, variante `mist` de `ios3.jsx`).
///
/// Pastel y escarcha: lavanda de fondo con tres manchas de color muy abiertas (melocotón arriba a
/// la izquierda, violeta arriba a la derecha, agua abajo), tarjetas de cristal grueso casi blanco
/// y radios muy grandes (32-34).
///
/// **El chrome nativo no entra aquí, y es a propósito.** El lienzo dibuja su propia barra de
/// navegación (`NavBar`/`Toolbar` de `ios4.jsx`) y su propia píldora de búsqueda (`Field`); la app
/// se queda con `NavigationStack`, `.toolbar` y `.searchable()` de iOS. Por eso el token `nav` del
/// lienzo NO está transcrito. `fieldBg` sí, pero para chips, segmented y cabeceras — nunca como
/// fondo de una búsqueda.
///
/// Regla que sostiene la sincronía con el lienzo: **ningún fichero fuera de éste escribe un color
/// o un radio a pelo.** Un token no se arregla solo en Swift; o cambia también en el lienzo, o no
/// cambia.
struct MistScheme {
    let isDark: Bool

    let canvas: Color
    let label: Color
    let secondary: Color
    let tertiary: Color
    let separator: Color
    // `tint` y `onTint` del lienzo NO se transcriben, a propósito (decisión del usuario,
    // 2026-09-11): **manda el acento que elige el usuario en Ajustes** (`\.appAccent`), y el
    // violeta de Mist (`#6541D8` / `#B49BFF`) no se usa. Se quitan del struct para que un uso
    // nuevo no compile, en vez de fiarlo a la memoria. La tinta sobre el acento se calcula con
    // `Color.mistOnColor`, porque el acento puede ser cualquier color —amarillo incluido—.

    /// Fondo de superficies menores: chips apagados, segmented, cabeceras de columna del kanban,
    /// canal de la barra de progreso. **No** es el fondo de una barra de búsqueda: ésa es nativa.
    let fieldBg: Color

    /// Tinte que va **encima** del material para llegar al blanco al 68 % del diseño: el
    /// `.ultraThinMaterial` solo no llega, y subirlo a `.regularMaterial` tapa el wash de detrás.
    let cardTint: Color
    /// Brillo del borde superior (el `inset 0 1px 0` del CSS) y borde de la tarjeta.
    let cardShine: Color
    let cardRim: Color
    let shadows: [MistShadow]

    // Colores de estado. `warn` en claro pasó de `#8F5400` a `#C2410C` el 2026-09-10: el marrón
    // no funcionaba sobre el cristal claro.
    let warn: Color
    let warnBg: Color
    let error: Color
    let errorBg: Color
    let ok: Color
    let okBg: Color

    /// Las seis parejas tonales `[fondo, texto]` para etiquetas, avatares e iconos de fila.
    let accents: [MistAccent: MistAccentPair]

    /// Manchas del fondo, en orden de pintado.
    let washes: [MistWash]

    func accent(_ a: MistAccent) -> MistAccentPair { accents[a] ?? accents[.lilac]! }

    // Radios y espaciados del lienzo.
    static let cardRadius: CGFloat = 34
    static let tileRadius: CGFloat = 32
    /// Radio de las cajas menores — la fila de «More apps», los grupos de accesos rápidos.
    static let smallRadius: CGFloat = 26
    static let tileGap: CGFloat = 12
    static let pad: CGFloat = 16
    static let headPad: CGFloat = 24

    // Geometría de la baldosa de app (`tilePad` / `tileDescMinH` del lienzo). El aire que sobra
    // bajo una descripción de una línea es intencionado: las dos columnas tienen que casar.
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
        // El material ya sale gris claro sobre el lienzo casi negro: tintar con más blanco lo convertía en
        // losas grises. Se oscurece con el propio lienzo para que el cristal quede apenas sobre el fondo.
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

/// Una mancha del fondo. `radius` va en fracción del ancho/alto de la pantalla y `fade` es la
/// parada donde el color ya es transparente, igual que el `radial-gradient` del CSS.
struct MistWash {
    let color: Color
    let center: UnitPoint
    let radius: CGSize
    let fade: Double
}

// MARK: - Fondo

/// El lavanda con las tres manchas. Va debajo de todo, y es lo que refracta el cristal.
struct MistBackground: View {
    @Environment(\.colorScheme) private var colorScheme

    /// Color propio de la pantalla, si lo tiene: el del tablero en el kanban. Ocupa el sitio de la
    /// mancha violeta —arriba a la derecha— con **su misma intensidad**; las otras dos no cambian.
    ///
    /// Desviación consciente del lienzo (2026-09-11, decisión del usuario): el lienzo pinta el
    /// tablero sobre el wash normal, y así se perdía el tinte por tablero que tenía la app
    /// (`BoardTintedBackgroundGradient`). No es un token: los tokens siguen siendo los del lienzo.
    var tint: Color? = nil

    /// Pinta su trozo de **un único fondo** que abarca todo el `NavigationSplitView`, en vez de uno
    /// propio. Sin esto, en el iPad cada panel pintaba sus manchas a su tamaño y se veía un corte
    /// seco en el separador (reportado 2026-09-25). Sólo tiene efecto si hay un `\.mistCanvas`
    /// puesto (ver `mistSharedCanvas(tint:)`); en el iPhone no lo hay y se comporta como siempre.
    var spansSplitView: Bool = false

    @Environment(\.mistCanvas) private var canvas

    /// La mancha que cede su color al `tint`: la violeta, la segunda en orden de pintado.
    private static let tintedWashIndex = 1

    var body: some View {
        GeometryReader { geo in
            if spansSplitView, let canvas, canvas.frame.width > 0 {
                // El fondo entero, desplazado para que a este panel le toque su parte.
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
                // El velo blanco de arriba: sin él las manchas llegan crudas hasta la barra.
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
        // La opacidad va dentro del color del token; se saca para dársela al tinte.
        return tint.opacity(Double(UIColor(wash.color).cgColor.alpha))
    }
}

/// El lienzo común de un `NavigationSplitView`: su marco en coordenadas globales y el tinte que
/// manda en todos los paneles. Ver `MistBackground.spansSplitView`.
struct MistCanvas: Equatable {
    var frame: CGRect
    var tint: Color?
}

/// `false` dentro de un split view (lo pone `mistSharedCanvas`): las sombras de las tarjetas caen
/// sólo hacia abajo, sin desbordar por los lados. Cada columna recorta lo que pasa del separador, y
/// la sombra lateral acumulada de las tarjetas dejaba ahí una franja más oscura con corte recto.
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
            // Cada columna recorta lo que pasa del separador: una sombra lateral que llegue hasta
            // ahí se corta en recto. Así las tarjetas sólo proyectan sombra hacia abajo.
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
    /// Un solo fondo Mist para todos los paneles de este contenedor (los que lo pidan con
    /// `MistBackground(spansSplitView: true)`), teñido con `tint`.
    func mistSharedCanvas(tint: Color?) -> some View {
        modifier(MistSharedCanvas(tint: tint))
    }
}

// MARK: - Superficie de cristal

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

/// La tarjeta de Mist: cristal grueso, borde con brillo arriba y sombra larga y suave.
extension View {
    func mistCard(radius: CGFloat = MistScheme.tileRadius) -> some View {
        modifier(MistCardSurface(radius: radius))
    }

    /// Con `sideSpill` a `false` la sombra se pinta en una capa aparte, recortada al ancho de la
    /// tarjeta: cae hacia abajo igual, pero no se sale por los lados. Ver `mistShadowSideSpill`.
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
                    // Quita la forma y deja sólo la sombra: la tarjeta es translúcida y se vería.
                    shape.fill(.black).blendMode(.destinationOut)
                }
                .compositingGroup()
                // Se funde en los 8 pt de cada lado: cortada en seco al ancho de la tarjeta, la
                // sombra dejaba una arista vertical. 8 pt no llegan al separador (el margen es 16).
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

// MARK: - Marca de app

/// El `tone: 'soft'` del lienzo: círculo con un degradado muy diluido del color de la app y el
/// glifo en el tono oscuro. Nada de squircle con gradiente saturado — eso es la dirección Aurora.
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

/// Los dos colores de cada app en el lienzo, más el tono del glifo en claro.
struct MistAppPalette {
    let from: Color
    let to: Color
    /// `to` oscurecido un 16 % (el `color-mix(… 84 %, #000)` del CSS). En oscuro se usa `from`.
    let glyph: Color

    init(from: String, to: String, glyph: String) {
        self.from = Color(hex: from)
        self.to = Color(hex: to)
        self.glyph = Color(hex: glyph)
    }
}

/// Vive aquí y no en `NextcloudApp` para que toda la dirección Mist quepa en un fichero.
///
/// Ojo: en el lienzo `APPS4` **intercambió los colores de Deck y Bookmarks** respecto a la primera
/// versión (`I2_APPS`). Deck pasa a violeta —la familia del propio Mist— y Bookmarks al azul.
extension NextcloudApp {
    var mistPalette: MistAppPalette {
        switch self {
        case .deck:      return MistAppPalette(from: "8E6BF5", to: "4B2CB0", glyph: "3F2594")
        case .bookmarks: return MistAppPalette(from: "5AA9F5", to: "0A6FD0", glyph: "085DAF")
        case .news:      return MistAppPalette(from: "FF8C78", to: "D6412A", glyph: "B43723")
        case .notes:     return MistAppPalette(from: "FFC24B", to: "D98A00", glyph: "B67400")
        default:         return MistAppPalette(from: "8E8E93", to: "636366", glyph: "53535A")
        }
    }
}

// MARK: - Superficie «hero»

extension Color {
    /// Mezcla el color hacia blanco (`amount` > 0) o hacia negro (`amount` < 0).
    ///
    /// Sirve para derivar las paradas del degradado del hero a partir del color que le pasa quien
    /// lo usa, en vez de clavar el violeta del lienzo: News tiñe «Starred» de naranja y Notes
    /// «Favorites» también, y con un violeta fijo perderían su distinción.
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

/// El fondo de las tarjetas destacadas: degradado del color propio de la sección, filo blanco
/// arriba y una mancha suave de luz arriba a la derecha. Es el `heroBg` del lienzo, generalizado.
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
    /// Tinta legible **encima** de este color, con el mismo criterio que el lienzo (`dOn`):
    /// luminancia > 0.45 → tinta oscura, si no blanco.
    ///
    /// Hace falta porque los colores de los tableros de Deck los elige el usuario y van del
    /// amarillo pálido al morado: un blanco fijo desaparece sobre los claros.
    var mistOnColor: Color {
        mistLuminance > 0.45 ? Color(hex: "231917") : .white
    }
}

extension Color {
    /// El acento usado como **tinta** (texto y glifos pequeños): igual en claro, aclarado en oscuro.
    ///
    /// El lienzo usaba en oscuro un violeta claro (`#B49BFF`) precisamente para que leyera sobre el
    /// cristal oscuro. Al mandar el acento del usuario (2026-09-11) ese tono se pierde, y el azul de
    /// Nextcloud (`#0082C9`) en un contador «999» sobre fondo oscuro no se leía — medido en el
    /// simulador. Para superficies (rellenos, láminas) se sigue usando el acento tal cual.
    ///
    /// Y al revés en claro: un acento muy luminoso (el amarillo de la paleta, `#FFEB3B`) como texto
    /// sobre blanco no se lee, así que se oscurece. Medido con el amarillo el 2026-09-11.
    func mistInk(dark: Bool) -> Color {
        if dark { return mistShifted(0.40) }
        return mistLuminance > 0.55 ? mistShifted(-0.48) : self
    }

    /// Como `mistInk`, pero para texto **suelto sobre el lienzo** con un color que elige el usuario
    /// (el de un tablero de Deck): en claro oscurece por pasos hasta luminancia ≤ 0,21, que es
    /// ≈3,5:1 contra el lavanda del fondo. El umbral de 0,55 de `mistInk` deja pasar verdes medios
    /// (`#4ECB7F`, luminancia 0,46 → 1,8:1) que no se leían en «Add Card» — medido el 2026-11-23.
    /// Los colores que ya cumplen (el azul de Nextcloud, 0,20) quedan intactos.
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

    /// Luminancia relativa WCAG (0 negro … 1 blanco). La comparten `mistOnColor` y `mistInk`.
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
    /// El acento como **tinte raíz** de la app (`.tint`), que es de donde sacan su color los
    /// controles nativos: el «Done» y el ⋯ de las barras, los textos de `Menu`, los enlaces.
    ///
    /// Con el acento tal cual, el amarillo de la paleta (`#FFEB3B`) dejaba todos esos controles
    /// **ilegibles sobre fondo claro** — medido el 2026-09-11; pasaba ya antes del rediseño. Aquí:
    /// - en **claro**, un acento muy luminoso se oscurece;
    /// - en **oscuro**, uno muy apagado (el marrón, el gris azulado) se aclara.
    /// El resto queda **intacto**, incluido el azul de Nextcloud, que es el que ve casi todo el mundo.
    ///
    /// Resuelve según la apariencia en cada momento (`UIColor` dinámico), así que cambiar entre
    /// claro y oscuro no necesita recalcular nada. Los rellenos que pinta Mist siguen usando el
    /// acento sin tocar (`\.appAccent`); esto es sólo para lo que el sistema tiñe.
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
