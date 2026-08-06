package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack

/** Una columna cuyo nombre casa con la búsqueda. */
data class BoardListHit(
    val stackId: Int,
    val title: String,
    val cardCount: Int
)

/** Una tarjeta que casa, con la columna en la que vive (el resultado sin eso no dice nada). */
data class BoardCardHit(
    val card: Card,
    val stackId: Int,
    val stackTitle: String,
    /** Casó por el título; si no, casó por descripción o por una etiqueta. */
    val matchedTitle: Boolean
)

data class BoardSearchResults(
    val lists: List<BoardListHit> = emptyList(),
    val cards: List<BoardCardHit> = emptyList()
) {
    val isEmpty: Boolean get() = lists.isEmpty() && cards.isEmpty()
}

/**
 * Busca en un tablero y devuelve una LISTA de resultados, no un tablero filtrado.
 *
 * El buscador de antes filtraba el kanban en sitio: quitaba las columnas que no
 * casaban y dejaba en las demás sólo las tarjetas que sí. En un tablero
 * horizontal —45 columnas en *Development*— eso reparte los aciertos por las
 * columnas 3, 7 y 12, y en el teléfono, donde se ve una columna cada vez, hay
 * que barrer a ciegas para encontrarlos. Aquí el tablero no se toca: se devuelve
 * lo encontrado y la UI lo pinta en vertical.
 *
 * Casa por título de tarjeta, descripción, etiqueta y nombre de columna. Las
 * tarjetas que casan por título van primero: es lo que uno recuerda al buscar.
 */
fun searchBoard(stacks: List<Stack>, query: String): BoardSearchResults {
    val needle = query.trim()
    if (needle.isEmpty()) return BoardSearchResults()

    val lists = stacks
        .filter { it.title.contains(needle, ignoreCase = true) }
        .map { BoardListHit(stackId = it.id, title = it.title, cardCount = it.cards.size) }

    val cards = stacks.flatMap { stack ->
        stack.cards.mapNotNull { card ->
            val inTitle = card.title.contains(needle, ignoreCase = true)
            val matches = inTitle ||
                card.description?.contains(needle, ignoreCase = true) == true ||
                card.labels.orEmpty().any { it.title.contains(needle, ignoreCase = true) }
            if (matches) {
                BoardCardHit(
                    card = card,
                    stackId = stack.id,
                    stackTitle = stack.title,
                    matchedTitle = inTitle
                )
            } else {
                null
            }
        }
    }.sortedWith(compareByDescending<BoardCardHit> { it.matchedTitle }.thenBy { it.card.title.lowercase() })

    return BoardSearchResults(lists = lists, cards = cards)
}
