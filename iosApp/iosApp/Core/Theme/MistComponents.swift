import SwiftUI

/// Los primitivos de contenido de la dirección **Mist**, transcritos del lienzo
/// (`GroupLabel`, `Inset`, `SetRow4`, `Chip` de `ios4.jsx` / `ios4-settings.jsx`).
///
/// Los colores y las medidas salen todos de `MistScheme`: aquí no se escribe ni un hex ni un radio
/// suelto. Lo que el lienzo dibuja como chrome nativo —barra, botones de barra, búsqueda— no está
/// aquí ni lo va a estar: eso lo pone iOS.

// MARK: - Cabecera de grupo

/// El `GroupLabel`: mayúsculas pequeñas sobre el grupo, sin caja. Admite algo a la derecha —el
/// lienzo lo usa para el «Show/Hide» de los tableros archivados y para los contadores.
struct MistGroupLabel<Trailing: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    @ViewBuilder var trailing: () -> Trailing

    init(_ text: String, @ViewBuilder trailing: @escaping () -> Trailing) {
        self.text = text
        self.trailing = trailing
    }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        return HStack(alignment: .firstTextBaseline) {
            Text(text.uppercased())
                .font(.system(size: 11, weight: .semibold))
                .tracking(0.7)
                .foregroundStyle(s.secondary)
            Spacer(minLength: 8)
            trailing()
        }
        .padding(.leading, MistScheme.pad + 8)
        .padding(.trailing, MistScheme.pad + 8)
        .padding(.bottom, 8)
    }
}

extension MistGroupLabel where Trailing == EmptyView {
    init(_ text: String) {
        self.init(text) { EmptyView() }
    }
}

// MARK: - Grupo

/// El `Inset`: la tarjeta de cristal que agrupa filas, ya con su margen lateral.
struct MistGroup<Content: View>: View {
    var radius: CGFloat = MistScheme.cardRadius
    @ViewBuilder var content: () -> Content

    var body: some View {
        VStack(spacing: 0) { content() }
            .frame(maxWidth: .infinity)
            .mistCard(radius: radius)
            .padding(.horizontal, MistScheme.pad)
    }
}

// MARK: - Fila

/// El cuadradito de color que abre cada fila (34×34, radio 11 en el lienzo).
struct MistIconTile: View {
    @Environment(\.colorScheme) private var colorScheme
    let systemImage: String
    var accent: MistAccent = .lilac
    var danger: Bool = false
    /// Color libre en lugar de una pareja del lienzo: el de una etiqueta de Deck, que lo elige el
    /// usuario. Lámina diluida y glifo con `mistInk`, igual que las parejas.
    var color: Color? = nil
    var size: CGFloat = 34

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let pair: MistAccentPair = if danger {
            MistAccentPair(bg: s.errorBg, fg: s.error)
        } else if let color {
            MistAccentPair(bg: color.opacity(s.isDark ? 0.24 : 0.16), fg: color.mistInk(dark: s.isDark))
        } else {
            s.accent(accent)
        }
        Image(systemName: systemImage)
            .font(.system(size: round(size * 0.50), weight: .medium))
            .foregroundStyle(pair.fg)
            .frame(width: size, height: size)
            .background {
                RoundedRectangle(cornerRadius: size * 0.32, style: .continuous).fill(pair.bg)
            }
    }
}

/// Avatar de persona: la inicial sobre una pareja tonal, del tamaño de `MistIconTile` para que las
/// filas de personas casen con las de icono.
struct MistAvatar: View {
    @Environment(\.colorScheme) private var colorScheme
    let name: String
    var accent: MistAccent = .sky
    var size: CGFloat = 34

    var body: some View {
        let pair = MistScheme.current(colorScheme).accent(accent)
        Text(name.first.map { String($0).uppercased() } ?? "?")
            .font(.system(size: round(size * 0.44), weight: .semibold))
            .foregroundStyle(pair.fg)
            .frame(width: size, height: size)
            .background(Circle().fill(pair.bg))
    }
}

