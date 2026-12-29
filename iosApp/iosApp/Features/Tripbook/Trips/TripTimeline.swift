import SwiftUI
import ComposeApp

/// The days of the trip to choose from, each with its colour. `nil` is all of them.
struct DayChips: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let days: [TripDay]
    @Binding var selected: Int?
    /// With the map right beside it, the row fades out before reaching it: cut by its edge, the days seem to go under.
    var isBesideMap = false

    private static let fade: CGFloat = 28

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let chosen = s.inkPair(accent)
        ScrollView(.horizontal) {
            HStack(spacing: 6) {
                let isAll = selected == nil
                Button { selected = nil } label: {
                    Text("All days")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(isAll ? chosen.fg : s.label)
                        .padding(.horizontal, 16)
                        .frame(minHeight: 44)
                        .background { Capsule().fill(isAll ? AnyShapeStyle(chosen.bg) : AnyShapeStyle(s.fieldBg)) }
                }
                .accessibilityAddTraits(isAll ? .isSelected : [])
                .accessibilityIdentifier("tb_day_all")
                ForEach(days) { day in chip(day) }
            }
            .buttonStyle(.plain)
            .padding(.horizontal, MistScheme.pad)
            // At the end of the row the last day is out of the fading part.
            .padding(.trailing, isBesideMap ? Self.fade : 0)
        }
        .scrollIndicators(.hidden)
        .mask { if isBesideMap { fading } else { Rectangle() } }
    }

    /// Whole between the margins of the cards.
    private var fading: some View {
        HStack(spacing: 0) {
            LinearGradient(colors: [.clear, .black], startPoint: .leading, endPoint: .trailing)
                .frame(width: MistScheme.pad)
            Color.black
            LinearGradient(colors: [.black, .clear], startPoint: .leading, endPoint: .trailing)
                .frame(width: Self.fade)
            Color.clear.frame(width: MistScheme.pad)
        }
    }

    private func chip(_ day: TripDay) -> some View {
        let s = MistScheme.current(colorScheme)
        let number = Int(day.number)
        let isOn = selected == number
        let soft = s.accent(day.accent)
        let strong = s.inkPair(day.accent)
        return Button { selected = isOn ? nil : number } label: {
            HStack(spacing: 8) {
                Text("\(number)")
                    .font(.subheadline.bold())
                    .foregroundStyle(isOn ? strong.bg : strong.fg)
                    .frame(minWidth: 32, minHeight: 32)
                    .background { Circle().fill(isOn ? strong.fg : strong.bg) }
                Text(day.shortText)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(isOn ? strong.fg : soft.fg)
            }
            .padding(.leading, 6)
            .padding(.trailing, 14)
            .frame(minHeight: 44)
            .background { Capsule().fill(isOn ? strong.bg : soft.bg) }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(String(localized: "Day \(number) · \(day.shortText)"))
        .accessibilityAddTraits(isOn ? [.isButton, .isSelected] : .isButton)
        .accessibilityIdentifier("tb_day_\(number)")
    }
}

struct DayHeader: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.dynamicTypeSize) private var textSize
    let day: TripDay
    let onAddStop: () -> Void
    /// `nil` for what has no date: there is nowhere to keep a note.
    let onEditNote: (() -> Void)?

    var body: some View {
        let s = MistScheme.current(colorScheme)
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 8) {
                Text("Day \(Int(day.number))")
                    .font(.title3.bold())
                    .foregroundStyle(s.label)
                    .accessibilityAddTraits(.isHeader)
                Text(day.longText)
                    .font(.subheadline)
                    .foregroundStyle(s.secondary)
                    .lineLimit(1)
                Spacer(minLength: 0)
                if let onEditNote {
                    Button(action: onEditNote) {
                        Image(systemName: "pencil")
                            .frame(width: 40, height: 44)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel("Edit the note of the day")
                    .accessibilityIdentifier("tb_day_note_\(day.number)")
                }
                Button(action: onAddStop) {
                    Group {
                        // With very large text there is only room for the date.
                        if textSize.isAccessibilitySize {
                            Image(systemName: "plus").frame(minWidth: 44)
                        } else {
                            SwiftUI.Label("Add stop", systemImage: "plus").labelStyle(.titleAndIcon)
                        }
                    }
                    .frame(minHeight: 44)
                    .contentShape(Rectangle())
                }
                .accessibilityLabel("Add stop")
                .accessibilityIdentifier("tb_add_stop_\(day.number)")
            }
            .font(.subheadline.weight(.semibold))
            .buttonStyle(.borderless)
            if let note = day.note, !note.isBlank {
                TaskListMarkdownText(content: note)
                    .font(.subheadline)
                    .foregroundStyle(s.secondary)
            }
        }
        .padding(.horizontal, 4)
    }
}

