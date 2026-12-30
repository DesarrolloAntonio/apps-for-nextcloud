import SwiftUI

/// The content primitives of the **Mist** style: group headers, glass groups, rows, chips.
///
/// Colours and sizes come from `MistScheme`; avoid hex values and loose radii here. The native
/// chrome (bar, bar buttons, search) has no primitive because iOS provides it.

// MARK: - Group header

/// Small caps above the group, no box. It accepts something on the right, such as the "Show/Hide" of
/// archived boards or a counter.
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

// MARK: - Group

/// The glass card that groups rows, with its side margin already applied.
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

// MARK: - Row

/// The small coloured square that opens each row.
struct MistIconTile: View {
    @Environment(\.colorScheme) private var colorScheme
    let systemImage: String
    var accent: MistAccent = .lilac
    var danger: Bool = false
    /// Free colour instead of one of the tonal pairs: the colour of a Deck label, which the user picks.
    /// Diluted sheet and glyph in `mistInk`, like the pairs.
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
            // It always goes with its text, and a tick alone is read as "selected".
            .accessibilityHidden(true)
    }
}

/// Person avatar: the initial on a tonal pair, the size of `MistIconTile` so that person rows line
/// up with icon rows.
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

/// Icon, title, subtitle and whatever goes at the end.
///
/// The hairline is inset 62 pt (not edge to edge) so that it starts under the text and not under
/// the icon, which is how iOS separates its grouped lists.
struct MistRow<Trailing: View>: View {
    @Environment(\.colorScheme) private var colorScheme

    let title: String
    var subtitle: String?
    var systemImage: String
    var accent: MistAccent = .lilac
    /// Free colour for the small square (see `MistIconTile.color`).
    var tileColor: Color?
    /// If set, the row opens with that person's avatar instead of the icon square.
    var avatar: String?
    var danger: Bool = false
    var isLast: Bool = false
    /// Identifiers for XCUITest. They go on the `Text`s, not on the row: the suites look them up with
    /// `app.staticTexts[...]`. Same pair as the Android row (`titleTestTag`/`subtitleTestTag`).
    var titleIdentifier: String?
    var subtitleIdentifier: String?
    var action: (() -> Void)?
    /// Action when tapping the icon, the text or the gap: **everything except the trailing part**. It is for
    /// rows whose `trailing` is already a control (a switch): with `action` the whole row would be
    /// a button and the control would end up underneath. Not combined with `action`.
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

    /// Icon, texts and the gap up to the trailing part: the `labelAction` area.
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
                        // `.tail` and not `.middle`: when it does not fit, losing the end (port,
                        // path) and keeping the host is preferred, since the host identifies the server.
                        .truncationMode(.tail)
                        .accessibilityIdentifier(subtitleIdentifier ?? "")
                }
            }

            Spacer(minLength: 8)
        }
        // Conditional on purpose: an empty `onTapGesture` would swallow the `Button` tap of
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

/// Row with a switch. It toggles the whole row, not only the switch: with a `Toggle` outside a
/// `Form`, tapping the text does nothing. The switch sits outside the `labelAction` area, so it
/// does not toggle twice.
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

/// The footer of a group: the note that explains the group, below the card, like the footer of a `Form`.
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

/// The tonal `Chip`: labels, counters and short marks.
struct MistChip: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    var accent: MistAccent = .lilac
    var systemImage: String?

    init(_ text: String, accent: MistAccent = .lilac, systemImage: String? = nil) {
        self.text = text
        self.accent = accent
        self.systemImage = systemImage
    }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let pair = s.accent(accent)
        HStack(spacing: 5) {
            if let systemImage { Image(systemName: systemImage).accessibilityHidden(true) }
            Text(text)
        }
            .font(.system(size: 13, weight: .medium))
            .foregroundStyle(pair.fg)
            .padding(.horizontal, 11)
            .padding(.vertical, 4)
            .background(Capsule().fill(pair.bg))
            .overlay { Capsule().strokeBorder(s.cardRim, lineWidth: 0.5) }
    }
}

/// The "this leads somewhere" chevron.
struct MistDisclosure: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Image(systemName: "chevron.right")
            .font(.system(size: 14, weight: .semibold))
            .foregroundStyle(MistScheme.current(colorScheme).tertiary)
    }
}

// MARK: - Featured card

/// Card led by a figure: kicker on top, the number big, the phrase beside it and the chevron in a
/// round button. The variant without a big number is `AppHeroFilterCard`.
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

// MARK: - Quick access card

/// The cell of the "Quick access" grid: coloured circle with the glyph, a short label and, if there
/// is one, the counter. It sits in a two-column grid, so the label has to be short.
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

// MARK: - Glyph row