/// El `SetRow4`: icono, título, subtítulo y lo que vaya al final.
///
/// La hairline va metida 62 pt —no de lado a lado— para que arranque bajo el texto y no bajo el
/// icono, que es como separa iOS sus listas agrupadas.
struct MistRow<Trailing: View>: View {
    @Environment(\.colorScheme) private var colorScheme

    let title: String
    var subtitle: String?
    var systemImage: String
    var accent: MistAccent = .lilac
    /// Color libre para el cuadradito (ver `MistIconTile.color`).
    var tileColor: Color?
    /// Si llega, la fila abre con el avatar de esa persona en vez del cuadradito de icono.
    var avatar: String?
    var danger: Bool = false
    var isLast: Bool = false
    /// Identificadores para XCUITest. Van en los `Text`, no en la fila: las suites los buscan con
    /// `app.staticTexts[...]`. Mismo par que el row de Android (`titleTestTag`/`subtitleTestTag`).
    var titleIdentifier: String?
    var subtitleIdentifier: String?
    var action: (() -> Void)?
    /// Acción al tocar el icono, el texto o el hueco — **todo menos lo de la derecha**. Es para
    /// filas cuyo `trailing` ya es un control (un interruptor): con `action` la fila entera sería
    /// un botón y el control quedaría debajo. No se combina con `action`.
    var labelAction: (() -> Void)?
    @ViewBuilder var trailing: () -> Trailing

    init(title: String,
         subtitle: String? = nil,
         systemImage: String,
         accent: MistAccent = .lilac,
         tileColor: Color? = nil,
         avatar: String? = nil,
         danger: Bool = false,
         isLast: Bool = false,
         titleIdentifier: String? = nil,
         subtitleIdentifier: String? = nil,
         action: (() -> Void)? = nil,
         labelAction: (() -> Void)? = nil,
         @ViewBuilder trailing: @escaping () -> Trailing) {
        self.title = title
        self.subtitle = subtitle
        self.systemImage = systemImage
        self.accent = accent
        self.tileColor = tileColor
        self.avatar = avatar
        self.danger = danger
        self.isLast = isLast
        self.titleIdentifier = titleIdentifier
        self.subtitleIdentifier = subtitleIdentifier
        self.action = action
        self.labelAction = labelAction
        self.trailing = trailing
    }

    var body: some View {
        if let action {
            Button(action: action) { content }
                .buttonStyle(MistRowStyle())
        } else {
            content
        }
    }

    private var content: some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 13) {
            label
            trailing()
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .frame(minHeight: 58)
        .contentShape(Rectangle())
        .overlay(alignment: .bottom) {
            if !isLast {
                Rectangle()
                    .fill(s.separator)
                    .frame(height: 0.5)
                    .padding(.leading, 62)
            }
        }
    }

    /// Icono, textos y el hueco hasta lo de la derecha — la zona de `labelAction`.
    @ViewBuilder
    private var label: some View {
        let s = MistScheme.current(colorScheme)
        let row = HStack(spacing: 13) {
            if let avatar {
                MistAvatar(name: avatar, accent: accent)
            } else {
                MistIconTile(systemImage: systemImage, accent: accent, danger: danger, color: tileColor)
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 17))
                    .foregroundStyle(danger ? s.error : s.label)
                    .multilineTextAlignment(.leading)
                    .accessibilityIdentifier(titleIdentifier ?? "")
                if let subtitle {
                    Text(subtitle)
                        .font(.system(size: 13))
                        .foregroundStyle(s.secondary)
                        .multilineTextAlignment(.leading)
                        .lineLimit(1)
                        // `.tail` y no `.middle`: si no cabe se prefiere perder el final (puerto,
                        // ruta) y conservar el host, que es lo que identifica al servidor.
                        .truncationMode(.tail)
                        .accessibilityIdentifier(subtitleIdentifier ?? "")
                }
            }

            Spacer(minLength: 8)
        }
        // Condicional a propósito: un `onTapGesture` vacío se comería el toque del `Button` de
        // `action`.
        if let labelAction {
            row.contentShape(Rectangle()).onTapGesture(perform: labelAction)
        } else {
            row
        }
    }
}

