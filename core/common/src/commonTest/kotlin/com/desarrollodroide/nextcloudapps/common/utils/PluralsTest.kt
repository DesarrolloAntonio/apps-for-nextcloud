package com.desarrollodroide.nextcloudapps.common.utils

import kotlin.test.Test
import kotlin.test.assertEquals

/** See the KDoc in `Plurals.kt`. */
class PluralsTest {

    @Test
    fun `one is singular and the rest are plural`() {
        assertEquals("1 member", countOf(1, "member"))
        assertEquals("2 members", countOf(2, "member"))
        // Zero is plural in English too — "0 members", not "0 member".
        assertEquals("0 members", countOf(0, "member"))
    }

    @Test
    fun `irregular plurals are passed by hand`() {
        assertEquals("1 entry", countOf(1, "entry", "entries"))
        assertEquals("3 entries", countOf(3, "entry", "entries"))
    }

    @Test
    fun `the badge counter caps at the limit`() {
        assertEquals("999", compactCount(999))
        assertEquals("999+", compactCount(1000))
        // The old "4k" format lost precision through integer division (4102 and 4999 both gave "4k").
        assertEquals("999+", compactCount(4102))
        // Below the cap the number is shown in full: the old helper capped at "99+" past 99,
        // so 150 looked different in the chip and in the list.
        assertEquals("150", compactCount(150))
    }
}
