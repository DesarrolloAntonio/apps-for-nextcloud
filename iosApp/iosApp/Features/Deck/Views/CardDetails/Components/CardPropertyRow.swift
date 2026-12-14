import SwiftUI

/// A card property row: icon + name on the left, value on the right.
///
/// It replaces the box each attribute used to have (labels, people, dates, colour). Those
/// took ~110 pt **even when empty**, so five boxes that said nothing filled half the screen
/// and the description, the only thing that is actually read, fell below the
/// fold. A row takes 46 pt and shows the value that is set, without opening anything.
///
/// The row is layout only: whoever uses it decides whether to wrap it in a `Menu`, a `Button` or
/// nothing. That way the same look serves labels (multi-select menu), dates
/// (calendar sheet) and colour (popover with the palette).
struct CardPropertyRow<Value: View>: View {
    let icon: String
    let title: String
    /// The icon accent. Grey by default: colour is reserved for the value.
    var iconTint: Color = .secondary
    var showsChevron: Bool = true
    @ViewBuilder var value: Value

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 15))
                .foregroundStyle(iconTint)
                .frame(width: 22)

            Text(title)
                .font(.subheadline)
                .foregroundStyle(.primary)
                .lineLimit(1)
                .layoutPriority(1)

            Spacer(minLength: 8)

            value
                .font(.subheadline)
                .lineLimit(1)

            if showsChevron {
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(.tertiary)
            }
        }
        .cardPropertyRowPadding()
    }
}

/// The "no value" state of a row. Grey and italic: it is told apart from a set value at a glance.
struct CardPropertyPlaceholder: View {
    let text: String

    init(_ text: String) { self.text = text }

    var body: some View {
        Text(text)
            .foregroundStyle(.secondary)
    }
}

/// The rows container: a single rounded block, like a grouped iOS `List`.
struct CardPropertyGroup<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(spacing: 0) {
            content
        }
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

/// Separator between rows, indented to the text as iOS does it.
struct CardPropertyDivider: View {
    var body: some View {
        Divider()
            .padding(.leading, 48)
    }
}

extension View {
    /// Single row metric: 46 pt minimum height, the iOS touch target with room to spare.
    func cardPropertyRowPadding() -> some View {
        self
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .frame(minHeight: 46)
            .contentShape(Rectangle())
    }
}
