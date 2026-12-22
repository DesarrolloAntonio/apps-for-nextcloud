package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.cardBoardOrder

/** The cards of a list in the order they are drawn. */
internal fun List<Stack>.cardsOf(stackId: Int): List<Card> =
    find { it.id == stackId }?.cards.orEmpty().sortedWith(cardBoardOrder)

/**
 * The position among [all] the cards of a list of one dropped at [visibleIndex] of the [visible] ones. With a filter,
 * a search or hidden archived cards they are not the same: the card goes next to its visible neighbor.
 */
internal fun positionAmongAll(all: List<Card>, visible: List<Card>, movedCardId: Int, visibleIndex: Int): Int {
    val others = all.filter { it.id != movedCardId }
    val visibleOthers = visible.filter { it.id != movedCardId }
    val next = visibleOthers.getOrNull(visibleIndex)
    if (next != null) return others.indexOfFirst { it.id == next.id }
    val last = visibleOthers.lastOrNull() ?: return others.size
    return others.indexOfFirst { it.id == last.id } + 1
}

/** [current] with the cards of [ordered] in that order: the ones that are not there, hidden by a filter, stay put. */
internal fun orderKeepingHidden(current: List<Int>, ordered: List<Int>): List<Int> {
    val visible = ordered.filter { it in current }
    val next = visible.iterator()
    return current.map { if (it in visible) next.next() else it }
}