/// A stop: its number, what there is of it, and the way to the next one.
struct StopCard<Entries: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    let stop: TripStop
    let day: Int
    let images: ImageAccess?
    let onPhoto: (TripPhoto) -> Void
    let onOpenPlace: (String) -> Void
    let onAnswer: (Bool) -> Void
    @ViewBuilder let entries: () -> Entries

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let pair = s.inkPair(.ofDay(day))
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 12) {
                Text("\(stop.number)")
                    .font(.callout.bold())
                    .foregroundStyle(pair.fg)
                    .frame(minWidth: 36, minHeight: 36)
                    .background { Circle().fill(pair.bg) }
                VStack(alignment: .leading, spacing: 0) {
                    Text(stop.title)
                        .font(.headline)
                        .foregroundStyle(s.label)
                    details
                }
                Spacer(minLength: 0)
                MistMoreMenu(content: entries)
                    .accessibilityLabel(String(localized: "Options for \(stop.title)"))
                    .accessibilityIdentifier("tb_stop_menu_\(stop.number)")
            }
            if let suggested = stop.suggestedPlace { suggestion(suggested) }
            if !stop.photos.isEmpty { PhotoRow(photos: stop.photos, images: images, name: stop.title, onTap: onPhoto) }
            if let note = stop.stop.note, !note.isBlank {
                TaskListMarkdownText(content: note)
                    .font(.subheadline)
                    .foregroundStyle(s.label)
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .mistCard(radius: MistScheme.photoCardRadius)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("tb_stop_\(stop.number)")
    }

    @ViewBuilder
    private var details: some View {
        let s = MistScheme.current(colorScheme)
        if stop.hoursText != nil || stop.place != nil {
            HStack(spacing: 8) {
                if let hours = stop.hoursText {
                    Text(hours)
                        .foregroundStyle(s.secondary)
                        .fixedSize()
                }
                if let place = stop.place {
                    Button { onOpenPlace(place.id) } label: {
                        HStack(spacing: 3) {
                            Image(systemName: "mappin.circle.fill")
                            // The name is already the one of the stop unless the user gave it another.
                            Text(isNamedAsPlace(place) ? String(localized: "In your places") : place.name)
                                .fontWeight(.semibold)
                                .lineLimit(1)
                        }
                        .foregroundStyle(s.accent(.ofDay(day)).fg)
                        .contentShape(Rectangle().inset(by: -8))
                    }
                    .buttonStyle(.plain)
                }
            }
            .font(.footnote)
        }
    }

    private func isNamedAsPlace(_ place: Place) -> Bool {
        guard let name = stop.stop.name, !name.isBlank else { return true }
        return name == place.name
    }

    /// A place of the user is near: the app does not decide on its own that they were there.
    private func suggestion(_ place: Place) -> some View {
        let s = MistScheme.current(colorScheme)
        return VStack(alignment: .leading, spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Is this stop your place “\(place.name)”?")
                    .font(.subheadline)
                    .foregroundStyle(s.label)
                // What a yes does cannot be seen from here.
                if !place.isVisited {
                    Text("If it is, it will be marked as visited.")
                        .font(.footnote)
                        .foregroundStyle(s.secondary)
                }
            }
            HStack(spacing: 8) {
                Button("Yes, it is") { onAnswer(true) }
                    .buttonStyle(.borderedProminent)
                Button("No") { onAnswer(false) }
                    .buttonStyle(.bordered)
            }
            .buttonBorderShape(.capsule)
            .font(.subheadline.weight(.semibold))
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background {
            RoundedRectangle(cornerRadius: MistScheme.thumbnailRadius, style: .continuous).fill(s.separator)
        }
    }
}

