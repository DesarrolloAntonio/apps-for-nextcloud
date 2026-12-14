import SwiftUI
import ComposeApp

/// Custom drop delegate for card drag & drop with position tracking
struct CardDropDelegate: DropDelegate {
    let stack: Stack
    let boardColor: String
    let cardFrames: [Int32: CGRect]
    @Binding var isDropTargeted: Bool
    @Binding var dropIndicatorIndex: Int?
    var onMoveCard: ((TransferableCard, Int32, Int32) -> Void)?

    /// Header + padding offset for Y coordinate calculation
    private let headerAndPaddingOffset: CGFloat = 52

    func validateDrop(info: DropInfo) -> Bool {
        info.hasItemsConforming(to: [.deckCard])
    }

    func dropEntered(info: DropInfo) {
        withAnimation(.easeInOut(duration: 0.2)) {
            isDropTargeted = true
        }
        updateDropIndicator(at: info.location)
    }

    func dropUpdated(info: DropInfo) -> DropProposal? {
        updateDropIndicator(at: info.location)
        return DropProposal(operation: .move)
    }

    func dropExited(info: DropInfo) {
        withAnimation(.easeInOut(duration: 0.2)) {
            isDropTargeted = false
            dropIndicatorIndex = nil
        }
    }

    func performDrop(info: DropInfo) -> Bool {
        isDropTargeted = false
        dropIndicatorIndex = nil

        guard let itemProvider = info.itemProviders(for: [.deckCard]).first else {
            return false
        }

        let cards = Array(stack.cards)
        let dropIndex = calculateDropIndex(at: info.location, cards: cards)

        // Load the transferable card data
        _ = itemProvider.loadTransferable(type: TransferableCard.self) { result in
            DispatchQueue.main.async {
                switch result {
                case .success(let droppedCard):
                    // `dropIndex` is computed over a list that STILL contains the dragged card, but the repository
                    // re-indexes with it already removed (`CardRepositoryImpl.reorderCard` does
                    // `.filter { it.id != cardId }`). When dragging down inside the same stack, everything between
                    // the origin and the destination moves up one position, so the requested index was always off by
                    // one: you dropped at position 3 and the card ended up at 4.
                    var targetIndex = dropIndex
                    if droppedCard.stackId == stack.id,
                       let currentIndex = cards.firstIndex(where: { $0.id == droppedCard.cardId }) {
                        // Dropping right above or right below itself is not a move.
                        if currentIndex == dropIndex || currentIndex == dropIndex - 1 {
                            return
                        }
                        if currentIndex < dropIndex {
                            targetIndex -= 1
                        }
                    }
                    onMoveCard?(droppedCard, stack.id, Int32(targetIndex))

                case .failure:
                    break
                }
            }
        }

        return true
    }

    private func updateDropIndicator(at location: CGPoint) {
        let cards = Array(stack.cards)
        let newIndex = calculateDropIndex(at: location, cards: cards)

        if dropIndicatorIndex != newIndex {
            withAnimation(.easeInOut(duration: 0.15)) {
                dropIndicatorIndex = newIndex
            }
        }
    }

    /// Known gaps, still open:
    ///
    /// (a) `cards` comes from `uiState` **already filtered** (archived cards are hidden by default) and
    ///     the resulting index travels as an ABSOLUTE position to `reorderCard`, which re-indexes over
    ///     ALL the cards of the stack reading the unfiltered DAO. With archived cards in between, the
    ///     card lands in the wrong place. Fixing it needs the unfiltered list here (or moving the
    ///     calculation to Kotlin, which has it); it is not a tweak to this function.
    ///
    /// (c) `headerAndPaddingOffset` is hard-wired to 52 pt to reconcile the two coordinate spaces. With
    ///     large Dynamic Type the header grows and the offset drifts by ~20 pt, enough to get the
    ///     position wrong at the edges. The right fix is to measure the header with a GeometryReader in
    ///     the same named space as `cardFrames`.
    private func calculateDropIndex(at location: CGPoint, cards: [Card]) -> Int {
        let adjustedY = location.y - headerAndPaddingOffset

        if adjustedY < 0 {
            return 0
        }

        for (index, card) in cards.enumerated() {
            if let frame = cardFrames[card.id] {
                let cardMidY = frame.midY
                if adjustedY < cardMidY {
                    return index
                }
            }
        }

        return cards.count
    }
}
