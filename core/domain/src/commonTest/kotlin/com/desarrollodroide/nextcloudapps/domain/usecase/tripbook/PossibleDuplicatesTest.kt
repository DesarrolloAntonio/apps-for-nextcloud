package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import kotlin.test.Test
import kotlin.test.assertEquals

class PossibleDuplicatesTest {

    private val places = listOf(
        PlaceItem(Place("bled", name = "Lago de Bled", latitude = 46.3636, longitude = 14.0938)),
        PlaceItem(Place("malo", name = "Saint-Malo", latitude = 48.6493, longitude = -2.0257)),
        PlaceItem(Place("bar", name = "Ba")),
        PlaceItem(Place("nowhere", name = "Bled castle"))
    )

    private fun found(name: String, latitude: Double? = null, longitude: Double? = null) =
        places.possibleDuplicatesOf(PlaceDraft(name = name, latitude = latitude, longitude = longitude)).map { it.id }

    @Test
    fun `without a position a name that looks like it is enough`() {
        assertEquals(listOf("bled", "nowhere"), found("bled"))
        assertEquals(listOf("malo"), found("SaintMalo"))
        assertEquals(listOf("bled"), found("Gran lago de Bléd"))
    }

    @Test
    fun `with a position it has to be near`() {
        assertEquals(listOf("bled"), found("Bled", 46.3640, 14.0940))
        assertEquals(emptyList(), found("Bled", 40.0, -3.0), "another one with the same name")
    }

    @Test
    fun `nothing is said of a blank name or of one that is inside many`() {
        assertEquals(emptyList(), found("  "))
        assertEquals(emptyList(), found("Bari"))
        assertEquals(listOf("bar"), found("ba"))
    }
}