extension MistRow where Trailing == EmptyView {
    init(title: String,
         subtitle: String? = nil,
         systemImage: String,
         accent: MistAccent = .lilac,
         tileColor: Color? = nil,
         avatar: String? = nil,
         danger: Bool = false,
         isLast: Bool = false,
         titleIdentifier: String? = nil,
         subtitleIdentifier: String? = nil,
         action: (() -> Void)? = nil) {
        self.init(title: title, subtitle: subtitle, systemImage: systemImage, accent: accent,
                  tileColor: tileColor, avatar: avatar, danger: danger, isLast: isLast, titleIdentifier: titleIdentifier,
                  subtitleIdentifier: subtitleIdentifier, action: action) { EmptyView() }
    }
}

/// Fila con interruptor. **Conmuta la fila entera**, no sólo el interruptor: con un `Toggle` fuera
/// de un `Form`, tocar el texto no hace nada, y en el login eso se leyó como «cuesta pincharlo»
/// (2026-09-11). El interruptor queda fuera de la zona de `labelAction`, así que no conmuta dos veces.
struct MistToggleRow: View {
    let title: String
    var subtitle: String? = nil
    let systemImage: String
    var accent: MistAccent = .lilac
    var isLast: Bool = false
    @Binding var isOn: Bool

    var body: some View {
        MistRow(title: title, subtitle: subtitle, systemImage: systemImage, accent: accent,
                isLast: isLast, labelAction: { withAnimation { isOn.toggle() } }) {
            Toggle(title, isOn: $isOn).labelsHidden()
        }
    }
}

/// El pie de un grupo: la nota que explica el grupo, debajo de la tarjeta — el footer de un `Form`.
struct MistGroupFooter: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String

    init(_ text: String) { self.text = text }

    var body: some View {
        Text(text)
            .font(.system(size: 13))
            .foregroundStyle(MistScheme.current(colorScheme).secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, MistScheme.pad + 8)
            .padding(.top, 8)
    }
}

private struct MistRowStyle: ButtonStyle {
    @Environment(\.colorScheme) private var colorScheme

    func makeBody(configuration: Configuration) -> some View {
        let dark = colorScheme == .dark
        return configuration.label
            .background(configuration.isPressed
                        ? (dark ? Color.white.opacity(0.07) : Color.black.opacity(0.04))
                        : Color.clear)
            .animation(.easeOut(duration: 0.14), value: configuration.isPressed)
    }
}

// MARK: - Chip

/// El `Chip` tonal: etiquetas, contadores y marcas cortas.
struct MistChip: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    var accent: MistAccent = .lilac

    init(_ text: String, accent: MistAccent = .lilac) {
        self.text = text
        self.accent = accent
    }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let pair = s.accent(accent)
        Text(text)
            .font(.system(size: 13, weight: .medium))
            .foregroundStyle(pair.fg)
            .padding(.horizontal, 11)
            .padding(.vertical, 4)
            .background(Capsule().fill(pair.bg))
            .overlay { Capsule().strokeBorder(s.cardRim, lineWidth: 0.5) }
    }
}

/// El chevron de «esto lleva a algún sitio».
struct MistDisclosure: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Image(systemName: "chevron.right")
            .font(.system(size: 14, weight: .semibold))
            .foregroundStyle(MistScheme.current(colorScheme).tertiary)
    }
}

// MARK: - Tarjeta destacada

/// El hero del lienzo: la cifra manda. Kicker arriba, el número en grande, la frase al lado y el
/// chevron en un botón redondo. Es la variante «number» — la de fila con chevron sigue viviendo en
/// `AppHeroFilterCard`, que la usan Deck y News.
struct MistHeroCard: View {
    let kicker: String
    let count: Int
    let subtitle: String
    let systemImage: String
    let tint: Color
    var isSelected: Bool = false
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: MistScheme.cardRadius, style: .continuous)
        return Button(action: action) {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 10) {
                    Image(systemName: systemImage)
                        .font(.system(size: 17, weight: .semibold))
                    Text(kicker.uppercased())
                        .font(.system(size: 11, weight: .semibold))
                        .tracking(0.5)
                }
                .foregroundStyle(.white.opacity(0.88))

                HStack(alignment: .bottom, spacing: 10) {
                    Text("\(count)")
                        .font(.system(size: 44, weight: .bold))
                        .tracking(-2)
                        .foregroundStyle(.white)
                    Text(subtitle)
                        .font(.system(size: 15))
                        .foregroundStyle(.white.opacity(0.84))
                        .padding(.bottom, 6)

                    Spacer(minLength: 8)

                    Image(systemName: "chevron.right")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(width: 34, height: 34)
                        .background(Circle().fill(.white.opacity(0.20)))
                        .padding(.bottom, 2)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 18)
            .padding(.bottom, 17)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background { MistHeroSurface(tint: tint) }
            .overlay {
                shape.strokeBorder(isSelected ? Color.white.opacity(0.9) : .clear, lineWidth: 2)
            }
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Tarjeta de acceso rápido

