import SwiftUI
import ComposeApp

/// What a category is drawn with: a symbol, or the emoji the user chose in the web.
struct CategoryStyle {
    enum Glyph: Equatable {
        case symbol(String)
        case emoji(String)
    }

    let glyph: Glyph
    let accent: MistAccent

    /// The symbol, where only one fits. An emoji goes with the text.
    var systemImage: String? {
        if case .symbol(let name) = glyph { return name }
        return nil
    }

    /// The names of the server, which are the ones of Material Design Icons, in the order they are offered.
    static let icons: [(name: String, systemImage: String)] = [
        ("map-marker", "mappin.and.ellipse"),
        ("silverware-fork-knife", "fork.knife"),
        ("food", "takeoutbag.and.cup.and.straw.fill"),
        ("coffee", "cup.and.saucer.fill"),
        ("glass-wine", "wineglass.fill"),
        ("home-city", "building.2.fill"),
        ("tent", "tent.fill"),
        ("beach", "beach.umbrella.fill"),
        ("pool", "figure.pool.swim"),
        ("spa", "leaf.fill"),
        ("pine-tree", "tree.fill"),
        ("waterfall", "water.waves"),
        ("image-filter-hdr", "mountain.2.fill"),
        ("binoculars", "binoculars.fill"),
        ("church", "bell.fill"),
        ("bank", "building.columns"),
        ("camera", "camera.fill"),
        ("ferry", "ferry.fill"),
        ("car", "car.fill"),
        ("bike", "bicycle"),
        ("ski", "figure.skiing.downhill"),
        ("star", "star.fill"),
        ("heart", "heart.fill"),
        ("flag", "flag.fill")
    ]

    /// The accents that can be chosen here, with the word each one is saved as.
    static let colors: [(name: String, accent: MistAccent)] = [
        ("orange", .coral), ("amber", .gold), ("green", .sage), ("blue", .sky), ("purple", .lilac), ("pink", .rose)
    ]

    /// The server has more colours than the app: each one is drawn with the nearest accent.
    private static func accent(of color: String) -> MistAccent {
        if let known = colors.first(where: { $0.name == color }) { return known.accent }
        switch color {
        case "teal": return .sage
        case "olive": return .gold
        case "red", "brown": return .coral
        default: return .lilac
        }
    }

    static let general = CategoryStyle(glyph: .symbol("mappin.and.ellipse"), accent: .coral)
    static let home = CategoryStyle(glyph: .symbol("house.fill"), accent: .gold)

    init(glyph: Glyph, accent: MistAccent) {
        self.glyph = glyph
        self.accent = accent
    }

    init(icon: String, color: String) {
        let symbol = Self.icons.first { $0.name == icon }?.systemImage
        // A name the app does not know is a word; an emoji is not.
        let isEmoji = symbol == nil && !icon.isBlank && !icon.unicodeScalars.contains { $0.isASCII }
        glyph = isEmoji ? .emoji(icon) : .symbol(symbol ?? "mappin.and.ellipse")
        accent = Self.accent(of: color)
    }

    init(_ category: BuiltInCategory) {
        switch category {
        case .place: self.init(glyph: .symbol("building.columns.fill"), accent: .gold)
        case .hotel: self.init(glyph: .symbol("bed.double.fill"), accent: .lilac)
        case .tour: self.init(glyph: .symbol("safari.fill"), accent: .sky)
        case .route: self.init(glyph: .symbol("figure.hiking"), accent: .sage)
        default: self = .general
        }
    }
}

extension CategoryLook {
    var style: CategoryStyle {
        if let custom { return CategoryStyle(icon: custom.icon, color: custom.color) }
        return CategoryStyle(builtIn ?? .general)
    }

    var name: String {
        if let custom { return custom.name }
        switch builtIn ?? .general {
        case .place: return String(localized: "Place")
        case .hotel: return String(localized: "Hotel")
        case .tour: return String(localized: "Tour")
        case .route: return String(localized: "Route")
        default: return String(localized: "General")
        }
    }

    /// The ones every Tripbook has and then the user's.
    static func all(with categories: [PlaceCategory]) -> [CategoryLook] {
        BuiltInCategory.entries.map { CategoryLook(builtIn: $0, custom: nil) }
            + categories.map { CategoryLook(builtIn: nil, custom: $0) }
    }
}

extension TripDay {
    var accent: MistAccent { .ofDay(Int(number)) }
}

extension MistAccent {
    /// The colour of a day, the same one in its chip, its stops, its way and its pins. From the seventh on they repeat:
    /// that is why the number of the day always goes with it.
    static func ofDay(_ number: Int) -> MistAccent {
        let accents: [MistAccent] = [.coral, .sky, .sage, .lilac, .gold, .rose]
        return accents[max(0, number - 1) % accents.count]
    }
}

// MARK: - Views

/// The icon of a category, without anything behind it. It says nothing to VoiceOver: its name is always beside it.
struct CategoryGlyph: View {
    let style: CategoryStyle
    let size: CGFloat
    let color: Color

    var body: some View {
        Group {
            switch style.glyph {
            case .symbol(let name):
                Image(systemName: name)
                    .font(.system(size: size, weight: .semibold))
                    .foregroundStyle(color)
            case .emoji(let emoji):
                Text(verbatim: emoji).font(.system(size: size))
            }
        }
        .accessibilityHidden(true)
    }
}

/// The icon of a category on a circle of its colour.
struct CategoryMark: View {
    @Environment(\.colorScheme) private var colorScheme
    let style: CategoryStyle
    var size: CGFloat = 36
    /// On a background of its own colour it is seen turned around.
    var isInverted = false

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let pair = isInverted ? s.inkPair(style.accent) : s.accent(style.accent)
        CategoryGlyph(style: style, size: round(size * 0.46), color: pair.fg)
            .frame(width: size, height: size)
            .background { MistSolidCircle(color: pair.bg) }
    }
}
