package com.desarrollodroide.nextcloudapps.data.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * DATA-13. El bug era de resolución: los ids salían de `epochSeconds`, así que dos entidades
 * creadas en el mismo segundo compartían id y el `onConflict = REPLACE` de Room hacía que la
 * segunda borrase a la primera.
 */
class TempIdsTest {

    @Test
    fun `mil ids seguidos son todos distintos`() {
        // Se generan en el mismo milisegundo, que es exactamente el caso que fallaba.
        val ids = (1..1000).map { TempIds.next() }
        assertEquals(1000, ids.toSet().size, "hay ids repetidos: dos entidades se pisarían en Room")
    }

    @Test
    fun `siempre negativos y nunca -1`() {
        repeat(500) {
            val id = TempIds.next()
            assertTrue(id < 0, "un id temporal tiene que ser negativo para distinguirlo del servidor")
            // -1 significa «carpeta raíz» en Bookmarks; usarlo como id temporal sería un desastre.
            assertTrue(id != -1, "-1 está reservado")
        }
    }

    @Test
    fun `isTemp distingue lo local de lo del servidor`() {
        assertTrue(TempIds.isTemp(TempIds.next()))
        assertFalse(TempIds.isTemp(42), "un id del servidor no es temporal")
        assertFalse(TempIds.isTemp(-1), "-1 es la carpeta raíz, no una entidad pendiente")
    }
}
