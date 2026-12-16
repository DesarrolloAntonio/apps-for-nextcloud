import SwiftUI
import ComposeApp

struct StackColumnView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var colorScheme

    let stack: Stack
    let boardColor: String
    let boardId: Int32
    let authHeader: String
    let serverUrl: String
    let showImages: Bool
    let isCompact: Bool
    let onCardTap: (Card) -> Void
    /// `nil` = the board is read-only, and the button is not drawn.
    let onAddCard: (() -> Void)?
    let onCardAction: (CardMenuAction, Card) -> Void
    let onStackAction: (StackMenuAction) -> Void
    /// Permission to rename and delete the list.
    let canManage: Bool
    /// Permission to change its cards. Without it they can only be opened.
    let canEdit: Bool
    /// Pulling down on any column reloads the whole board. The board scrolls
    /// horizontally, so the gesture goes on the vertical scroll of each column.
    var onRefresh: (() async -> Void)? = nil
    let onLoadImages: () -> Void
    /// Callback when a card is dropped (from same or different stack)
    var onMoveCard: ((TransferableCard, Int32, Int32) -> Void)?

    @State private var isDropTargeted = false
    @State private var cardFrames: [Int32: CGRect] = [:]
    @State private var dropIndicatorIndex: Int? = nil

    /// Column width: wider on iPad for better use of space
    private var columnWidth: CGFloat {
        isPadLayout(horizontalSizeClass) ? 340 : 280
    }

    var body: some View {
        let cards = Array(stack.cards)

        VStack(alignment: .leading, spacing: 8) {
            // Stack header
            stackHeader

            // Cards list with internal scroll
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(Array(cards.enumerated()), id: \.element.id) { index, card in
                        VStack(spacing: 0) {
                            // Drop indicator before this card
                            if dropIndicatorIndex == index {
                                dropIndicator
                            }

                            cardItemView(for: card)
                                .padding(.vertical, 7)
                                .background(
                                    GeometryReader { geo in
                                        Color.clear
                                            .onAppear {
                                                cardFrames[card.id] = geo.frame(in: .named("stackScroll"))
                                            }
                                            .onChange(of: geo.frame(in: .named("stackScroll"))) { _, newFrame in
                                                cardFrames[card.id] = newFrame
                                            }
                                    }
                                )
                        }
                    }

                    // Drop indicator at the end
                    if dropIndicatorIndex == cards.count {
                        dropIndicator
                    }
                }
                // Margin for the card shadow (radius 10, y 6): with less, the scroll clips it and
                // every card gets a halo with square corners. The outer negative padding gives the
                // width back.
                .padding(.horizontal, 14)
                .padding(.top, 4)
                .padding(.bottom, 16)
            }
            .coordinateSpace(name: "stackScroll")
            .refreshable { await onRefresh?() }
            .padding(.horizontal, -14)

            // Add card button
            if let onAddCard {
                addCardButton(action: onAddCard)
            }
        }
        .frame(width: columnWidth)
        .padding(.horizontal, 4)
        // No solid card behind: the column is only its floating header and the cards. The highlight
        // on drop is the only sign of where the card will land.
        .background {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .fill(Color(hex: boardColor).opacity(isDropTargeted ? 0.10 : 0))
        }
        .overlay {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .strokeBorder(Color(hex: boardColor).opacity(isDropTargeted ? 0.6 : 0), lineWidth: 2)
        }
        .onDrop(of: [.deckCard], delegate: CardDropDelegate(
            stack: stack,
            cardFrames: cardFrames,
            isDropTargeted: $isDropTargeted,
            dropIndicatorIndex: $dropIndicatorIndex,
            onMoveCard: onMoveCard
        ))
        .onAppear {
            // Trigger image loading when stack becomes visible
            if showImages {
                onLoadImages()
            }
        }
    }

    /// Visual indicator showing where card will be dropped
    private var dropIndicator: some View {
        RoundedRectangle(cornerRadius: 4)
            .fill(Color(hex: boardColor).opacity(0.4))
            .frame(height: 4)
            .padding(.vertical, 8)
            .transition(.opacity.combined(with: .scale(scale: 0.8)))
    }

    @ViewBuilder
    private func cardItemView(for card: Card) -> some View {
        let item = CardItemView(
            card: card,
            boardId: boardId,
            authHeader: authHeader,
            serverUrl: serverUrl,
            showImages: showImages,
            isCompact: isCompact,
            onTap: { onCardTap(card) },
            onAction: canEdit ? { action in onCardAction(action, card) } : nil
        )
        if canEdit {
            item
                // Without this, the preview when lifting the card is a rectangle
                // with sharp corners.
                .contentShape(.dragPreview,
                              RoundedRectangle(cornerRadius: 22, style: .continuous))
                .draggable(TransferableCard(from: card))
        } else {
            item
        }
    }

    private var stackHeader: some View {
        // A pill with a veil of the board colour, which sets the header apart from the neutral cards.
        // The text is `label`, and the dot and the counter use `mistCanvasInk` to stay readable with
        // light colours.
        let s = MistScheme.current(colorScheme)
        let tint = Color(hex: boardColor)
        let ink = tint.mistCanvasInk(dark: s.isDark)
        return HStack(spacing: 8) {
            Circle()
                .fill(ink)
                .frame(width: 8, height: 8)

            // Text styles, not fixed sizes: cards use `.subheadline`, which grows with the
            // system font size, and a fixed column title would end up smaller than the titles
            // of its cards.
            Text(stack.title)
                .font(.headline.weight(.bold))
                .foregroundStyle(s.label)
                .lineLimit(1)

            Spacer(minLength: 4)

            MistCount(value: stack.cards.count, tint: ink)

            // `manage` includes `edit`: without either there is nothing to put in the menu.
            if canEdit {
                stackMenu
            }
        }
        .frame(minHeight: 30)
        .padding(.leading, 14)
        .padding(.trailing, canEdit ? 4 : 14)
        .padding(.vertical, 6)
        .background(Capsule().fill(tint.opacity(s.isDark ? 0.22 : 0.16)))
        .overlay { Capsule().strokeBorder(ink.opacity(s.isDark ? 0.45 : 0.30), lineWidth: 1) }
        .padding(.bottom, 4)
    }

    private var stackMenu: some View {
        Menu {
            if canManage {
                Button {
                    onStackAction(.rename)
                } label: {
                    Label("Rename", systemImage: "pencil")
                }
            }

            Button {
                onStackAction(.reorderCards)
            } label: {
                Label("Reorder Cards", systemImage: "arrow.up.arrow.down")
            }

            Button {
                onStackAction(.archiveAll)
            } label: {
                Label("Archive all cards", systemImage: "archivebox")
            }

            if canManage {
                Divider()

                Button(role: .destructive) {
                    onStackAction(.delete)
                } label: {
                    Label("Delete list", systemImage: "trash")
                }
            }
        } label: {
            Image(systemName: "ellipsis")
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(MistScheme.current(colorScheme).secondary)
                .frame(width: 30, height: 30)
                .contentShape(Rectangle())
        }
        .accessibilityIdentifier("stack_menu_\(stack.title)")
    }

    private func addCardButton(action: @escaping () -> Void) -> some View {
        // The board colour as INK: a pale green or yellow (the user picks them)
        // does not read on the light canvas; `mistCanvasInk` darkens them and leaves the rest as is.
        let ink = Color(hex: boardColor).mistCanvasInk(dark: MistScheme.current(colorScheme).isDark)
        return Button(action: action) {
            HStack {
                Image(systemName: "plus")
                Text("Add Card")
            }
            .font(.system(size: 15, weight: .medium))
            .foregroundStyle(ink)
            .frame(maxWidth: .infinity)
            .frame(height: 44)
            .background {
                Capsule()
                    .strokeBorder(ink.opacity(0.45),
                                  style: StrokeStyle(lineWidth: 1, dash: [5]))
            }
        }
        .accessibilityIdentifier("add_card_\(stack.title)")
    }
}
