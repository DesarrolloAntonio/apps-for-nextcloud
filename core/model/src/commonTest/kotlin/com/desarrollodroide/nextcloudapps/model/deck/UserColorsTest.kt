package com.desarrollodroide.nextcloudapps.model.deck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * QA 2026-08-12. El color del avatar sirve para reconocer a alguien de un vistazo, así que lo único
 * que de verdad importa es que **no cambie**: ni entre arranques ni entre plataformas. En iOS
 * cambiaba en cada arranque, porque `hashValue` de Swift lleva semilla aleatoria por proceso.
 */
class UserColorsTest {

    @Test
    fun `el mismo uid da siempre el mismo color`() {
        val once = userColorHex("cityvillecuenta1")
        repeat(50) {
            assertEquals(once, userColorHex("cityvillecuenta1"), "el color no puede bailar")
        }
    }

    @Test
    fun `uids distintos no caen todos en el mismo color`() {
        // La pareja negativa: si devolviera una constante, el test de arriba pasaría igual y todos
        // los avatares serían del mismo color — que es justo el bug que tenía `UserAvatar.kt`.
        val colores = listOf("ana", "bruno", "carla", "diego", "elena", "marta", "cityvillecuenta1")
            .map { userColorHex(it) }
            .toSet()

        assertTrue(colores.size > 1, "todos los usuarios salían del mismo color")
    }

    @Test
    fun `el color es un hexadecimal de seis digitos sin almohadilla`() {
        // Swift lo mete en `Color(hex:)` y Android lo parsea con `toLong(16)`: si se colara una
        // almohadilla o un valor corto, reventaría en una de las dos.
        val hex = userColorHex("quien.sea")
        assertEquals(6, hex.length, "debe ser RRGGBB")
        assertTrue(hex.all { it in "0123456789ABCDEFabcdef" }, "no es hexadecimal: $hex")
    }

    @Test
    fun `un uid vacio no revienta`() {
        assertEquals(6, userColorHex("").length)
    }

    @Test
    fun `la inicial sale del nombre visible y si no del uid`() {
        assertEquals("A", userInitial("Ana Pérez", "aperez"))
        assertEquals("A", userInitial(null, "aperez"), "sin nombre, la del uid — antes salía «?»")
        assertEquals("A", userInitial("   ", "aperez"), "un nombre en blanco no vale")
        assertEquals("?", userInitial(null, ""))
    }
}
