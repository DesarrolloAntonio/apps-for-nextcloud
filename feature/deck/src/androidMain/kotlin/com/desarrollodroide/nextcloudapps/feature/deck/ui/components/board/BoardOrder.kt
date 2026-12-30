package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.cardBoardOrder

/**
 * The lists of a board and their cards as they are on screen. While something is dragged it is ahead of what is saved:
 * only the drop goes to the server.
 */
internal class BoardOrder(stacks: List<Stack>) {

    var stacks by mutableStateOf(stacks)
        private set

    private var cardsByStack by mutableStateOf(stacks.associate { it.id to it.cards.sortedWith(cardBoardOrder) })

    fun cardsOf(stackId: Int): List<Card> = cardsByStack[stackId].orEmpty()

    /** @param toIndex among the cards of the target list without the one that moves. Past the end, it goes last. */
    fun moveCard(fromStackId: Int, fromIndex: Int, toStackId: Int, toIndex: Int) {
        val card = cardsOf(fromStackId).getOrNull(fromIndex) ?: return
        val without = cardsByStack + (fromStackId to (cardsOf(fromStackId) - card))
        val target = without[toStackId].orEmpty().toMutableList()
        target.add(toIndex.coerceIn(0, target.size), card)
        cardsByStack = without + (toStackId to target)
    }

    fun moveStack(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in stacks.indices || toIndex !in stacks.indices) return
        stacks = stacks.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
    }
}
