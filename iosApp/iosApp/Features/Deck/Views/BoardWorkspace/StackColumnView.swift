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
    let onCardTap: (Card) -> Void
    let onAddCard: () -> Void
    let onCardAction: (CardMenuAction, Card) -> Void
    let onStackAction: (StackMenuAction) -> Void
    /// `manage` del tablero: renombrar y borrar columnas lo exigen. Ver `fabButton`.
    var canManage: Bool = true
    /// Tirar hacia abajo en cualquier columna recarga el tablero entero. El tablero scrollea en
    /// horizontal, así que el gesto va en el scroll vertical de cada columna (decisión del usuario,
    /// 2026-10-07: en el iPhone no había forma de traer un cambio hecho en la web sin abrir una
    /// tarjeta). El iPad usa la misma columna, así que lo tiene igual.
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
                                // Sin esto la vista previa al levantar la tarjeta es un rectángulo
                                // con esquinas vivas (reportado 2026-09-25).
                                .contentShape(.dragPreview,
                                              RoundedRectangle(cornerRadius: 22, style: .continuous))
                                .draggable(TransferableCard(from: card))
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
                // Margen para la sombra de las tarjetas (radio 10, y 6): con 4 pt el scroll la
                // recortaba y cada tarjeta llevaba un halo de esquinas rectas, a la derecha y bajo
                // la última (reportado 2026-09-25). El negativo de fuera devuelve el ancho.
                .padding(.horizontal, 14)
                .padding(.top, 4)
                .padding(.bottom, 16)
            }
            .coordinateSpace(name: "stackScroll")
            .refreshable { await onRefresh?() }
            .padding(.horizontal, -14)

            // Add card button
            addCardButton
        }
        .frame(width: columnWidth)
        .padding(.horizontal, 4)
        // Sin tarjeta maciza detrás: en el lienzo la columna es sólo su cabecera flotante y las
        // tarjetas. Al soltar encima, el realce se queda — es la única señal de dónde va a caer.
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
            boardColor: boardColor,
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

    private func cardItemView(for card: Card) -> some View {
        CardItemView(
            card: card,
            boardColor: boardColor,
            boardId: boardId,
            authHeader: authHeader,
            serverUrl: serverUrl,
            showImages: showImages,
            onTap: { onCardTap(card) },
            onAction: { action in onCardAction(action, card) }
        )
    }

    private var stackHeader: some View {
        // Variante C (2026-11-23): píldora con un VELO del color del tablero. Las tarjetas son
        // neutras; esto las separa sin el bloque macizo de la variante B. El texto sigue siendo
        // `label`, y el punto y el contador usan `mistCanvasInk` para leerse con colores claros.
        let s = MistScheme.current(colorScheme)
        let tint = Color(hex: boardColor)
        let ink = tint.mistCanvasInk(dark: s.isDark)
        return HStack(spacing: 8) {
            Circle()
                .fill(ink)
                .frame(width: 8, height: 8)

            // Estilos de texto, no tamaños fijos: las tarjetas usan `.subheadline`, que crece con el
            // tamaño de letra del sistema. Con 15 pt fijos, en un iPhone con letra grande el título
            // de la columna se quedaba más pequeño que el de sus tarjetas.
            Text(stack.title)
                .font(.headline.weight(.bold))
                .foregroundStyle(s.label)
                .lineLimit(1)

            Spacer(minLength: 4)

            MistCount(value: stack.cards.count, tint: ink)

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
                    .foregroundStyle(s.secondary)
                    .frame(width: 30, height: 30)
                    .contentShape(Rectangle())
            }
            .accessibilityIdentifier("stack_menu_\(stack.title)")
        }
        .padding(.leading, 14)
        .padding(.trailing, 4)
        .padding(.vertical, 6)
        .background(Capsule().fill(tint.opacity(s.isDark ? 0.22 : 0.16)))
        .overlay { Capsule().strokeBorder(ink.opacity(s.isDark ? 0.45 : 0.30), lineWidth: 1) }
        .padding(.bottom, 4)
    }

    private var addCardButton: some View {
        // El color del tablero como TINTA: un verde o un amarillo pálidos (los elige el usuario)
        // no se leen sobre el lienzo claro; `mistCanvasInk` los oscurece y deja el resto igual.
        let ink = Color(hex: boardColor).mistCanvasInk(dark: MistScheme.current(colorScheme).isDark)
        return Button {
            onAddCard()
        } label: {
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