/// The other row shape: no coloured square, with the glyph in a 24-wide column. "Manage" and the
/// folders use it.
struct MistGlyphRow<Trailing: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent

    let title: String
    var systemImage: String
    /// In the place of the glyph, a small round picture.
    var picture: AnyView?
    var glyphColor: Color?
    var glyphSize: CGFloat = 19
    var isSelected: Bool = false
    var selectionColor: Color?
    /// The hairline goes on TOP, not below: inside a group the first row does not have one, so no
    /// line is left stuck to the rounded edge of the card.
    var showsTopSeparator: Bool = true
    var leadingInset: CGFloat = 0
    var action: (() -> Void)?
    @ViewBuilder var trailing: () -> Trailing

    init(title: String,
         systemImage: String,
         picture: AnyView? = nil,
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
        self.picture = picture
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
            Group {
                if let picture {
                    picture
                        .frame(width: 32, height: 32)
                        .clipShape(Circle())
                        .padding(.horizontal, -4)
                } else {
                    Image(systemName: systemImage)
                        .font(.system(size: glyphSize))
                        .foregroundStyle(isSelected ? selected.mistInk(dark: s.isDark)
                                                    : (glyphColor ?? s.secondary))
                }
            }
            .frame(width: 24)
            // The title says it. Some glyphs also say something of their own: a tick, that the row is selected.
            .accessibilityHidden(true)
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
         picture: AnyView? = nil,
         glyphColor: Color? = nil,
         glyphSize: CGFloat = 19,
         isSelected: Bool = false,
         selectionColor: Color? = nil,
         showsTopSeparator: Bool = true,
         leadingInset: CGFloat = 0,
         action: (() -> Void)? = nil) {
        self.init(title: title, systemImage: systemImage, picture: picture, glyphColor: glyphColor,
                  glyphSize: glyphSize, isSelected: isSelected, selectionColor: selectionColor,
                  showsTopSeparator: showsTopSeparator, leadingInset: leadingInset,
                  action: action) { EmptyView() }
    }
}

/// The tonal counter: the figure in the section colour on a sheet of the same colour.
struct MistCount: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let value: Int
    var tint: Color?

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let t = tint ?? accent
        // The real figure, with no "999+" cap.
        Text(value.formatted())
            .font(.system(size: 13, weight: .semibold))
            .foregroundStyle(t.mistInk(dark: s.isDark))
            .padding(.horizontal, 8)
            .padding(.vertical, 2)
            .background(Capsule().fill(t.opacity(s.isDark ? 0.22 : 0.11)))
    }
}

// MARK: - Site badge

/// The badge of a site: the domain's initial on a coloured sheet.
///
/// Bookmarks have no favicons, so the colour is derived from the domain itself: the same site
/// always gets the same hue and the list is not a column of identical icons.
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

    /// The bare domain: no scheme, no path and none of the prefixes that distinguish nothing.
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

    /// Own stable hash. Swift's `hashValue` carries a random per-process seed, so with it
    /// every bookmark would change colour when the app is reopened.
    private static func bucket(_ s: String) -> Int {
        var acc = 5381
        for byte in s.utf8 { acc = (acc &* 33 &+ Int(byte)) & 0xFFFFFF }
        return acc % palette.count
    }
}

/// The data line under the title: pieces separated by a muted middle dot.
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
                    // Only the first piece (the domain) gives up space. Without this, short pieces
                    // ("1 click") take their share and the domain is truncated while there is spare
                    // room on the right.
                    .fixedSize(horizontal: index > 0, vertical: false)
            }
        }
        .font(.system(size: 13))
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - Segmented

/// A pill with a sliding indicator, used as the tabs of the card and board details.
struct MistSegmented<Item: Hashable>: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let items: [Item]
    @Binding var selection: Item
    let title: (Item) -> String
    /// Optional counter next to the title (files, comments).
    var badge: (Item) -> Int = { _ in 0 }
    var tint: Color?
    /// Identifiers for XCUITest.
    var identifier: (Item) -> String = { _ in "" }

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
                        .accessibilityIdentifier(identifier(item))
                        .accessibilityAddTraits(item == selection ? .isSelected : [])
                    }
                }
            }
        }
        .frame(height: 36)
        .background(Capsule().fill(s.fieldBg))
        .overlay { Capsule().strokeBorder(s.cardRim, lineWidth: 0.5) }
    }
}

// MARK: - ⋯ button

/// The ⋯ that takes the place of the chevron: same visible gap (22 pt), so it does not steal width
/// from the row name, but with a ~38 pt target thanks to the widened `contentShape`. Actions that are
/// on a long press need it too, because the long press is not discoverable.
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

// MARK: - "Add …" pill

/// The "add" pill ("Add start date", "Add colour"): an attribute that is not set does not take a
/// whole row saying "None", it is offered as an action.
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

extension View {
    /// A `List` of the system over the background of the app.
    func mistList() -> some View {
        scrollContentBackground(.hidden).background { MistBackground() }
    }
}

/// Behind what stays under the bar while the content goes by. It goes up under the bar too.
struct MistBarBackground: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Rectangle()
            .fill(.ultraThinMaterial)
            .overlay { MistScheme.current(colorScheme).canvas.opacity(0.72) }
    }
}

// MARK: - Over a map or a photo

/// A circle that nothing shows through. In dark the tonal colours are see-through: the canvas goes under them.
struct MistSolidCircle: View {
    @Environment(\.colorScheme) private var colorScheme
    let color: Color

    var body: some View {
        ZStack {
            Circle().fill(MistScheme.current(colorScheme).solidSurface)
            Circle().fill(color)
        }
    }
}

/// A short mark on a photo: "Visited", "Planned", "Shared".
struct MistPhotoBadge: View {
    @Environment(\.colorScheme) private var colorScheme
    let text: String
    let systemImage: String
    /// Of the icon. `nil` = the one of the text.
    var accent: MistAccent? = nil

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 4) {
            Image(systemName: systemImage)
                .foregroundStyle(accent.map { s.accent($0).fg } ?? s.label)
                // The system reads a tick as "selected".
                .accessibilityHidden(true)
            Text(text)
                .foregroundStyle(s.label)
        }
        .font(.system(size: 12, weight: .semibold))
        .padding(.leading, 7)
        .padding(.trailing, 9)
        .frame(minHeight: 26)
        .background { Capsule().fill(s.solidSurface.opacity(0.88)) }
    }
}
