package com.desarrollodroide.nextcloudapps.model.tripbook

import kotlin.test.Test
import kotlin.test.assertEquals

class PlaceTagTest {

    private fun places(vararg tags: List<String>) =
        tags.mapIndexed { index, list -> PlaceItem(Place(id = "$index", name = "$index", tags = list)) }

    @Test
    fun `the same tag written in several ways is one with the name most places give it`() {
        val tags = places(
            listOf("pueblo-bonito"), listOf("pueblo-bonito"), listOf("Pueblo bonito"), listOf("PuebloBonito"), listOf("mar")
        ).tagsByUse()
        assertEquals(listOf(PlaceTag("pueblobonito", "pueblo-bonito", 4), PlaceTag("mar", "mar", 1)), tags)
    }

    @Test
    fun `a place with two ways of writing a tag counts once`() {
        assertEquals(listOf(1), places(listOf("otoño", "otono")).tagsByUse().map { it.placeCount })
    }

    @Test
    fun `between two ways as used the one with accents gives the name`() {
        assertEquals(listOf("otoño"), places(listOf("otono"), listOf("otoño")).tagsByUse().map { it.name })
    }

    @Test
    fun `a tag without letters is not mixed with the others that have none`() {
        assertEquals(setOf("🏖️", "⛰️"), places(listOf("🏖️"), listOf("⛰️")).tagsByUse().map { it.name }.toSet())
    }

    @Test
    fun `at hand are the chosen ones and then the most used`() {
        val tags = List(20) { PlaceTag("t$it", "t$it", 20 - it) }
        assertEquals(listOf("t15", "t0", "t1"), tags.atHand(chosen = setOf("t15"), size = 3).map { it.key })
        assertEquals(4, tags.atHand(chosen = setOf("t1", "t5", "t9", "t15"), size = 3).size, "a chosen one is never out")
        assertEquals(TAGS_AT_HAND, tags.atHand(chosen = emptySet()).size)
    }

    @Test
    fun `they are found however they are written`() {
        val tags = places(listOf("Parque natural"), listOf("montaña")).tagsByUse()
        assertEquals(listOf("Parque natural"), tags.withText("parque-nat").map { it.name })
        assertEquals(listOf("montaña"), tags.withText("Montana").map { it.name })
        assertEquals(tags, tags.withText(" "))
    }
}
