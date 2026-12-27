package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testCard
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testStack
import kotlin.test.Test
import kotlin.test.assertEquals

class BoardOrderTest {

    private val order = BoardOrder(
        listOf(
            testStack(id = 10, cards = listOf(testCard(id = 2, order = 1), testCard(id = 1, order = 0))),
            testStack(id = 20, cards = listOf(testCard(id = 3)))
        )
    )

    private fun cardsOf(stackId: Int) = order.cardsOf(stackId).map { it.id }

    @Test
    fun `the cards start in their order`() = assertEquals(listOf(1, 2), cardsOf(10))

    @Test
    fun `a card moves inside its list`() {
        order.moveCard(fromStackId = 10, fromIndex = 0, toStackId = 10, toIndex = 1)

        assertEquals(listOf(2, 1), cardsOf(10))
    }

    @Test
    fun `a card moves to another list and past the end it goes last`() {
        order.moveCard(fromStackId = 10, fromIndex = 0, toStackId = 20, toIndex = 9)

        assertEquals(listOf(2), cardsOf(10))
        assertEquals(listOf(3, 1), cardsOf(20))
    }

    @Test
    fun `a card that is no longer there moves nothing`() {
        order.moveCard(fromStackId = 10, fromIndex = 5, toStackId = 20, toIndex = 0)

        assertEquals(listOf(1, 2), cardsOf(10))
        assertEquals(listOf(3), cardsOf(20))
    }

    @Test
    fun `a list moves with its cards`() {
        order.moveStack(fromIndex = 0, toIndex = 1)

        assertEquals(listOf(20, 10), order.stacks.map { it.id })
        assertEquals(listOf(1, 2), cardsOf(10))
    }
}