/// La celda de la rejilla de «Quick access»: círculo de color con el glifo, etiqueta corta y, si
/// lo hay, el contador. Va en rejilla de dos columnas, así que la etiqueta tiene que ser breve.
struct MistQuickCard: View {
    @Environment(\.colorScheme) private var colorScheme
    let title: String
    let systemImage: String
    let tint: Color
    var count: Int? = nil
    var isSelected: Bool = false
    let action: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
        return Button(action: action) {
            HStack(spacing: 11) {
                Image(systemName: systemImage)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(tint)
                    .frame(width: 30, height: 30)
                    .background(Circle().fill(tint.opacity(s.isDark ? 0.24 : 0.13)))

                Text(title)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(s.label)
                    .lineLimit(1)

                Spacer(minLength: 4)

                if let count, count > 0 {
                    Text("\(count)")
                        .font(.system(size: 13))
                        .foregroundStyle(s.tertiary)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 13)
            .frame(maxWidth: .infinity, alignment: .leading)
            .mistCard(radius: 22)
            .overlay {
                shape.strokeBorder(isSelected ? tint : .clear, lineWidth: 1.5)
            }
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Fila de glifo

/// La otra forma de fila del lienzo: sin cuadradito de color, con el glifo en una columna de 24.
/// Es la que usan «Manage» y las carpetas.
struct MistGlyphRow<Trailing: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent

    let title: String
    var systemImage: String
    var glyphColor: Color?
    var glyphSize: CGFloat = 19
    var isSelected: Bool = false
    var selectionColor: Color?
    /// La hairline va ARRIBA, no abajo: dentro de un grupo la primera fila no la lleva y así no
    /// queda una línea pegada al borde redondeado de la tarjeta.
    var showsTopSeparator: Bool = true
    var leadingInset: CGFloat = 0
    var action: (() -> Void)?
    @ViewBuilder var trailing: () -> Trailing

    init(title: String,
         systemImage: String,
         glyphColor: Color? = nil,
         glyphSize: CGFloat = 19,
         isSelected: Bool = false,
         selectionColor: Color? = nil,
         showsTopSeparator: Bool = true,
         leadingInset: CGFloat = 0,
         action: (() -> Void)? = nil,
         @ViewBuilder trailing: @escaping () -> Trailing) {
        self.title = title
        self.systemImage = systemImage
        self.glyphColor = glyphColor
        self.glyphSize = glyphSize
        self.isSelected = isSelected
        self.selectionColor = selectionColor
        self.showsTopSeparator = showsTopSeparator
        self.leadingInset = leadingInset
        self.action = action
        self.trailing = trailing
    }

    var body: some View {
        if let action {
            Button(action: action) { content }.buttonStyle(.plain)
        } else {
            content
        }
    }

    private var content: some View {
        let s = MistScheme.current(colorScheme)
        let selected = selectionColor ?? accent
        return HStack(spacing: 13) {
            Image(systemName: systemImage)
                .font(.system(size: glyphSize))
                .foregroundStyle(isSelected ? selected.mistInk(dark: s.isDark)
                                            : (glyphColor ?? s.secondary))
                .frame(width: 24)
            Text(title)
                .font(.system(size: 17))
                .foregroundStyle(isSelected ? selected.mistInk(dark: s.isDark) : s.label)
                .lineLimit(1)
                .truncationMode(.tail)
            Spacer(minLength: 8)
            trailing()
        }
        .padding(.leading, 18 + leadingInset)
        .padding(.trailing, 14)
        .padding(.vertical, 13)
        .frame(minHeight: 52)
        .background(isSelected ? selected.opacity(0.10) : .clear)
        .contentShape(Rectangle())
        .overlay(alignment: .top) {
            if showsTopSeparator {
                Rectangle()
                    .fill(s.separator)
                    .frame(height: 0.5)
                    .padding(.leading, 55 + leadingInset)
            }
        }
    }
}

extension MistGlyphRow where Trailing == EmptyView {
    init(title: String,
         systemImage: String,
         glyphColor: Color? = nil,
         glyphSize: CGFloat = 19,
         isSelected: Bool = false,
         selectionColor: Color? = nil,
         showsTopSeparator: Bool = true,
         leadingInset: CGFloat = 0,
         action: (() -> Void)? = nil) {
        self.init(title: title, systemImage: systemImage, glyphColor: glyphColor,
                  glyphSize: glyphSize, isSelected: isSelected, selectionColor: selectionColor,
                  showsTopSeparator: showsTopSeparator, leadingInset: leadingInset,
                  action: action) { EmptyView() }
    }
}

/// El contador tonal (`I2Count`): la cifra en el color de la sección sobre una lámina del mismo.
struct MistCount: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let value: Int
    var tint: Color?

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let t = tint ?? accent
        // La cifra real, sin tope en «999+» (decisión del usuario, 2026-09-25).
        Text(value.formatted())
            .font(.system(size: 13, weight: .semibold))
            .foregroundStyle(t.mistInk(dark: s.isDark))
            .padding(.horizontal, 8)
            .padding(.vertical, 2)
            .background(Capsule().fill(t.opacity(s.isDark ? 0.22 : 0.11)))
    }
}

