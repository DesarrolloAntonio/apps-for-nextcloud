package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlacePhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NextAdventuresTest {

    private fun place(id: String, isVisited: Boolean = false, hasPhoto: Boolean = true) = PlaceItem(
        place = Place(id = id, name = id, status = if (isVisited) PlaceStatus.VISITED else PlaceStatus.PLANNED),
        photos = if (hasPhoto) listOf(PlacePhoto(id = "photo-$id", placeId = id, fileId = 1)) else emptyList()
    )

    private fun List<PlaceItem>.ids() = map { it.id }

    @Test
    fun `only places still to be visited that have a photo`() {
        val places = listOf(place("a"), place("visited", isVisited = true), place("bare", hasPhoto = false), place("b"))
        assertEquals(setOf("a", "b"), places.nextAdventures(emptyList()).ids().toSet())
    }

    @Test
    fun `five at most and not always the same ones`() {
        val places = List(40) { place("p$it") }
        val draws = List(10) { places.nextAdventures(emptyList(), Random(it)).ids() }
        assertTrue(draws.all { it.size == 5 && it.toSet().size == 5 })
        assertTrue(draws.toSet().size > 1)
    }

    @Test
    fun `the ones already shown stay in their order while others come and go`() {
        val places = List(40) { place("p$it") }
        val shown = listOf("p9", "p3", "p30", "p1", "p7")
        assertEquals(shown, places.nextAdventures(shown).ids())
        assertEquals(shown, (places + place("new")).nextAdventures(shown).ids())
    }

    @Test
    fun `one that has been visited leaves its turn to another`() {
        val shown = listOf("a", "b")
        val places = listOf(place("a", isVisited = true), place("b"), place("c"))
        assertEquals(listOf("b", "c"), places.nextAdventures(shown).ids())
    }
}
