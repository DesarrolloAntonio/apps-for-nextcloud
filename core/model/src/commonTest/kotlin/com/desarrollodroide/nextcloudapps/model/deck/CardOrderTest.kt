package com.desarrollodroide.nextcloudapps.model.deck

import kotlin.test.Test
import kotlin.test.assertEquals

class CardOrderTest {

    private fun card(id: Int, order: Int) =
        Card(id = id, title = "c$id", stackId = 1, order = order, lastModified = 0, createdAt = 0, owner = "a")

    @Test
    fun `a card created offline goes last even when order ties`() {
        // Otherwise it would jump from the first position to the last one on sync.
        val cards = listOf(card(10, 999), card(-5, 999), card(11, 999))
        assertEquals(listOf(10, 11, -5), cards.sortedWith(cardBoardOrder).map { it.id })
    }

    @Test
    fun `order wins over id`() {
        // Pair: the tie-break must not override the order the user chose.
        val cards = listOf(card(10, 3), card(-5, 1), card(11, 2))
        assertEquals(listOf(-5, 11, 10), cards.sortedWith(cardBoardOrder).map { it.id })
    }
}