// MARK: - Insignia de sitio

/// La insignia del lienzo: la inicial del dominio sobre una lámina de color.
///
/// Bookmarks **no tiene favicons** —`FaviconAsyncImage` sólo lo usa News, y la fila pintaba un
/// globo idéntico para todos—, así que el color se deriva del propio dominio: el mismo sitio sale
/// siempre del mismo tono y la lista deja de ser una columna de iconos iguales.
struct MistSiteBadge: View {
    @Environment(\.colorScheme) private var colorScheme
    let host: String
    var size: CGFloat = 40

    private static let palette: [MistAccent] = [.sky, .lilac, .coral, .sage, .gold, .rose]

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let clean = Self.cleanHost(host)
        let pair = s.accent(Self.palette[Self.bucket(clean)])
        return Text(clean.first.map { String($0).uppercased() } ?? "?")
            .font(.system(size: round(size * 0.40), weight: .semibold))
            .foregroundStyle(pair.fg)
            .frame(width: size, height: size)
            .background {
                RoundedRectangle(cornerRadius: size * 0.30, style: .continuous).fill(pair.bg)
            }
    }

    /// El dominio a secas: sin esquema, sin ruta y sin los prefijos que no distinguen nada.
    static func cleanHost(_ url: String) -> String {
        var h = url.lowercased()
        for scheme in ["https://", "http://"] where h.hasPrefix(scheme) {
            h = String(h.dropFirst(scheme.count))
            break
        }
        if let slash = h.firstIndex(of: "/") { h = String(h[h.startIndex..<slash]) }
        for prefix in ["www.", "gist.", "paste.", "m."] where h.hasPrefix(prefix) {
            h = String(h.dropFirst(prefix.count))
            break
        }
        return h
    }

    /// Hash propio y estable. `hashValue` de Swift lleva una semilla aleatoria por proceso, así
    /// que con él cada marcador cambiaría de color al reabrir la app.
    private static func bucket(_ s: String) -> Int {
        var acc = 5381
        for byte in s.utf8 { acc = (acc &* 33 &+ Int(byte)) & 0xFFFFFF }
        return acc % palette.count
    }
}

