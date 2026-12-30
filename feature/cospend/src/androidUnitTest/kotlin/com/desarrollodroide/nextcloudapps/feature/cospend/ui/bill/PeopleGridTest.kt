package com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill

import kotlin.test.Test
import kotlin.test.assertEquals

class PeopleGridTest {

    private fun columns(count: Int, widest: Int) = columnsFor(count, room = 1000, gap = 10, widest = widest)

    @Test
    fun `four fit in a row and the rest go below`() {
        assertEquals(4, columns(count = 4, widest = 100))
        assertEquals(4, columns(count = 9, widest = 100))
    }

    @Test
    fun `a few share the whole row`() {
        assertEquals(1, columns(count = 1, widest = 100))
        assertEquals(3, columns(count = 3, widest = 100))
    }

    @Test
    fun `the widest one decides how many there are in every row`() {
        assertEquals(4, columns(count = 5, widest = 242))
        assertEquals(3, columns(count = 5, widest = 243))
        assertEquals(2, columns(count = 5, widest = 400))
        assertEquals(1, columns(count = 5, widest = 5000), "it does not fit even alone")
    }
}
