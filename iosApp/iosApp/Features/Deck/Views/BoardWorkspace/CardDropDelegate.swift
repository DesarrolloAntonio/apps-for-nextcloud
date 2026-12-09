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
                    // IOS-6(b): `dropIndex` se calcula sobre una lista que TODAVÍA contiene la
                    // carta arrastrada, pero el repositorio re-indexa con ella ya fuera
                    // (`CardRepositoryImpl.reorderCard` hace `.filter { it.id != cardId }`).
                    // Al arrastrar hacia abajo dentro del mismo stack, todo lo que hay entre el
                    // origen y el destino sube una posición, así que el índice pedido se pasaba
                    // siempre en uno: soltabas en la posición 3 y la carta acababa en la 4.
                    var targetIndex = dropIndex
                    if droppedCard.stackId == stack.id,
                       let currentIndex = cards.firstIndex(where: { $0.id == droppedCard.cardId }) {
                        // Soltar justo encima o justo debajo de sí misma no es un movimiento.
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

    /// PENDIENTE de IOS-6, los dos frentes que no se han cerrado:
    ///
    /// (a) `cards` viene de `uiState` **ya filtrado** —las archivadas están ocultas por defecto— y
    ///     el índice resultante viaja como posición ABSOLUTA hasta `reorderCard`, que re-indexa
    ///     sobre TODAS las cartas del stack leyendo el DAO sin filtro. Con archivadas de por medio
    ///     la carta aterriza donde no toca. Cerrarlo pide la lista sin filtrar aquí (o mover el
    ///     cálculo a Kotlin, que es quien la tiene); no es un ajuste de esta función.
    ///
    /// (c) `headerAndPaddingOffset` está cableado a 52 pt para reconciliar los dos espacios de
    ///     coordenadas. Con Dynamic Type grande la cabecera crece y el offset se desvía ~20 pt, lo
    ///     bastante para equivocar la posición en los bordes. Lo correcto es medir la cabecera con
    ///     un GeometryReader en el mismo espacio con nombre que `cardFrames`.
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