/// La línea de datos bajo el título: trozos separados por un punto medio apagado.
struct MistMetaLine: View {
    @Environment(\.colorScheme) private var colorScheme
    let parts: [String]

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let items = parts.filter { !$0.isEmpty }
        return HStack(spacing: 7) {
            ForEach(Array(items.enumerated()), id: \.offset) { index, part in
                if index > 0 {
                    Text("·").foregroundStyle(s.tertiary).fixedSize()
                }
                Text(part)
                    .foregroundStyle(s.secondary)
                    .lineLimit(1)
                    .truncationMode(.tail)
                    // Sólo el primer trozo —el dominio— cede sitio. Sin esto los trozos cortos
                    // («1 click») se llevaban su parte y el dominio se truncaba con hueco de sobra
                    // a la derecha.
                    .fixedSize(horizontal: index > 0, vertical: false)
            }
        }
        .font(.system(size: 13))
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - Segmented

/// El `Segmented` del lienzo: píldora con el indicador deslizante. Sustituye a las pestañas con
/// subrayado en el detalle de card.
struct MistSegmented<Item: Hashable>: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let items: [Item]
    @Binding var selection: Item
    let title: (Item) -> String
    /// Contador opcional junto al título — el lienzo no lo tiene, la app sí (ficheros, comentarios).
    var badge: (Item) -> Int = { _ in 0 }
    var tint: Color?

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let accentColor = tint ?? accent
        return GeometryReader { geo in
            let slot = items.isEmpty ? geo.size.width : geo.size.width / CGFloat(items.count)
            let index = CGFloat(items.firstIndex(of: selection) ?? 0)
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(s.isDark ? Color.white.opacity(0.14) : Color.white)
                    .shadow(color: s.isDark ? .clear : Color(hex: "462D8C").opacity(0.14),
                            radius: 3, y: 2)
                    .padding(2)
                    .frame(width: slot)
                    .offset(x: index * slot)
                    .animation(.spring(response: 0.32, dampingFraction: 0.85), value: selection)

                HStack(spacing: 0) {
                    ForEach(items, id: \.self) { item in
                        Button {
                            selection = item
                        } label: {
                            HStack(spacing: 4) {
                                Text(title(item))
                                    .font(.system(size: 13,
                                                  weight: item == selection ? .semibold : .regular))
                                let count = badge(item)
                                if count > 0 {
                                    Text("\(count)")
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundStyle(item == selection ? accentColor.mistInk(dark: s.isDark) : s.tertiary)
                                }
                            }
                            .foregroundStyle(item == selection ? s.label : s.secondary)
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .frame(height: 36)
        .background(Capsule().fill(s.fieldBg))
        .overlay { Capsule().strokeBorder(s.cardRim, lineWidth: 0.5) }
    }
}

// MARK: - Botón ⋯

/// El ⋯ que ocupa el sitio del chevron: **mismo hueco visible** (22 pt) para no robar ancho al
/// nombre de la fila, pero con una diana de ~38 pt por el `contentShape` ensanchado.
///
/// Nace en la barra lateral de News (2026-09-11): el menú del feed en pulsación larga no se
/// descubría, y un ⋯ de 36 pt más el chevron volvía a truncar los nombres en el iPad.
struct MistMoreMenu<Content: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    @ViewBuilder var content: () -> Content

    var body: some View {
        Menu {
            content()
        } label: {
            Image(systemName: "ellipsis")
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(MistScheme.current(colorScheme).tertiary)
                .frame(width: 22, height: 36)
                .contentShape(Rectangle().inset(by: -8))
        }
        .menuStyle(.button)
        .buttonStyle(.plain)
    }
}

// MARK: - Píldora «Add …»

/// La píldora de «añadir» del lienzo (`06 — Deck · Card`: «Add start date», «Add colour»): un
/// atributo que no está puesto no ocupa una fila entera diciendo «None», se ofrece como acción.
struct MistAddPill: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let title: String

    init(_ title: String) { self.title = title }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 7) {
            Image(systemName: "plus")
                .font(.system(size: 12, weight: .bold))
            Text(title)
                .font(.system(size: 13, weight: .medium))
        }
        .foregroundStyle(accent.mistInk(dark: s.isDark))
        .padding(.horizontal, 16)
        .frame(height: 36)
        .background(Capsule().fill(s.fieldBg))
        .overlay { Capsule().strokeBorder(s.cardRim, lineWidth: 0.5) }
        .contentShape(Capsule())
    }
}
