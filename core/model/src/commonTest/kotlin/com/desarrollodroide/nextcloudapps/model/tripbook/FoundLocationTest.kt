package com.desarrollodroide.nextcloudapps.model.tripbook

import kotlin.test.Test
import kotlin.test.assertEquals

class FoundLocationTest {

    private fun parts(label: String) = FoundLocation(label = label).let { it.title to it.area }

    @Test
    fun `the street goes first and the rest tells where it is`() {
        assertEquals("Getreidegasse" to "Altstadt, Salzburg, Austria", parts("Getreidegasse, Altstadt, Salzburg, Austria"))
    }

    @Test
    fun `one with a single part has no more to say`() = assertEquals("Salzburg" to "", parts("Salzburg"))
}
