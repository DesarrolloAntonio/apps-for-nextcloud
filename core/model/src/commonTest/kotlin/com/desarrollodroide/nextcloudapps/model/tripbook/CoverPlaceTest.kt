package com.desarrollodroide.nextcloudapps.model.tripbook

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoverPlaceTest {

    private fun place(name: String, rating: Int? = null, hasPhoto: Boolean = true) = PlaceItem(
        place = Place(id = name, name = name, rating = rating),
        photos = if (hasPhoto) listOf(PlacePhoto(id = name, placeId = name, fileId = 1)) else emptyList()
    )

    @Test
    fun `the best rated one with a photo stands for the others`() {
        val places = listOf(place("Alone"), place("Best", rating = 5, hasPhoto = false), place("Good", rating = 4), place("Bad", rating = 1))
        assertEquals("Good", places.coverPlace()?.id)
    }

    @Test
    fun `between equals it is always the same one`() {
        val places = listOf(place("Lake"), place("Ávila"), place("Castle"))
        assertEquals("Ávila", places.coverPlace()?.id)
        assertEquals("Ávila", places.reversed().coverPlace()?.id)
    }

    @Test
    fun `without photos there is none`() = assertNull(listOf(place("Bare", hasPhoto = false)).coverPlace())
}