/// One row of photos: the last one says how many more there are.
struct PhotoRow: View {
    @Environment(\.colorScheme) private var colorScheme
    let photos: [TripPhoto]
    let images: ImageAccess?
    let name: String
    let onTap: (TripPhoto) -> Void
    @State private var width: CGFloat = 0

    private static let gap: CGFloat = 8

    var body: some View {
        let inRow = min(max(Int(width / 84), 4), 6)
        let size = max(0, (width - Self.gap * CGFloat(inRow - 1)) / CGFloat(inRow))
        // The room there is, measured apart: the photos themselves would keep it as wide as it was before turning.
        Color.clear
            .frame(maxWidth: .infinity)
            .frame(height: size)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
            .overlay(alignment: .leading) {
                HStack(spacing: Self.gap) {
                    ForEach(Array(photos.prefix(inRow).enumerated()), id: \.element.id) { index, photo in
                        let more = index == inRow - 1 ? photos.count - inRow : 0
                        Button { onTap(photo) } label: { thumbnail(photo, more: more).frame(width: size, height: size) }
                            .buttonStyle(.plain)
                            .accessibilityLabel(
                                more > 0 ? String(localized: "\(more) more photos")
                                    : String(localized: "Photo of \(name)")
                            )
                    }
                }
            }
    }

    private func thumbnail(_ photo: TripPhoto, more: Int) -> some View {
        TripPhotoImage(photo: photo, images: images)
            .overlay {
                if more > 0 {
                    ZStack {
                        MistScheme.photoControl
                        Text(verbatim: "+\(more)")
                            .font(.headline)
                            .foregroundStyle(.white)
                    }
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: MistScheme.thumbnailRadius, style: .continuous))
            .contentShape(Rectangle())
    }
}

/// The way to the next stop: a line from one card to the other, and what it takes.
struct LegRow: View {
    @Environment(\.colorScheme) private var colorScheme
    let leg: TripLeg
    /// The line fades out, because the next day begins with its own.
    let isToNextDay: Bool

    /// Two stops in the same place: there is no way to speak of.
    static func isShown(_ leg: TripLeg) -> Bool { leg.distanceM >= 50 }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let ink = s.secondary.opacity(0.35)
        HStack(spacing: 16) {
            Capsule()
                .fill(LinearGradient(colors: [ink, isToNextDay ? .clear : ink], startPoint: .top, endPoint: .bottom))
                .frame(width: 3)
                .frame(maxHeight: .infinity)
                .padding(.top, 4)
                // The next card is after the space of the list, and the line goes on to it.
                .padding(.bottom, isToNextDay ? 0 : -8)
            HStack(spacing: 6) {
                Image(systemName: leg.onFoot ? "figure.walk" : "car.fill")
                    .accessibilityLabel(leg.onFoot ? "On foot" : "By car")
                Text(leg.text)
            }
            .font(.footnote.weight(.medium))
            .foregroundStyle(s.secondary)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background { Capsule().fill(s.separator) }
            .padding(.vertical, 10)
            Spacer(minLength: 0)
        }
        // The line is as tall as what is beside it, and under the middle of the number of the stop.
        .fixedSize(horizontal: false, vertical: true)
        .padding(.leading, 30.5)
        .accessibilityElement(children: .combine)
    }
}
