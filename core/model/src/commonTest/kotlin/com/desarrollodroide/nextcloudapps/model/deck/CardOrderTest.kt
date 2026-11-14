package com.desarrollodroide.nextcloudapps.model.deck

import kotlin.test.Test
import kotlin.test.assertEquals

class CardOrderTest {

    private fun card(id: Int, order: Int) =
        Card(id = id, title = "c$id", stackId = 1, order = order, lastModified = 0, createdAt = 0, owner = "a")

    @Test
    fun `una tarjeta creada sin red va al final aunque empate en order`() {
        // F26 (QA 2026-11-13): saltaba de la primera posición a la última al sincronizar.
        val lista = listOf(card(10, 999), card(-5, 999), card(11, 999))
        assertEquals(listOf(10, 11, -5), lista.sortedWith(cardBoardOrder).map { it.id })
    }

    @Test
    fun `el order manda sobre el id`() {
        // Pareja: el desempate no puede pasar por encima del orden que eligió el usuario.
        val lista = listOf(card(10, 3), card(-5, 1), card(11, 2))
        assertEquals(listOf(-5, 11, 10), lista.sortedWith(cardBoardOrder).map { it.id })
    }
}
