package com.desarrollodroide.nextcloudapps.common.utils

import kotlin.test.Test
import kotlin.test.assertEquals

/** Sacado de la pasada de QA del 2026-08-11. Ver los KDoc de `Plurals.kt`. */
class PluralsTest {

    @Test
    fun `uno va en singular y el resto en plural`() {
        assertEquals("1 member", countOf(1, "member"))
        assertEquals("2 members", countOf(2, "member"))
        // El cero también es plural en inglés — «0 members», no «0 member».
        assertEquals("0 members", countOf(0, "member"))
    }

    @Test
    fun `los irregulares se pasan a mano`() {
        assertEquals("1 entry", countOf(1, "entry", "entries"))
        assertEquals("3 entries", countOf(3, "entry", "entries"))
    }

    @Test
    fun `el contador de globo corta en el tope`() {
        assertEquals("999", compactCount(999))
        assertEquals("999+", compactCount(1000))
        // El «4k» viejo perdía precisión por división entera (4102 y 4999 daban los dos «4k»).
        assertEquals("999+", compactCount(4102))
        // Y por debajo del tope el número va entero: el helper viejo cortaba a «99+» pasado 99,
        // así que 150 salía distinto en el chip y en la lista.
        assertEquals("150", compactCount(150))
    }
}
